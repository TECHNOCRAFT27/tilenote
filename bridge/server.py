#!/usr/bin/env python3
"""TileNote Bridge — the whole laptop side in one stdlib process.

Serves four things on one port:

* ``/api/*``      the file-exchange and virtual-office protocol (JSON + blob upload/download)
* ``/api/stream`` a Server-Sent Events feed so the dashboard updates live
* ``/``           the Virtual Office dashboard (``web/dashboard``)
* ``/desktop/``   the installable desktop companion / note browser (``web/desktop``)

Only the Python 3 standard library is used. Run it with::

    python3 bridge/server.py --port 8787 --data ~/.tilenote-bridge

Everything is local-network by default. Add ``--demo`` to let a simulator pace a few
agents so the dashboard can be explored without real workers reporting in.
"""

from __future__ import annotations

import argparse
import json
import mimetypes
import os
import queue
import signal
import socket
import sys
import threading
import time
import traceback
import urllib.parse
from http import HTTPStatus
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))

from storage import BridgeStore, now_ms, sanitize_content_type  # noqa: E402

VERSION = "1.1.0"
ROOT = HERE.parent
WEB_ROOT = ROOT / "web"
MAX_UPLOAD_BYTES = 64 * 1024 * 1024
ALLOWED_KINDS = {"library", "image", "audio", "export", "other"}


class Hub:
    """Fan-out to SSE listeners. Each listener gets its own bounded queue."""

    def __init__(self) -> None:
        self._lock = threading.Lock()
        self._listeners: set[queue.Queue] = set()

    def subscribe(self) -> queue.Queue:
        q: queue.Queue = queue.Queue(maxsize=8)
        with self._lock:
            self._listeners.add(q)
        return q

    def unsubscribe(self, q: queue.Queue) -> None:
        with self._lock:
            self._listeners.discard(q)

    def publish(self, payload: dict) -> None:
        # Holding the hub lock makes the drop-oldest step atomic for each listener,
        # so two concurrent publishers can never collide and lose the fresh frame.
        with self._lock:
            for q in self._listeners:
                try:
                    q.put_nowait(payload)
                except queue.Full:
                    try:
                        q.get_nowait()
                    except queue.Empty:
                        pass
                    try:
                        q.put_nowait(payload)
                    except queue.Full:
                        pass

    @property
    def listener_count(self) -> int:
        with self._lock:
            return len(self._listeners)


class BridgeApp:
    def __init__(self, data_dir: Path) -> None:
        self.store = BridgeStore(data_dir)
        self.hub = Hub()
        self.started_at = now_ms()

    def office_snapshot(self) -> dict:
        office = self.store.office()
        office["bridge"] = {
            "version": VERSION,
            "uptimeMs": now_ms() - self.started_at,
            "listeners": self.hub.listener_count,
        }
        return office

    def publish_office(self) -> None:
        try:
            self.hub.publish({"type": "office", "office": self.office_snapshot()})
        except Exception:  # noqa: BLE001 - a committed write must not become a 500
            traceback.print_exc()

    def publish_update(self, agent: dict | None, event: dict) -> None:
        try:
            self.hub.publish(
                {
                    "type": "update",
                    "agent": agent,
                    "event": event,
                    "office": self.office_snapshot(),
                }
            )
        except Exception:  # noqa: BLE001
            traceback.print_exc()


