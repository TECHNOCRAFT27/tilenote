# TileNote Bridge protocol

The Bridge is a single-process Python 3 server (standard library only) that does three
jobs on your local network:

1. **File exchange** between the Android tablet and a laptop/desktop.
2. **Desktop companion** — a browser PWA that opens and edits the shared library.
3. **Virtual office** — a live dashboard where 60 agents across 10 departments report status over HTTP.

It binds `0.0.0.0:8787` by default, stores everything under `~/.tilenote-bridge`, and
serves both web apps from the same origin, so there is no build step and no CDN.

```bash
python3 bridge/server.py              # real use
python3 bridge/server.py --demo       # + simulated agent activity
python3 bridge/server.py --port 9000 --data /tmp/tn
```

Startup prints the local URLs and every LAN address:

```
office    http://localhost:8787/
desktop   http://localhost:8787/desktop/
api       http://localhost:8787/api/health
network   http://192.168.1.24:8787/  (open this on the tablet / laptop)
```

## Storage model

| Path | Purpose |
| --- | --- |
| `<data>/bridge.db` | SQLite: `devices`, `files`, `agents`, `events` |
| `<data>/blobs/<sha256>` | Uploaded bytes, content-addressed |
| `<data>/blobs/<sha256>.<ext>` | Same blob when the upload needs a file extension |

A file is deduplicated on `(sha256, name)`: re-uploading identical bytes under the same
name returns `200` with the existing record instead of writing a second copy. The office
roster itself is code (`bridge/org.py`), not data — it is re-seeded into `agents` on first
run so IDs are stable across machines.

## Endpoints

All responses are JSON unless stated. The API is same-origin by design: the dashboard and
desktop PWA are served from this origin, the Android client is native, and no wildcard
CORS headers are sent. Mutating browser requests are checked against `Origin` /
`Sec-Fetch-Site`, so another website cannot reset the office or upload files. The API is
still unauthenticated for native clients and meant for a trusted home/office LAN, not the
public internet.

### Health and devices

| Method | Path | Notes |
| --- | --- | --- |
| `GET` | `/api/health` | `{ok, name, version, time, sseListeners}` |
| `GET` | `/api/devices` | `{devices: [...]}` |
| `POST` | `/api/devices/register` | body `{name, kind}` → `201 {device}` |

`kind` is free-form but sanitized: the apps send `android`, `desktop`, or `web`. The
returned device has both `id` and a `deviceId` alias, plus camelCase `createdAt`; the
list endpoint uses the same shape.

### Files

| Method | Path | Notes |
| --- | --- | --- |
| `GET` | `/api/files?kind=&limit=` | metadata list, newest first |
| `GET` | `/api/files/{id}` | raw bytes, `Content-Disposition: inline` |
| `GET` | `/api/files/{id}?download=1` | raw bytes as an attachment |
| `GET` | `/api/files/{id}/meta` | `{file}` metadata only |
| `POST` | `/api/files` | raw body upload, see below |
| `DELETE` | `/api/files/{id}` | `{deleted, ok, id}` or `404` |

`kind` must be one of `library`, `image`, `audio`, `export`, `other`. Uploads are raw
bytes, not multipart, which keeps the Android client and `curl` equally simple:

```bash
curl -X POST "http://localhost:8787/api/files?name=library.json&kind=library&deviceId=laptop" \
     -H "Content-Type: application/json" --data-binary @library.json
```

Metadata can also travel as headers (`X-File-Name`, `X-File-Kind`,
`X-Content-Type`, `X-Device-Id`). The response is `201` when a new blob was written and
`200` when it deduplicated, both with `{file, created}`. The 64 MB body cap applies to
every upload; an oversized `Content-Length` is rejected before the body is read.

File metadata:

```json
{
  "id": "f3a1…",
  "name": "library.json",
  "kind": "library",
  "content_type": "application/json",
  "size": 41233,
  "sha256": "9f2c…",
  "device_id": "laptop",
  "created_at": 1766000000000,
  "createdAt": 1766000000000,
  "contentType": "application/json",
  "deviceId": "laptop",
  "url": "/api/files/f3a1…"
}
```

`createdAt`, `contentType`, and `deviceId` are aliases so browser clients and the
documented snake_case form both work.

Downloads also carry `X-File-Name` (percent-encoded), `X-File-Sha256`, and `X-File-Kind`
so a client can verify integrity and route the file without parsing headers of the body.

### Agents and the office

| Method | Path | Notes |
| --- | --- | --- |
| `GET` | `/api/office` | full snapshot: departments, agents, recent events, stats |
| `GET` | `/api/agents` | `{agents}` |
| `GET` | `/api/agents/{id}` | `{agent}` or `404` |
| `POST` | `/api/agents/{id}/report` | apply a progress report → `{agent, event}` |
| `POST` | `/api/office/reset` | reset all seats to idle and clear events |

An agent row:

```json
{
  "id": "a07", "name": "Kavi", "role": "Android UI Lead",
  "department": "android", "level": 1, "managerId": "a02",
  "seniority": "lead", "desk": 0,
  "status": "working", "task": "Panel tab strip", "progress": 0.62,
  "mood": "focused", "xp": 145, "screenshot": "/api/files/…",
  "updatedAt": 1766000000000
}
```

Departments are `exec`, `design`, `android`, `desktop`, `core`, `qa`, `ops`. Statuses are
`idle`, `working`, `meeting`, `review`, `blocked`, `done`, `coffee`. `level` is depth in
the org chart (0 = chief of staff), `managerId` points at another agent or is `null`.

