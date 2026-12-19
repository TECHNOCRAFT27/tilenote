"""Minimal SQLite + file-blob storage for the TileNote Bridge.

Four tables (devices, files, agents, events) and blobs on disk. Python's stdlib sqlite3
is the only database dependency; WAL keeps the SSE poller and writers from blocking each
other for long.
"""

from __future__ import annotations

import hashlib
import math
import re
import sqlite3
import threading
import time
import uuid
from pathlib import Path

from org import AGENTS, DEPARTMENTS, STATUSES

MAX_XP_STEP = 1_000_000
MAX_SQLITE_INT = 2**63 - 1
CONTENT_TYPE_RE = re.compile(r"^[A-Za-z0-9][A-Za-z0-9!#$&^_.+-]*/[A-Za-z0-9][A-Za-z0-9!#$&^_.+-]*(?:;\s*[A-Za-z0-9_.-]+=[A-Za-z0-9_.\"-]+)*$")


def sanitize_content_type(value: object, filename: str = "", *, guess: bool = True) -> str:
    """Only a strict `type/subtype` (plus safe parameters) may reach a header."""
    raw = str(value or "")
    if any(ord(ch) < 32 or ord(ch) == 127 for ch in raw):
        return "application/octet-stream"
    text = raw.strip()[:128]
    if CONTENT_TYPE_RE.fullmatch(text) and not text.lower().startswith("application/octet-stream"):
        return text
    guessed = None
    if guess and filename:
        import mimetypes

        guessed = mimetypes.guess_type(filename)[0]
    if guessed and CONTENT_TYPE_RE.fullmatch(guessed):
        return guessed
    return "application/octet-stream"

SCHEMA = """
CREATE TABLE IF NOT EXISTS devices (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    kind TEXT NOT NULL,
    created_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS files (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    size INTEGER NOT NULL,
    sha256 TEXT NOT NULL,
    kind TEXT NOT NULL,
    content_type TEXT NOT NULL,
    device_id TEXT,
    created_at INTEGER NOT NULL,
    blob_path TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS files_created ON files(created_at DESC);
CREATE INDEX IF NOT EXISTS files_kind ON files(kind, created_at DESC);

CREATE TABLE IF NOT EXISTS agents (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    role TEXT NOT NULL,
    department TEXT NOT NULL,
    level INTEGER NOT NULL,
    manager_id TEXT,
    seniority TEXT NOT NULL,
    desk INTEGER NOT NULL,
    status TEXT NOT NULL,
    task TEXT NOT NULL DEFAULT '',
    progress REAL NOT NULL DEFAULT 0,
    mood TEXT NOT NULL DEFAULT 'calm',
    xp INTEGER NOT NULL DEFAULT 0,
    screenshot TEXT NOT NULL DEFAULT '',
    updated_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS events (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    agent_id TEXT,
    kind TEXT NOT NULL,
    message TEXT NOT NULL,
    ts INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS events_ts ON events(id DESC);
"""


class _ClosingConnection(sqlite3.Connection):
    """Commit/rollback on exit, then actually close the handle.

    sqlite3.Connection's own context manager does not close the connection, which leaks
    file descriptors in a long-running threaded server if every request opens its own.
    """

    def __exit__(self, exc_type, exc, tb):
        try:
            return super().__exit__(exc_type, exc, tb)
        finally:
            self.close()


def now_ms() -> int:
    return int(time.time() * 1000)