class BridgeHandler(BaseHTTPRequestHandler):
    server_version = f"TileNoteBridge/{VERSION}"
    protocol_version = "HTTP/1.1"
    timeout = 60

    # `app` is attached to the server instance by make_server().
    @property
    def app(self) -> BridgeApp:
        return self.server.app  # type: ignore[attr-defined]

    # ------------------------------------------------------------------ utilities
    def log_message(self, fmt: str, *args) -> None:  # noqa: A003
        if getattr(self.server, "quiet", False):
            return
        super().log_message(fmt, *args)

    def _cors(self) -> None:
        # Same-origin apps only: do not advertise cross-origin access. The desktop PWA
        # and dashboard are served from this origin, and the Android client is native.
        return

    def send_json(self, status: int, payload, extra: dict[str, str] | None = None) -> None:
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self.send_response(status)
        self._cors()
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("X-Content-Type-Options", "nosniff")
        if self.close_connection:
            self.send_header("Connection", "close")
        for key, value in (extra or {}).items():
            self.send_header(key, value)
        self.end_headers()
        if self.command != "HEAD":
            self.wfile.write(body)

    def send_error_json(self, status: int, message: str) -> None:
        self.send_json(status, {"error": message, "status": int(status)})

    def _body_error(self, status: int, message: str) -> None:
        # The request stream can no longer be trusted (partial/oversized/chunked body).
        self.close_connection = True
        self.send_error_json(status, message)

    def _reject_cross_site(self) -> bool:
        """Blocks browser CSRF from other origins while allowing native clients."""
        if self.headers.get("Transfer-Encoding"):
            self._body_error(400, "Transfer-Encoding is not supported")
            return True
        site = (self.headers.get("Sec-Fetch-Site") or "").lower()
        if site == "cross-site":
            self.close_connection = True
            self.send_error_json(403, "Cross-site requests are not allowed")
            return True
        origin = self.headers.get("Origin")
        host = self.headers.get("Host")
        if origin and host:
            parsed = urllib.parse.urlsplit(origin)
            if parsed.netloc.lower() != host.lower():
                self.close_connection = True
                self.send_error_json(403, "Cross-origin requests are not allowed")
                return True
        return False

    def _content_length(self, *, required: bool) -> int | None:
        raw_len = self.headers.get("Content-Length")
        if raw_len is None:
            if required:
                self._body_error(411, "Content-Length is required")
                return None
            return 0
        raw_len = raw_len.strip()
        if not raw_len.isdigit():
            self._body_error(400, "Invalid Content-Length")
            return None
        length = int(raw_len)
        return length

    def read_body(self, limit: int = MAX_UPLOAD_BYTES) -> bytes | None:
        if self.headers.get("Transfer-Encoding"):
            self._body_error(400, "Transfer-Encoding is not supported")
            return None
        length = self._content_length(required=True)
        if length is None:
            return None
        if length > limit:
            self._body_error(413, f"Body must be at most {limit} bytes")
            return None
        try:
            data = self.rfile.read(length)
        except OSError:
            self.close_connection = True
            return None
        if len(data) != length:
            self._body_error(400, "Incomplete body")
            return None
        return data

    def read_json(self) -> dict | None:
        # Small JSON only; reject absurd payloads before reading.
        length = self._content_length(required=False)
        if length is None:
            return None
        if length > 2 * 1024 * 1024:
            self._body_error(413, "JSON body too large")
            return None
        if length == 0:
            return {}
        try:
            raw = self.rfile.read(length)
        except OSError:
            self.close_connection = True
            return None
        if len(raw) != length:
            self._body_error(400, "Incomplete body")
            return None
        try:
            value = json.loads(
                raw.decode("utf-8"),
                parse_constant=lambda name: (_ for _ in ()).throw(ValueError(f"invalid {name}")),
            )
        except (UnicodeDecodeError, json.JSONDecodeError, ValueError):
            self._body_error(400, "Body is not valid JSON")
            return None
        if not isinstance(value, dict):
            self._body_error(400, "JSON body must be an object")
            return None
        return value

    def discard_body(self) -> None:
        """Consumes a small unread body so keep-alive framing stays in sync."""
        if self.headers.get("Transfer-Encoding"):
            self.close_connection = True
            return
        length = self._content_length(required=False)
        if length is None:
            return
        if length > 1024 * 1024:
            self.close_connection = True
            return
        if length == 0:
            return
        try:
            remaining = length
            while remaining > 0:
                chunk = self.rfile.read(min(remaining, 65536))
                if not chunk:
                    self.close_connection = True
                    return
                remaining -= len(chunk)
        except OSError:
            self.close_connection = True

    def query(self, name: str, default: str | None = None) -> str | None:
        values = urllib.parse.parse_qs(urllib.parse.urlsplit(self.path).query)
        got = values.get(name)
        return got[0] if got else default

    def path_parts(self) -> list[str]:
        path = urllib.parse.urlsplit(self.path).path
        parts: list[str] = []
        for raw in path.split("/"):
            if not raw:
                continue
            part = urllib.parse.unquote(raw)
            if part in {".", ".."} or any(ch in part for ch in ("/", "\\", "\x00")):
                raise ValueError("invalid path segment")
            parts.append(part)
        return parts

    # ------------------------------------------------------------------ routing
    def do_OPTIONS(self) -> None:  # noqa: N802
        self.discard_body()
        self.send_response(HTTPStatus.NO_CONTENT)
        self.send_header("Allow", "GET, POST, DELETE, OPTIONS")
        self.send_header("Content-Length", "0")
        if self.close_connection:
            self.send_header("Connection", "close")
        self.end_headers()

    def do_HEAD(self) -> None:  # noqa: N802
        self.do_GET()

    def do_GET(self) -> None:  # noqa: N802
        try:
            if self.command == "GET":
                self.discard_body()
            self.route_get()
        except (BrokenPipeError, ConnectionResetError):
            pass
        except ValueError as err:
            self._body_error(400, str(err) or "Invalid request path")
        except Exception:  # noqa: BLE001
            traceback.print_exc()
            self.close_connection = True
            try:
                self.send_error_json(500, "Internal bridge error")
            except OSError:
                pass

    def do_POST(self) -> None:  # noqa: N802
        try:
            if self._reject_cross_site():
                return
            self.route_post()
        except (BrokenPipeError, ConnectionResetError):
            pass
        except ValueError as err:
            self._body_error(400, str(err) or "Invalid request")
        except Exception:  # noqa: BLE001
            traceback.print_exc()
            self.close_connection = True
            try:
                self.send_error_json(500, "Internal bridge error")
            except OSError:
                pass

    def do_DELETE(self) -> None:  # noqa: N802
        try:
            if self._reject_cross_site():
                return
            self.route_delete()
        except (BrokenPipeError, ConnectionResetError):
            pass
        except ValueError as err:
            self._body_error(400, str(err) or "Invalid request")
        except Exception:  # noqa: BLE001
            traceback.print_exc()
            self.close_connection = True
            try:
                self.send_error_json(500, "Internal bridge error")
            except OSError:
                pass

    def do_PUT(self) -> None:  # noqa: N802
        self.discard_body()
        self.send_json(405, {"error": "Method not allowed", "status": 405})

    def route_get(self) -> None:
        parts = self.path_parts()

        if not parts:
            self.serve_file(WEB_ROOT / "dashboard" / "index.html")
            return

        if parts[0] == "api":
            self.api_get(parts[1:])
            return

        self.serve_static(parts)

    def route_post(self) -> None:
        parts = self.path_parts()
        if len(parts) >= 2 and parts[0] == "api":
            self.api_post(parts[1:])
            return
        self.discard_body()
        self.send_error_json(404, "Unknown endpoint")

    def route_delete(self) -> None:
        parts = self.path_parts()
        if len(parts) == 3 and parts[0] == "api" and parts[1] == "files":
            file_id = parts[2]
            self.discard_body()
            if self.app.store.delete_file(file_id):
                self.app.publish_office()
                self.send_json(200, {"deleted": True, "ok": True, "id": file_id})
            else:
                self.send_error_json(404, "File not found")
            return
        self.discard_body()
        self.send_error_json(404, "Unknown endpoint")

    # ------------------------------------------------------------------ API: GET
    def api_get(self, parts: list[str]) -> None:
        store = self.app.store
        if parts == ["health"]:
            self.send_json(
                200,
                {
                    "ok": True,
                    "name": "tilenote-bridge",
                    "version": VERSION,
                    "time": now_ms(),
                    "sseListeners": self.app.hub.listener_count,
                },
            )
            return

        if parts == ["devices"]:
            self.send_json(200, {"devices": store.devices()})
            return

        if parts == ["office"]:
            self.send_json(200, self.app.office_snapshot())
            return

        if parts == ["agents"]:
            self.send_json(200, {"agents": store.agents()})
            return

        if len(parts) == 2 and parts[0] == "agents":
            agent = store.agent(parts[1])
            if agent is None:
                self.send_error_json(404, "Agent not found")
            else:
                self.send_json(200, {"agent": agent})
            return

        if parts == ["events"]:
            since = _int_or(self.query("since"), 0)
            limit = _int_or(self.query("limit"), 100)
            self.send_json(200, {"events": store.events(since=since, limit=limit)})
            return

        if parts == ["files"]:
            kind = self.query("kind")
            if kind is not None and kind not in ALLOWED_KINDS:
                self.send_error_json(400, f"kind must be one of {sorted(ALLOWED_KINDS)}")
                return
            limit = _int_or(self.query("limit"), 100)
            files = store.files(kind=kind, limit=limit)
            self.send_json(200, {"files": [public_file(f) for f in files]})
            return

        if len(parts) >= 2 and parts[0] == "files":
            file_id = parts[1]
            if len(parts) == 3 and parts[2] == "meta":
                meta = store.file_meta(file_id)
                if meta is None:
                    self.send_error_json(404, "File not found")
                else:
                    self.send_json(200, {"file": public_file(meta)})
                return
            if len(parts) == 2:
                result = store.read_file(file_id)
                if result is None:
                    self.send_error_json(404, "File not found or blob missing")
                    return
                meta, data = result
                content_type = sanitize_content_type(meta["content_type"], guess=False)
                inline_ok = content_type.lower().startswith(("image/png", "image/jpeg", "image/gif", "image/webp", "audio/"))
                wants_download = self.query("download") in {"1", "true", "yes"}
                disposition = "inline" if inline_ok and not wants_download else "attachment"
                self.send_response(200)
                self._cors()
                self.send_header("Content-Type", content_type)
                self.send_header("Content-Length", str(len(data)))
                self.send_header("X-File-Name", urllib.parse.quote(meta["name"]))
                self.send_header("X-File-Sha256", meta["sha256"])
                self.send_header("X-File-Kind", meta["kind"])
                self.send_header("Cache-Control", "no-store")
                self.send_header("X-Content-Type-Options", "nosniff")
                self.send_header("Content-Security-Policy", "default-src 'none'; sandbox")
                self.send_header(
                    "Content-Disposition",
                    f"{disposition}; filename*=UTF-8''{urllib.parse.quote(meta['name'])}",
                )
                self.end_headers()
                if self.command != "HEAD":
                    self.wfile.write(data)
                return

        if parts == ["stream"]:
            if self.command == "HEAD":
                self.send_response(200)
                self.send_header("Content-Type", "text/event-stream; charset=utf-8")
                self.send_header("Cache-Control", "no-cache, no-transform")
                self.send_header("Content-Length", "0")
                self.end_headers()
                return
            self.serve_stream()
            return

        self.send_error_json(404, "Unknown endpoint")

    def serve_stream(self) -> None:
        q = self.app.hub.subscribe()
        self.close_connection = True
        try:
            self.send_response(200)
            self._cors()
            self.send_header("Content-Type", "text/event-stream; charset=utf-8")
            self.send_header("Cache-Control", "no-cache, no-transform")
            self.send_header("X-Accel-Buffering", "no")
            self.send_header("X-Content-Type-Options", "nosniff")
            self.end_headers()
            self.wfile.write(b"retry: 3000\n\n")
            self._sse_frame("office", {"type": "office", "office": self.app.office_snapshot()})
            while True:
                try:
                    payload = q.get(timeout=15)
                except queue.Empty:
                    self.wfile.write(b": keepalive\n\n")
                    self.wfile.flush()
                    continue
                self._sse_frame(payload.get("type", "update"), payload)
        except (BrokenPipeError, ConnectionResetError, OSError):
            pass
        finally:
            self.app.hub.unsubscribe(q)

    def _sse_frame(self, event: str, payload: dict) -> None:
        data = json.dumps(payload, ensure_ascii=False)
        self.wfile.write(f"event: {event}\ndata: {data}\n\n".encode("utf-8"))
        self.wfile.flush()

    # ------------------------------------------------------------------ API: POST
    def api_post(self, parts: list[str]) -> None:
        store = self.app.store

        if parts == ["devices", "register"]:
            body = self.read_json()
            if body is None:
                return
            device = store.register_device(
                str(body.get("name") or ""),
                str(body.get("kind") or "web"),
                str(body.get("deviceId") or body.get("id") or "") or None,
            )
            self.app.publish_office()
            self.send_json(201, {"device": device})
            return

        if parts == ["files"]:
            name = (
                self.query("name")
                or self.headers.get("X-File-Name")
                or "file.bin"
            )
            kind = self.query("kind") or self.headers.get("X-File-Kind") or "other"
            if kind not in ALLOWED_KINDS:
                self.discard_body()
                self.send_error_json(400, f"kind must be one of {sorted(ALLOWED_KINDS)}")
                return
            content_type = (
                self.query("contentType")
                or self.headers.get("X-Content-Type")
                or self.headers.get("Content-Type")
                or mimetypes.guess_type(name)[0]
                or "application/octet-stream"
            )
            device_id = self.query("deviceId") or self.headers.get("X-Device-Id")
            data = self.read_body()
            if data is None:
                return
            meta, created = store.save_file(name, data, kind=kind, content_type=content_type, device_id=device_id)
            self.app.publish_office()
            self.send_json(201 if created else 200, {"file": public_file(meta), "created": created})
            return

        if parts == ["events"]:
            body = self.read_json()
            if body is None:
                return
            message = str(body.get("message") or "").strip()
            if not message:
                self.send_error_json(400, "message is required")
                return
            agent_id = body.get("agentId") or None
            if agent_id and store.agent(str(agent_id)) is None:
                self.send_error_json(404, "Agent not found")
                return
            event = store.event(str(agent_id) if agent_id else None, str(body.get("kind") or "note"), message)
            self.app.publish_update(None, event)
            self.send_json(201, {"event": event})
            return

        if len(parts) == 3 and parts[0] == "agents" and parts[2] == "report":
            agent_id = parts[1]
            body = self.read_json()
            if body is None:
                return
            result = store.report(agent_id, body)
            if result is None:
                self.send_error_json(404, "Agent not found")
                return
            agent, event = result
            self.app.publish_update(agent, event)
            self.send_json(200, {"agent": agent, "event": event})
            return

        if parts == ["office", "reset"]:
            self.discard_body()
            store.reset_office(clear_events=True)
            self.app.publish_office()
            self.send_json(200, self.app.office_snapshot())
            return

        self.discard_body()
        self.send_error_json(404, "Unknown endpoint")

    # ------------------------------------------------------------------ static
    def serve_static(self, parts: list[str]) -> None:
        # /desktop (no trailing slash) must redirect so relative assets resolve.
        raw_path = urllib.parse.urlsplit(self.path).path
        if raw_path == "/desktop":
            self.send_response(301)
            self.send_header("Location", "/desktop/")
            self.send_header("Content-Length", "0")
            self.end_headers()
            return
        if raw_path == "/dashboard":
            self.send_response(301)
            self.send_header("Location", "/dashboard/")
            self.send_header("Content-Length", "0")
            self.end_headers()
            return

        # /desktop/... maps to web/desktop/..., everything else to web/.
        target = WEB_ROOT.joinpath(*parts)
        if parts and parts[0] == "desktop":
            target = WEB_ROOT.joinpath(*parts)
        elif parts and parts[0] == "dashboard":
            target = WEB_ROOT.joinpath(*parts)
        if target.is_dir():
            target = target / "index.html"
        try:
            resolved = target.resolve(strict=True)
        except FileNotFoundError:
            self.send_error_json(404, "Not found")
            return
        if not resolved.is_relative_to(WEB_ROOT.resolve()):
            self.send_error_json(403, "Forbidden")
            return
        self.serve_file(resolved)

    def serve_file(self, path: Path) -> None:
        try:
            data = path.read_bytes()
        except (FileNotFoundError, IsADirectoryError):
            self.send_error_json(404, "Not found")
            return
        content_type = mimetypes.guess_type(str(path))[0] or "application/octet-stream"
        if path.suffix == ".webmanifest":
            content_type = "application/manifest+json"
        if path.suffix in {".html", ".js", ".css", ".svg", ".webmanifest"}:
            content_type = f"{content_type}; charset=utf-8"
        self.send_response(200)
        self._cors()
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(data)))
        self.send_header("X-Content-Type-Options", "nosniff")
        if path.suffix == ".html":
            # The apps use inline scripts/styles, so keep the policy tight to local assets.
            self.send_header(
                "Content-Security-Policy",
                "default-src 'self'; img-src 'self' data: blob:; media-src 'self' blob:; "
                "style-src 'self' 'unsafe-inline'; script-src 'self' 'unsafe-inline'; "
                "connect-src 'self'; object-src 'none'; base-uri 'none'; frame-ancestors 'none'",
            )
        # The PWA service worker must never be cached hard; hashed-free static assets
        # revalidate so a bridge upgrade shows up on refresh.
        self.send_header("Cache-Control", "no-cache")
        if path.name == "sw.js":
            self.send_header("Service-Worker-Allowed", "/desktop/")
        self.end_headers()
        if self.command != "HEAD":
            self.wfile.write(data)