### Reporting protocol

Any process can report for a seat. Everything is optional except that the seat must
exist; omitted fields keep their current value.

```bash
curl -X POST http://localhost:8787/api/agents/a07/report \
  -H 'Content-Type: application/json' \
  -d '{"status":"working","task":"Panel tab strip","progress":0.62,
       "mood":"focused","message":"Tab strip merged, running lint","kind":"report","xp":10}'
```

| Field | Type | Behaviour |
| --- | --- | --- |
| `status` | string | must be a known status, else the current status (or `working` if a message was sent) |
| `task` | string | trimmed to 240 chars |
| `progress` | number | clamped to `0.0 … 1.0`; non-numeric values are ignored |
| `mood` | string | trimmed to 24 chars |
| `message` | string | trimmed to 400 chars, stored as an event |
| `kind` | string | event kind, trimmed to 24 chars; defaults to `report` (with a message) or `status` |
| `xp` | number | added to the seat's XP, default `5`, `null` skips the award, values clamp to ±1,000,000 |
| `screenshot` | string | optional image URL (`/api/files/…` or `http(s)://`); shown on the dashboard |

The response contains the updated agent and the event that was recorded, and the same
payload is broadcast to every SSE listener. Reporting is atomic: the agent update and the
event insert happen in one SQLite transaction, so a crash cannot leave a task with no
history.

### Sub-agent proof stream

`bridge/subagent_feed.py` is the reference producer for a proof-of-concept office. It
uploads one work screenshot per audit sub-agent (kind `image`) and then reports all six
seats every 3 seconds with a rotating short description, progress, status and the
screenshot URL. The dashboard renders a proof strip above the floor: one card per seat
with the screenshot, description, status and progress, plus a full screenshot in the
inspector. `bridge/make_subagent_proof.py` renders the cards from HTML to PNG.

### Events

| Method | Path | Notes |
| --- | --- | --- |
| `GET` | `/api/events?since=&limit=` | ascending by id, `limit` clamped to 1…500 |
| `POST` | `/api/events` | body `{agentId?, kind?, message}` → `201 {event}` |

`since` is an event **id**, not a timestamp, so polling clients can page without gaps.

### Live stream

`GET /api/stream` is a Server-Sent Events feed. The server sends `retry: 3000`, then an
`office` frame with a full snapshot, then `update` frames as reports and events land, and
a `: keepalive` comment every 15 seconds. Each frame's `data` is the same JSON shape the
REST endpoints return:

```
event: update
data: {"type":"update","agent":{…},"event":{…},"office":{…}}
```

The dashboard treats `office` as a full replace and `update` as a patch, then reconnects
with backoff if the stream drops. Because every frame carries a full snapshot, a client
that misses frames while reconnecting recovers without a separate sync step.

## Desktop companion

`/desktop/` is an installable PWA (`manifest.webmanifest`, `sw.js`) that caches its own
shell for offline use. It reads the same `library.json` schema as the Android app
(`schemaVersion`, notebooks → pages → strokes/elements) and can:

- open a local `library.json` from disk or from the bridge,
- draw with pen/highlighter/eraser, undo/redo, add pages and notebooks,
- export the current page to PNG,
- upload the library or any file to the bridge, and pull the newest library back,
- resolve media paths against `/api/files/{id}` when a pulled library references
  bridge-hosted images or audio.

Push is non-destructive: the uploaded library becomes a new file record and the previous
one stays until deleted. Pull asks for confirmation before replacing the local library,
because the local copy may contain newer edits.

## Android client

`BridgeClient.kt` uses `HttpURLConnection` against the same endpoints. The Settings →
**Bridge & file exchange** card stores the base URL, registers the device, pushes the
library plus any media it references, and pulls the newest library. On pull, missing
media is downloaded and the absolute media paths in the library are rewritten to the new
local files before the store is replaced.

Cleartext HTTP is enabled in the manifest specifically so a LAN bridge can be reached by
IP address. If the bridge is exposed beyond a trusted network, put it behind a reverse
proxy that adds TLS and authentication — the bridge itself has neither.

## Limits and failure behaviour

- Upload body cap: 64 MB (`MAX_UPLOAD_BYTES`); JSON body cap: 2 MB.
- Malformed JSON returns `400` with `{error}`; unknown routes return `404`.
- A missing blob row or missing file on disk returns `404`, never a zero-byte `200`.
- Static file serving is path-checked with `Path.is_relative_to` against `web/`, and
  decoded segments containing `/`, `\`, `..`, or NUL are rejected.
- Uploaded files are served with `X-Content-Type-Options: nosniff`; only raster images
  and audio are inline, everything else is an attachment, and file responses carry a
  sandboxing CSP. Content types are validated and stripped of control characters.
- Request bodies are drained or the connection is closed on early errors, so HTTP/1.1
  keep-alive cannot desync. `Transfer-Encoding` is rejected, and JSON `NaN`/`Infinity`
  are invalid.
- SQLite connections are opened per request and closed deterministically; the store is
  guarded by a lock so the demo simulator and HTTP handlers can write concurrently.
- `SIGINT`/`SIGTERM` shut the server down cleanly, which is what the CLI and any service
  manager rely on.

## Tests

```bash
python3 bridge/test_bridge.py
```

The suite starts a real server on an ephemeral port with a temporary data directory and
covers health, device registration, upload/dedupe/download/delete, kind validation,
agent reporting and validation, event paging, office reset, static hosting, and the SSE
handshake.