class BridgeStore:
    """Thread-safe facade over one SQLite file and one blob directory."""

    def __init__(self, data_dir: str | Path):
        self.data_dir = Path(data_dir).expanduser().resolve()
        self.blob_dir = self.data_dir / "blobs"
        self.data_dir.mkdir(parents=True, exist_ok=True)
        self.blob_dir.mkdir(parents=True, exist_ok=True)
        self.db_path = self.data_dir / "bridge.db"
        self._lock = threading.RLock()
        self._init_db()

    # --- connection helpers ---------------------------------------------------------
    def _connect(self) -> sqlite3.Connection:
        conn = sqlite3.connect(self.db_path, timeout=10.0, factory=_ClosingConnection)
        conn.row_factory = sqlite3.Row
        conn.execute("PRAGMA journal_mode=WAL")
        conn.execute("PRAGMA foreign_keys=ON")
        return conn

    def _init_db(self) -> None:
        with self._lock, self._connect() as conn:
            conn.executescript(SCHEMA)
            columns = {row["name"] for row in conn.execute("PRAGMA table_info(agents)").fetchall()}
            if "screenshot" not in columns:
                conn.execute("ALTER TABLE agents ADD COLUMN screenshot TEXT NOT NULL DEFAULT ''")
            ts = now_ms()
            for agent in AGENTS:
                # Upsert the static roster while preserving live runtime fields.
                conn.execute(
                    """INSERT INTO agents
                       (id, name, role, department, level, manager_id, seniority, desk,
                        status, task, progress, mood, xp, updated_at)
                       VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                       ON CONFLICT(id) DO UPDATE SET
                         name=excluded.name, role=excluded.role,
                         department=excluded.department, level=excluded.level,
                         manager_id=excluded.manager_id, seniority=excluded.seniority,
                         desk=excluded.desk""",
                    (
                        agent["id"], agent["name"], agent["role"], agent["department"],
                        agent["level"], agent["managerId"], agent["seniority"], agent["desk"],
                        agent["status"], agent["task"], agent["progress"], agent["mood"],
                        agent["xp"], ts,
                    ),
                )
            conn.commit()

    # --- devices --------------------------------------------------------------------
    def register_device(self, name: str, kind: str, device_id: str | None = None) -> dict:
        clean_kind = "".join(ch for ch in str(kind or "web").strip().lower()[:24] if ch.isalnum() or ch in "-_")
        kind_value = clean_kind or "web"
        clean = (name or "Anonymous device").strip()[:80] or "Anonymous device"
        wanted = "".join(ch for ch in str(device_id or "").strip()[:32] if ch.isalnum() or ch in "-_")
        ts = now_ms()
        with self._lock, self._connect() as conn:
            if wanted:
                existing = conn.execute("SELECT * FROM devices WHERE id=?", (wanted,)).fetchone()
                if existing:
                    # Re-registering from the same install refreshes its label/kind without
                    # inflating the device count or changing the stable id.
                    conn.execute(
                        "UPDATE devices SET name=?, kind=? WHERE id=?",
                        (clean, kind_value, wanted),
                    )
                    conn.commit()
                    return {
                        "id": wanted,
                        "deviceId": wanted,
                        "name": clean,
                        "kind": kind_value,
                        "createdAt": existing["created_at"],
                    }
            new_id = wanted or uuid.uuid4().hex[:12]
            conn.execute(
                "INSERT INTO devices (id, name, kind, created_at) VALUES (?,?,?,?)",
                (new_id, clean, kind_value, ts),
            )
            conn.commit()
        return {"id": new_id, "deviceId": new_id, "name": clean, "kind": kind_value, "createdAt": ts}

    def devices(self) -> list[dict]:
        with self._connect() as conn:
            rows = conn.execute(
                "SELECT id, name, kind, created_at FROM devices ORDER BY created_at DESC, rowid DESC LIMIT 100"
            ).fetchall()
        return [
            {"id": row["id"], "name": row["name"], "kind": row["kind"], "createdAt": row["created_at"]}
            for row in rows
        ]

    # --- files ----------------------------------------------------------------------
    def save_file(
        self,
        filename: str,
        data: bytes,
        kind: str = "other",
        content_type: str = "application/octet-stream",
        device_id: str | None = None,
    ) -> tuple[dict, bool]:
        """Stores a blob. Returns (metadata, created). Identical sha256+name dedupes."""
        name = (filename or "file.bin").replace("/", "_").replace("\\", "_").strip()[:200] or "file.bin"
        digest = hashlib.sha256(data).hexdigest()
        kind = kind if kind in {"library", "image", "audio", "export", "other"} else "other"
        safe_type = sanitize_content_type(content_type, name)
        with self._lock, self._connect() as conn:
            existing = conn.execute(
                "SELECT * FROM files WHERE sha256=? AND name=? ORDER BY created_at DESC, rowid DESC LIMIT 1",
                (digest, name),
            ).fetchone()
            if existing:
                # Re-pushing an older file makes it the newest version again.
                ts = now_ms()
                conn.execute(
                    "UPDATE files SET created_at=?, kind=?, content_type=?, device_id=? WHERE id=?",
                    (ts, kind, safe_type, device_id, existing["id"]),
                )
                conn.commit()
                row = conn.execute("SELECT * FROM files WHERE id=?", (existing["id"],)).fetchone()
                return self._file_row(row), False
            file_id = uuid.uuid4().hex[:16]
            blob_key = file_id
            blob_path = self.blob_dir / blob_key
            tmp_path = self.blob_dir / f".{file_id}.tmp"
            ts = now_ms()
            try:
                tmp_path.write_bytes(data)
                tmp_path.replace(blob_path)
                conn.execute(
                    """INSERT INTO files
                       (id, name, size, sha256, kind, content_type, device_id, created_at, blob_path)
                       VALUES (?,?,?,?,?,?,?,?,?)""",
                    (file_id, name, len(data), digest, kind, safe_type, device_id, ts, blob_key),
                )
                conn.commit()
            except Exception:
                conn.rollback()
                for leftover in (tmp_path, blob_path):
                    try:
                        leftover.unlink(missing_ok=True)
                    except OSError:
                        pass
                raise
            row = conn.execute("SELECT * FROM files WHERE id=?", (file_id,)).fetchone()
        return self._file_row(row), True

    def files(self, kind: str | None = None, limit: int = 100) -> list[dict]:
        try:
            limit = max(1, min(int(limit), 500))
        except (TypeError, ValueError):
            limit = 100
        with self._connect() as conn:
            if kind:
                rows = conn.execute(
                    "SELECT * FROM files WHERE kind=? ORDER BY created_at DESC, rowid DESC LIMIT ?",
                    (kind, limit),
                ).fetchall()
            else:
                rows = conn.execute(
                    "SELECT * FROM files ORDER BY created_at DESC, rowid DESC LIMIT ?", (limit,)
                ).fetchall()
        return [self._file_row(row) for row in rows]

    def file_meta(self, file_id: str) -> dict | None:
        with self._connect() as conn:
            row = conn.execute("SELECT * FROM files WHERE id=?", (file_id,)).fetchone()
        return self._file_row(row) if row else None

    def _blob_path(self, key: str) -> Path:
        candidate = (self.blob_dir / key).resolve()
        if not candidate.is_relative_to(self.blob_dir.resolve()):
            raise ValueError("blob path escapes blob directory")
        return candidate

    def read_file(self, file_id: str) -> tuple[dict, bytes] | None:
        with self._lock, self._connect() as conn:
            row = conn.execute("SELECT * FROM files WHERE id=?", (file_id,)).fetchone()
            if not row:
                return None
            meta = self._file_row(row)
            try:
                data = self._blob_path(meta["_blob_key"]).read_bytes()
            except (OSError, ValueError):
                return None
            return meta, data

    def delete_file(self, file_id: str) -> bool:
        with self._lock, self._connect() as conn:
            row = conn.execute("SELECT blob_path FROM files WHERE id=?", (file_id,)).fetchone()
            if not row:
                return False
            conn.execute("DELETE FROM files WHERE id=?", (file_id,))
            conn.commit()
            try:
                self._blob_path(row["blob_path"]).unlink(missing_ok=True)
            except (OSError, ValueError):
                pass
        return True

    def latest_file(self, kind: str) -> dict | None:
        files = self.files(kind=kind, limit=1)
        return files[0] if files else None

    @staticmethod
    def _file_row(row: sqlite3.Row) -> dict:
        meta = dict(row)
        meta["createdAt"] = meta["created_at"]
        meta["contentType"] = meta["content_type"]
        meta["deviceId"] = meta["device_id"]
        meta["url"] = f"/api/files/{meta['id']}"
        meta["_blob_key"] = meta.pop("blob_path")
        return meta

    # --- agents / events ------------------------------------------------------------
    def agents(self) -> list[dict]:
        with self._connect() as conn:
            rows = conn.execute("SELECT * FROM agents ORDER BY id").fetchall()
        return [self._agent_row(row) for row in rows]

    def agent(self, agent_id: str) -> dict | None:
        with self._connect() as conn:
            row = conn.execute("SELECT * FROM agents WHERE id=?", (agent_id,)).fetchone()
        return self._agent_row(row) if row else None

    def report(self, agent_id: str, payload: dict) -> tuple[dict, dict] | None:
        """Applies a progress report and records the matching event, atomically."""
        with self._lock, self._connect() as conn:
            row = conn.execute("SELECT * FROM agents WHERE id=?", (agent_id,)).fetchone()
            if not row:
                return None
            raw_status = payload.get("status")
            status = raw_status if isinstance(raw_status, str) and raw_status in STATUSES else None
            message = str(payload.get("message") or "").strip()[:400]
            if status is None:
                status = "working" if message else row["status"]
            task = payload.get("task", row["task"])
            task = (str(task) if task is not None else "").strip()[:240]
            progress = payload.get("progress", row["progress"])
            try:
                progress_value = float(progress)
                if not math.isfinite(progress_value):
                    raise ValueError
                progress_value = max(0.0, min(1.0, progress_value))
            except (TypeError, ValueError):
                progress_value = float(row["progress"])
            raw_mood = payload.get("mood", row["mood"])
            mood = str(raw_mood).strip()[:24] if raw_mood is not None else row["mood"]
            mood = mood or row["mood"]
            if "xp" in payload:
                raw_xp = payload.get("xp")
                if raw_xp is None:
                    xp_delta = 0
                else:
                    try:
                        parsed_xp = float(raw_xp)
                        if not math.isfinite(parsed_xp):
                            raise ValueError
                        xp_delta = max(-MAX_XP_STEP, min(MAX_XP_STEP, int(parsed_xp)))
                    except (TypeError, ValueError, OverflowError):
                        xp_delta = 0
            else:
                xp_delta = 5
            screenshot = payload.get("screenshot", row["screenshot"])
            if screenshot is not None:
                shot = str(screenshot).strip()[:500]
                if not (shot == "" or shot.startswith("/api/files/") or shot.startswith("https://") or shot.startswith("http://")):
                    shot = row["screenshot"]
            else:
                shot = row["screenshot"]
            xp = int(row["xp"]) + xp_delta
            ts = now_ms()
            conn.execute(
                """UPDATE agents SET status=?, task=?, progress=?, mood=?, xp=?, screenshot=?, updated_at=?
                   WHERE id=?""",
                (status, task, progress_value, mood, xp, shot, ts, agent_id),
            )
            kind = str(payload.get("kind") or ("report" if message else "status")).strip()[:24] or "status"
            if not message:
                message = f"{status}: {task}" if task else status
            cur = conn.execute(
                "INSERT INTO events (agent_id, kind, message, ts) VALUES (?,?,?,?)",
                (agent_id, kind, message, ts),
            )
            event_id = cur.lastrowid
            conn.commit()
            agent_row = conn.execute("SELECT * FROM agents WHERE id=?", (agent_id,)).fetchone()
            event_row = conn.execute("SELECT * FROM events WHERE id=?", (event_id,)).fetchone()
        return self._agent_row(agent_row), self._event_row(event_row)

    def event(self, agent_id: str | None, kind: str, message: str) -> dict:
        ts = now_ms()
        if agent_id and not self.agent(agent_id):
            raise ValueError(f"unknown agent {agent_id}")
        with self._lock, self._connect() as conn:
            cur = conn.execute(
                "INSERT INTO events (agent_id, kind, message, ts) VALUES (?,?,?,?)",
                (agent_id, str(kind or "note").strip()[:24] or "note", str(message or "").strip()[:400] or "note", ts),
            )
            event_id = cur.lastrowid
            conn.commit()
            row = conn.execute("SELECT * FROM events WHERE id=?", (event_id,)).fetchone()
        return self._event_row(row)

    def events(self, since: int = 0, limit: int = 100) -> list[dict]:
        try:
            since = max(0, min(int(since), MAX_SQLITE_INT))
        except (TypeError, ValueError):
            since = 0
        try:
            limit = max(1, min(int(limit), 500))
        except (TypeError, ValueError):
            limit = 100
        with self._connect() as conn:
            rows = conn.execute(
                "SELECT * FROM events WHERE id > ? ORDER BY id ASC LIMIT ?", (since, limit)
            ).fetchall()
        return [self._event_row(row) for row in rows]

    def recent_events(self, limit: int = 80) -> list[dict]:
        with self._connect() as conn:
            rows = conn.execute(
                "SELECT * FROM events ORDER BY id DESC LIMIT ?", (limit,)
            ).fetchall()
        return [self._event_row(row) for row in reversed(rows)]

    def agents_updated_since(self, ts: int) -> list[dict]:
        with self._connect() as conn:
            rows = conn.execute(
                "SELECT * FROM agents WHERE updated_at > ? ORDER BY id", (int(ts),)
            ).fetchall()
        return [self._agent_row(row) for row in rows]

    def reset_office(self, clear_events: bool = True) -> None:
        ts = now_ms()
        with self._lock, self._connect() as conn:
            for agent in AGENTS:
                conn.execute(
                    """UPDATE agents SET status=?, task=?, progress=?, mood=?, xp=?, screenshot='', updated_at=?
                       WHERE id=?""",
                    (agent["status"], agent["task"], agent["progress"], agent["mood"],
                     agent["xp"], ts, agent["id"]),
                )
            if clear_events:
                conn.execute("DELETE FROM events")
            conn.commit()

    def office(self) -> dict:
        with self._connect() as conn:
            conn.execute("BEGIN")
            agent_rows = conn.execute("SELECT * FROM agents ORDER BY id").fetchall()
            event_rows = conn.execute("SELECT * FROM events ORDER BY id DESC LIMIT 80").fetchall()
            file_count = conn.execute("SELECT COUNT(*) FROM files").fetchone()[0]
            device_count = conn.execute("SELECT COUNT(*) FROM devices").fetchone()[0]
            conn.commit()
        agents = [self._agent_row(row) for row in agent_rows]
        events = [self._event_row(row) for row in reversed(event_rows)]
        return {
            "departments": [dict(dept) for dept in DEPARTMENTS],
            "agents": agents,
            "events": events,
            "stats": {
                "agents": len(agents),
                "working": sum(1 for a in agents if a["status"] == "working"),
                "blocked": sum(1 for a in agents if a["status"] == "blocked"),
                "done": sum(1 for a in agents if a["status"] == "done"),
                "files": int(file_count),
                "devices": int(device_count),
            },
            "serverTime": now_ms(),
        }

    @staticmethod
    def _agent_row(row: sqlite3.Row) -> dict:
        data = dict(row)
        return {
            "id": data["id"],
            "name": data["name"],
            "role": data["role"],
            "department": data["department"],
            "level": data["level"],
            "managerId": data["manager_id"],
            "seniority": data["seniority"],
            "desk": data["desk"],
            "status": data["status"],
            "task": data["task"],
            "progress": data["progress"],
            "mood": data["mood"],
            "xp": data["xp"],
            "screenshot": data.get("screenshot") or "",
            "updatedAt": data["updated_at"],
        }

    @staticmethod
    def _event_row(row: sqlite3.Row) -> dict:
        return {
            "id": row["id"],
            "agentId": row["agent_id"],
            "kind": row["kind"],
            "message": row["message"],
            "ts": row["ts"],
        }