def public_file(meta: dict) -> dict:
    return {key: value for key, value in meta.items() if not key.startswith("_")}


def _int_or(value: str | None, default: int) -> int:
    try:
        return int(value) if value is not None else default
    except ValueError:
        return default


# ---------------------------------------------------------------------- demo mode
DEMO_SCRIPT = [
    ("working", "Sketching the Bindery widget for Redmi light theme", 0.18),
    ("working", "Wiring Compose state for the tab strip", 0.42),
    ("review", "Cross-checking REST schema against bridge/storage.py", 0.9),
    ("meeting", "Office sync: file-exchange handshake", 0.6),
    ("working", "Rendering ruled paper at 600% zoom", 0.55),
    ("blocked", "Waiting for an HTTPS endpoint to test assistant", 0.35),
    ("working", "Running bridge protocol tests", 0.74),
    ("coffee", "Refilling the virtual espresso machine", 0.0),
    ("done", "Shipped the library JSON download endpoint", 1.0),
    ("idle", "", 0.0),
]


def demo_loop(app: BridgeApp, stop: threading.Event) -> None:
    """Paces a handful of seats through the demo script so the office feels alive."""
    import random

    rng = random.Random(7)
    # Keep the two leads tidy; animate the mid/senior seats.
    hands_on = [a["id"] for a in app.store.agents() if a["seniority"] != "lead"]
    cursor = {agent_id: rng.randrange(len(DEMO_SCRIPT)) for agent_id in hands_on}
    tick = 0
    while not stop.wait(2.4):
        tick += 1
        # Advance three seats per tick.
        for _ in range(3):
            agent_id = rng.choice(hands_on)
            script = DEMO_SCRIPT[cursor[agent_id] % len(DEMO_SCRIPT)]
            cursor[agent_id] += 1
            status, task, progress = script
            # Make "working" feel continuous: wobble progress slightly each time.
            if status == "working":
                progress = min(0.97, round(progress + rng.random() * 0.12, 2))
            try:
                result = app.store.report(
                    agent_id,
                    {
                        "status": status,
                        "task": task,
                        "message": task or f"{status} at their desk",
                        "progress": progress,
                        "mood": rng.choice(["focused", "curious", "calm", "cheerful"]),
                        "kind": "report",
                        "xp": 3,
                    },
                )
            except Exception:  # noqa: BLE001
                continue
            if result:
                agent, event = result
                app.hub.publish(
                    {
                        "type": "update",
                        "agent": agent,
                        "event": event,
                        "office": app.office_snapshot(),
                        "demo": True,
                    }
                )
        if tick % 10 == 0:
            app.publish_office()


