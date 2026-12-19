"""End-to-end tests for the TileNote Bridge over real HTTP.

Run from the repository root with::

    python3 -m unittest discover -s bridge -p 'test_*.py' -v
"""

from __future__ import annotations

import json
import sys
import tempfile
import threading
import time
import unittest
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))

from org import AGENTS, DEPARTMENTS, STATUSES  # noqa: E402
from server import make_server  # noqa: E402


class BridgeTestCase(unittest.TestCase):
    def setUp(self) -> None:
        self.tmp = tempfile.TemporaryDirectory(prefix="tilenote-bridge-test-")
        self.server = make_server("127.0.0.1", 0, Path(self.tmp.name), quiet=True)
        self.port = self.server.server_address[1]
        self.thread = threading.Thread(target=self.server.serve_forever, kwargs={"poll_interval": 0.05}, daemon=True)
        self.thread.start()
        self.base = f"http://127.0.0.1:{self.port}"

    def tearDown(self) -> None:
        self.server.shutdown()
        self.server.server_close()
        self.thread.join(timeout=3)
        self.tmp.cleanup()

    # ------------------------------------------------------------------ helpers
    def request(self, method: str, path: str, body: bytes | None = None, headers: dict | None = None):
        req = urllib.request.Request(self.base + path, data=body, method=method, headers=headers or {})
        try:
            with urllib.request.urlopen(req, timeout=5) as res:
                return res.status, dict(res.headers), res.read()
        except urllib.error.HTTPError as err:
            with err:
                return err.code, dict(err.headers), err.read()

    def json_request(self, method: str, path: str, payload: dict | None = None):
        body = json.dumps(payload).encode() if payload is not None else None
        headers = {"Content-Type": "application/json"} if body is not None else {}
        status, headers, raw = self.request(method, path, body, headers)
        return status, json.loads(raw.decode()) if raw else None

    def upload(self, name: str, data: bytes, kind: str = "other", content_type: str = "application/octet-stream", device: str | None = None):
        query = {"name": name, "kind": kind, "contentType": content_type}
        if device:
            query["deviceId"] = device
        return self._raw_upload(query, data)

    def _raw_upload(self, query, data, header_type: str | None = None):
        status, headers, raw = self.request(
            "POST",
            "/api/files?" + urllib.parse.urlencode(query),
            data,
            {"Content-Type": header_type or query["contentType"]},
        )
        return status, json.loads(raw.decode())

    def read_sse(self, count: int = 2, timeout: float = 4.0) -> list[tuple[str, dict]]:
        req = urllib.request.Request(self.base + "/api/stream", headers={"Accept": "text/event-stream"})
        res = urllib.request.urlopen(req, timeout=timeout)
        events: list[tuple[str, dict]] = []
        event_name = None
        try:
            deadline = time.time() + timeout
            while len(events) < count and time.time() < deadline:
                line = res.readline().decode("utf-8").strip()
                if line.startswith("event:"):
                    event_name = line.split(":", 1)[1].strip()
                elif line.startswith("data:"):
                    payload = json.loads(line.split(":", 1)[1].strip())
                    events.append((event_name or "message", payload))
                    event_name = None
        finally:
            res.close()
        return events

    # ------------------------------------------------------------------ office protocol
    def test_health_and_initial_office(self):
        status, body = self.json_request("GET", "/api/health")
        self.assertEqual(status, 200)
        self.assertTrue(body["ok"])
        self.assertEqual(body["name"], "tilenote-bridge")

        status, office = self.json_request("GET", "/api/office")
        self.assertEqual(status, 200)
        self.assertEqual(len(office["agents"]), 60)
        self.assertEqual(len(office["departments"]), len(DEPARTMENTS))
        self.assertEqual(office["stats"]["agents"], 60)
        self.assertEqual(office["stats"]["working"], 0)
        self.assertIn("bridge", office)
        ids = {a["id"] for a in office["agents"]}
        self.assertEqual(ids, {a["id"] for a in AGENTS})
        for agent in office["agents"]:
            self.assertIn(agent["status"], STATUSES)
            if agent["managerId"] is not None:
                self.assertIn(agent["managerId"], ids)
                self.assertNotEqual(agent["managerId"], agent["id"])

    def test_report_updates_agent_and_records_event(self):
        payload = {
            "status": "working",
            "task": "Building the tab strip",
            "message": "Started on the Compose tab strip",
            "progress": 0.4,
            "mood": "focused",
            "xp": 12,
        }
        status, result = self.json_request("POST", "/api/agents/a07/report", payload)
        self.assertEqual(status, 200)
        self.assertEqual(result["agent"]["status"], "working")
        self.assertEqual(result["agent"]["task"], "Building the tab strip")
        self.assertEqual(result["agent"]["progress"], 0.4)
        self.assertEqual(result["agent"]["xp"], 12)
        self.assertEqual(result["event"]["agentId"], "a07")
        self.assertEqual(result["event"]["message"], "Started on the Compose tab strip")

        _, office = self.json_request("GET", "/api/office")
        a07 = next(a for a in office["agents"] if a["id"] == "a07")
        self.assertEqual(a07["status"], "working")
        self.assertEqual(office["stats"]["working"], 1)
        self.assertEqual(office["events"][-1]["message"], "Started on the Compose tab strip")

        # A second report with only a message leaves the task and progress intact.
        status, result = self.json_request("POST", "/api/agents/a07/report", {"message": "Halfway through the layout pass", "kind": "note"})
        self.assertEqual(status, 200)
        self.assertEqual(result["agent"]["task"], "Building the tab strip")
        self.assertEqual(result["agent"]["progress"], 0.4)
        self.assertEqual(result["event"]["kind"], "note")
        self.assertEqual(result["agent"]["xp"], 17)

    def test_report_validation_and_unknown_agent(self):
        status, body = self.json_request("POST", "/api/agents/zzz/report", {"message": "hello"})
        self.assertEqual(status, 404)
        self.assertIn("error", body)

        status, _ = self.json_request("POST", "/api/agents/a01/report", {"progress": "not-a-number", "status": "bogus", "message": "x"})
        self.assertEqual(status, 200)
        _, agent = self.json_request("GET", "/api/agents/a01")
        self.assertIn(agent["agent"]["status"], STATUSES)
        self.assertIsInstance(agent["agent"]["progress"], float)

        status, _ = self.json_request("GET", "/api/agents/nope")
        self.assertEqual(status, 404)

    def test_bad_json_rejected(self):
        status, _, raw = self.request("POST", "/api/agents/a01/report", b"{not json", {"Content-Type": "application/json"})
        self.assertEqual(status, 400)
        self.assertIn("error", json.loads(raw))

    def test_events_feed_and_since_cursor(self):
        first = self.json_request("POST", "/api/events", {"message": "Office opened", "kind": "note"})[1]["event"]
        self.json_request("POST", "/api/events", {"agentId": "a03", "message": "Mira picked up the desk", "kind": "note"})
        status, data = self.json_request("GET", f"/api/events?since={first['id']}")
        self.assertEqual(status, 200)
        self.assertEqual(len(data["events"]), 1)
        self.assertEqual(data["events"][0]["agentId"], "a03")

        status, body = self.json_request("POST", "/api/events", {"message": "   "})
        self.assertEqual(status, 400)
        status, body = self.json_request("POST", "/api/events", {"agentId": "nobody", "message": "hi"})
        self.assertEqual(status, 404)
        self.assertIn("error", body)

    def test_reset_office(self):
        self.json_request("POST", "/api/agents/a05/report", {"status": "blocked", "task": "Waiting", "message": "Stuck"})
        status, office = self.json_request("POST", "/api/office/reset", {})
        self.assertEqual(status, 200)
        self.assertEqual(office["events"], [])
        self.assertEqual(office["stats"]["working"], 0)
        self.assertEqual(office["stats"]["blocked"], 0)
        self.assertTrue(all(a["status"] == "idle" and a["task"] == "" and a["xp"] == 0 for a in office["agents"]))

    def test_sse_stream_delivers_snapshot_then_update(self):
        req = urllib.request.Request(self.base + "/api/stream", headers={"Accept": "text/event-stream"})

        def publish_later():
            time.sleep(0.35)
            self.json_request("POST", "/api/agents/a10/report", {"status": "working", "task": "Canvas gestures", "message": "Pinch zoom fixed", "progress": 0.8})

        publisher = threading.Thread(target=publish_later, daemon=True)
        publisher.start()
        res = urllib.request.urlopen(req, timeout=5)
        event_name = None
        seen: list[tuple[str, dict]] = []
        deadline = time.time() + 4
        try:
            while len(seen) < 2 and time.time() < deadline:
                line = res.readline().decode().strip()
                if line.startswith("event:"):
                    event_name = line.split(":", 1)[1].strip()
                elif line.startswith("data:"):
                    payload = json.loads(line.split(":", 1)[1].strip())
                    seen.append((event_name, payload))
                    event_name = None
        finally:
            res.close()
            publisher.join(timeout=2)
        self.assertGreaterEqual(len(seen), 2)
        self.assertEqual(seen[0][0], "office")
        self.assertEqual(len(seen[0][1]["office"]["agents"]), 60)
        update = seen[1][1]
        self.assertEqual(update["type"], "update")
        self.assertEqual(update["agent"]["id"], "a10")
        self.assertEqual(update["agent"]["task"], "Canvas gestures")
        self.assertIn("office", update)

    # ------------------------------------------------------------------ file exchange
    def test_device_registration(self):
        status, body = self.json_request("POST", "/api/devices/register", {"name": "Redmi Pad SE", "kind": "tablet"})
        self.assertEqual(status, 201)
        self.assertEqual(body["device"]["kind"], "tablet")
        _, devices = self.json_request("GET", "/api/devices")
        self.assertEqual(len(devices["devices"]), 1)
        self.assertEqual(devices["devices"][0]["name"], "Redmi Pad SE")

    def test_file_upload_download_list_dedupe_delete(self):
        data = b'{"schemaVersion": 1, "notebooks": []}'
        status, result = self.upload("library.json", data, kind="library", content_type="application/json")
        self.assertEqual(status, 201)
        self.assertTrue(result["created"])
        file_id = result["file"]["id"]
        self.assertEqual(result["file"]["name"], "library.json")
        self.assertEqual(result["file"]["size"], len(data))
        self.assertEqual(result["file"]["url"], f"/api/files/{file_id}")

        # Same name+content dedupes; a changed library becomes a new file.
        status, again = self.upload("library.json", data, kind="library", content_type="application/json")
        self.assertEqual(status, 200)
        self.assertFalse(again["created"])
        self.assertEqual(again["file"]["id"], file_id)
        status, changed = self.upload("library.json", data + b" ", kind="library", content_type="application/json")
        self.assertEqual(status, 201)
        self.assertEqual(len(self.json_request("GET", "/api/files?kind=library")[1]["files"]), 2)

        status, headers, raw = self.request("GET", f"/api/files/{file_id}")
        self.assertEqual(status, 200)
        self.assertEqual(raw, data)
        self.assertEqual(headers.get("Content-Type"), "application/json")
        self.assertEqual(headers.get("X-File-Kind"), "library")
        self.assertIn(f"library.json", headers.get("Content-Disposition", "") + headers.get("X-File-Name", ""))

        status, meta = self.json_request("GET", f"/api/files/{file_id}/meta")
        self.assertEqual(status, 200)
        self.assertEqual(meta["file"]["sha256"], result["file"]["sha256"])

        status, body = self.json_request("DELETE", f"/api/files/{file_id}")
        self.assertEqual(status, 200)
        self.assertTrue(body["deleted"])
        status, _, _ = self.request("GET", f"/api/files/{file_id}")
        self.assertEqual(status, 404)
        status, _ = self.json_request("DELETE", f"/api/files/{file_id}")
        self.assertEqual(status, 404)

    def test_file_kind_validation_and_limits(self):
        query = urllib.parse.urlencode({"name": "x.bin", "kind": "malware"})
        status, _, raw = self.request("POST", "/api/files?" + query, b"abc", {"Content-Type": "application/octet-stream"})
        self.assertEqual(status, 400)
        self.assertIn("error", json.loads(raw))

        # Names are sanitised so they cannot escape the blob directory.
        status, result = self.upload("../../etc/passwd", b"hello", kind="other")
        self.assertEqual(status, 201)
        self.assertNotIn("/", result["file"]["name"])
        self.assertTrue((Path(self.tmp.name) / "blobs").is_dir())

    def test_office_stats_count_files_and_devices(self):
        self.upload("photo.png", b"\x89PNG fake", kind="image", content_type="image/png")
        self.json_request("POST", "/api/devices/register", {"name": "Laptop", "kind": "laptop"})
        _, office = self.json_request("GET", "/api/office")
        self.assertEqual(office["stats"]["files"], 1)
        self.assertEqual(office["stats"]["devices"], 1)

    # ------------------------------------------------------------------ static web apps
    def test_dashboard_and_desktop_are_served(self):
        status, headers, raw = self.request("GET", "/")
        self.assertEqual(status, 200)
        self.assertIn("text/html", headers.get("Content-Type", ""))
        self.assertIn(b"TileNote Virtual Office", raw)

        status, headers, raw = self.request("GET", "/desktop/")
        self.assertEqual(status, 200)
        self.assertIn(b"TileNote", raw)
        self.assertIn(b"Bridge", raw)

        status, _, raw = self.request("GET", "/desktop/app.js")
        self.assertEqual(status, 200)
        self.assertIn(b"/api/files", raw)
        self.assertIn(b"serviceWorker", raw)

        class NoRedirect(urllib.request.HTTPRedirectHandler):
            def redirect_request(self, *args, **kwargs):
                return None

        opener = urllib.request.build_opener(NoRedirect)
        try:
            opener.open(self.base + "/desktop", timeout=5)
            self.fail("expected a redirect")
        except urllib.error.HTTPError as err:
            self.assertEqual(err.code, 301)
            self.assertEqual(err.headers.get("Location"), "/desktop/")
            err.close()

        status, headers, raw = self.request("GET", "/desktop/manifest.webmanifest")
        self.assertEqual(status, 200)
        self.assertEqual(json.loads(raw)["display"], "standalone")

        status, _, _ = self.request("GET", "/desktop/sw.js")
        self.assertEqual(status, 200)

    def test_static_files_cannot_escape_web_root(self):
        for path in ("/..%2f..%2fREADME.md", "/desktop/..%2f..%2fREADME.md", "/%2e%2e/README.md"):
            status, _, _ = self.request("GET", path)
            self.assertIn(status, (400, 403, 404), path)

    def test_cors_preflight(self):
        # Same-origin only: no wildcard CORS, and mutating cross-site calls are blocked.
        status, headers, _ = self.request("OPTIONS", "/api/office")
        self.assertEqual(status, 204)
        self.assertIsNone(headers.get("Access-Control-Allow-Origin"))
        self.assertIn("GET", headers.get("Allow", ""))
        status, _, raw = self.request(
            "POST", "/api/office/reset", b"{}", {"Content-Type": "application/json", "Origin": "http://evil.example"}
        )
        self.assertEqual(status, 403)
        self.assertIn(b"error", raw)

    def test_report_malformed_values_are_safe(self):
        payloads = [
            {"status": ["working"], "xp": "abc", "mood": None, "progress": "bad"},
            {"status": {"x": 1}, "xp": None, "mood": "  focused  "},
            {"xp": 10**30},
        ]
        for payload in payloads:
            status, body = self.json_request("POST", "/api/agents/a07/report", payload)
            self.assertEqual(status, 200, payload)
            self.assertIn("agent", body)
        # JSON NaN is rejected instead of being stored as a progress value.
        status, _, raw = self.request(
            "POST", "/api/agents/a07/report", b'{"progress": NaN}', {"Content-Type": "application/json"}
        )
        self.assertEqual(status, 400)
        status, body = self.json_request("GET", "/api/events?since=999999999999999999999999999")
        self.assertEqual(status, 200)

    def test_upload_header_injection_and_inline_policy(self):
        bad_type = "text/html\r\nX-Injected: yes"
        query = urllib.parse.urlencode({"name": "evil.html", "kind": "other", "contentType": bad_type})
        status, result = self._raw_upload(
            {"name": "evil.html", "kind": "other", "contentType": bad_type},
            b"<script>alert(1)</script>",
            header_type="application/octet-stream",
        )
        self.assertEqual(status, 201)
        status, headers, raw = self.request("GET", result["file"]["url"])
        self.assertEqual(status, 200)
        self.assertIsNone(headers.get("X-Injected"))
        self.assertNotIn("text/html", headers.get("Content-Type", ""))
        self.assertIn("attachment", headers.get("Content-Disposition", ""))
        self.assertEqual(headers.get("X-Content-Type-Options"), "nosniff")

    def test_keepalive_does_not_desync_after_bad_body(self):
        import http.client

        conn = http.client.HTTPConnection("127.0.0.1", self.port, timeout=5)
        try:
            conn.request("POST", "/api/files?name=x.bin&kind=bogus", body=b"junk")
            res = conn.getresponse()
            res.read()
            self.assertEqual(res.status, 400)
            conn.request("GET", "/api/health")
            res = conn.getresponse()
            body = res.read()
            self.assertEqual(res.status, 200)
            self.assertTrue(json.loads(body)["ok"])
        finally:
            conn.close()

    def test_device_response_contract_and_sse_ping(self):
        status, body = self.json_request("POST", "/api/devices/register", {"name": "Pad", "kind": "android"})
        self.assertEqual(status, 201)
        self.assertEqual(body["device"]["id"], body["device"]["deviceId"])
        self.assertEqual(body["device"]["kind"], "android")
        status, devices = self.json_request("GET", "/api/devices")
        self.assertEqual(devices["devices"][0]["id"], body["device"]["id"])
        self.assertIn("createdAt", devices["devices"][0])
        status, headers, raw = self.request("GET", "/api/files/does-not-exist")
        self.assertEqual(status, 404)

    def test_device_register_reuses_supplied_id(self):
        status, first = self.json_request(
            "POST", "/api/devices/register", {"name": "Old name", "kind": "web", "deviceId": "stable-desktop-1"}
        )
        self.assertEqual(status, 201)
        self.assertEqual(first["device"]["id"], "stable-desktop-1")
        status, second = self.json_request(
            "POST", "/api/devices/register", {"name": "New name", "kind": "laptop", "deviceId": "stable-desktop-1"}
        )
        self.assertEqual(status, 201)
        self.assertEqual(second["device"]["id"], "stable-desktop-1")
        self.assertEqual(second["device"]["name"], "New name")
        self.assertEqual(second["device"]["kind"], "laptop")
        self.assertEqual(second["device"]["createdAt"], first["device"]["createdAt"])
        status, devices = self.json_request("GET", "/api/devices")
        self.assertEqual(len(devices["devices"]), 1)

        status, weird = self.json_request(
            "POST", "/api/devices/register", {"name": "x", "deviceId": "../evil id"}
        )
        self.assertEqual(status, 201)
        self.assertTrue(all(ch.isalnum() or ch in "-_" for ch in weird["device"]["id"]))

    def test_concurrent_uploads_and_reports_stay_consistent(self):
        import concurrent.futures

        def upload(i):
            bucket = i % 4
            status, body = self.upload(
                f"burst-{bucket}.png",
                bytes([bucket]) * (64 + bucket),
                kind="image",
                content_type="image/png",
                device="stress",
            )
            return status, body["file"]["id"]

        def report(i):
            status, _ = self.json_request(
                "POST",
                f"/api/agents/a{1 + (i % 60):02d}/report",
                {
                    "status": "working",
                    "task": f"swarm job {i}",
                    "progress": (i % 10) / 10,
                    "message": f"worker {i} reporting",
                    "kind": "swarm",
                    "xp": 1,
                },
            )
            return status

        with concurrent.futures.ThreadPoolExecutor(max_workers=12) as pool:
            uploads = list(pool.map(upload, range(24)))
            reports = list(pool.map(report, range(40)))

        self.assertTrue(all(status in (200, 201) for status, _ in uploads))
        self.assertEqual(len({file_id for _, file_id in uploads}), 4)
        self.assertTrue(all(status == 200 for status in reports))
        status, office = self.json_request("GET", "/api/office")
        self.assertEqual(status, 200)
        self.assertEqual(office["stats"]["files"], 4)
        self.assertEqual(len(office["agents"]), 60)
        self.assertGreaterEqual(len(office["events"]), 40)
        self.assertEqual(len({a["id"] for a in office["agents"]}), 60)
        # Every agent updated by the burst has a coherent, in-range progress value.
        for agent in office["agents"]:
            self.assertGreaterEqual(agent["progress"], 0.0)
            self.assertLessEqual(agent["progress"], 1.0)
            self.assertIn(agent["status"], STATUSES)


if __name__ == "__main__":
    unittest.main(verbosity=2)