# ---------------------------------------------------------------------- server setup
class BridgeHTTPServer(ThreadingHTTPServer):
    daemon_threads = True
    allow_reuse_address = True
    request_queue_size = 64

    def __init__(self, address, handler, app: BridgeApp, quiet: bool = False):
        super().__init__(address, handler)
        self.app = app
        self.quiet = quiet


def lan_addresses() -> list[str]:
    addresses: list[str] = []
    try:
        hostname = socket.gethostname()
        for info in socket.getaddrinfo(hostname, None, family=socket.AF_INET):
            addr = info[4][0]
            if addr and not addr.startswith("127.") and addr not in addresses:
                addresses.append(addr)
    except OSError:
        pass
    if not addresses:
        try:
            with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as sock:
                sock.connect(("192.0.2.1", 9))  # no packets leave for a UDP connect
                addr = sock.getsockname()[0]
                if addr:
                    addresses.append(addr)
        except OSError:
            pass
    return addresses


def make_server(host: str, port: int, data_dir: Path, quiet: bool = False) -> BridgeHTTPServer:
    app = BridgeApp(data_dir)
    return BridgeHTTPServer((host, port), BridgeHandler, app=app, quiet=quiet)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="TileNote Bridge — file exchange + agent office")
    parser.add_argument("--host", default=os.environ.get("TILENOTE_BRIDGE_HOST", "0.0.0.0"))
    parser.add_argument("--port", type=int, default=int(os.environ.get("TILENOTE_BRIDGE_PORT", "8787")))
    parser.add_argument(
        "--data",
        default=os.environ.get("TILENOTE_BRIDGE_DATA", str(Path.home() / ".tilenote-bridge")),
        help="directory for bridge.db and uploaded blobs",
    )
    parser.add_argument("--demo", action="store_true", help="simulate agent activity for a lively dashboard")
    parser.add_argument("--quiet", action="store_true", help="silence per-request logs")
    args = parser.parse_args(argv)

    data_dir = Path(args.data).expanduser().resolve()
    server = make_server(args.host, args.port, data_dir, quiet=args.quiet)
    app: BridgeApp = server.app  # type: ignore[assignment]
    port = server.server_address[1]
    stop = threading.Event()

    if args.demo:
        thread = threading.Thread(target=demo_loop, args=(app, stop), daemon=True, name="bridge-demo")
        thread.start()

    print(f"TileNote Bridge {VERSION}")
    print(f"  data      {data_dir}")
    print(f"  office    http://localhost:{port}/")
    print(f"  desktop   http://localhost:{port}/desktop/")
    print(f"  api       http://localhost:{port}/api/health")
    for addr in lan_addresses():
        print(f"  network   http://{addr}:{port}/  (open this on the tablet / laptop)")
    if args.demo:
        print("  demo      on — simulated agents are reporting every ~2.4s")
    print("Press Ctrl+C to stop.", flush=True)

    def shutdown(_signum, _frame):
        stop.set()
        threading.Thread(target=server.shutdown, daemon=True).start()

    try:
        signal.signal(signal.SIGINT, shutdown)
        signal.signal(signal.SIGTERM, shutdown)
    except ValueError:
        pass  # not on the main thread (tests)

    try:
        server.serve_forever(poll_interval=0.25)
    finally:
        stop.set()
        server.server_close()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
