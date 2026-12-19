# 0013 — Local Bridge, desktop PWA, and a live agent office

- Status: accepted
- Date: 2026-12-18

## Context

The tablet app is deliberately offline and single-device: one `library.json` in
app-private storage, media referenced by absolute path. That is good for trust and
terrible for moving work between a tablet and a laptop, and it gives no way to see what a
multi-agent build is doing. The host already has Python 3 and Docker, and the project's
rule is that everything builds from the repository without new host tooling.

## Decision

Add three things that share one process and one protocol:

1. **A Python 3 standard-library server** (`bridge/`) on the LAN. It owns SQLite
   (`devices`, `files`, `agents`, `events`), a content-addressed blob directory, a REST
   API, and an SSE feed. No web framework, no ORM, no Node runtime.
2. **A browser desktop companion** (`web/desktop/`) served at `/desktop/`, installed as a
   PWA. It reads and writes the existing `library.json` schema instead of inventing a
   second document format.
3. **A virtual-office dashboard** (`web/dashboard/`) served at `/`, with a fixed roster of
   sixty seats in ten departments defined in `bridge/org.py` and re-seeded into SQLite
   on first run.

Android gains a `BridgeClient` and a Settings card that push and pull the library and its
media. Push is additive; pull is confirmed before it replaces local state.

## Why not a native desktop app

Tauri or Electron would add a Rust/Node toolchain, a per-platform installer, and a second
rendering implementation of the page model. A PWA runs on Windows, macOS, and Linux
browsers, installs from the same origin that already serves the API, and reuses the JSON
schema directly. The cost is that the companion cannot read the tablet's app-private
files itself — the Bridge is the exchange point, which is the requirement anyway.

## Why not WebSockets or a message broker

Server-Sent Events are one-way, which is all the dashboard needs, work over plain HTTP,
reconnect on their own with `retry:`, and need no extra dependency. Every frame carries a
full office snapshot, so a reconnecting client cannot end up with a stale patch history.
Reports go the other way as ordinary `POST`s.

## Consequences

- One `python3 bridge/server.py` gives file exchange, the desktop app, and the dashboard.
- The Bridge is unauthenticated and cleartext by design, for a trusted LAN. It must sit
  behind a TLS reverse proxy with authentication before any wider exposure.
- The roster lives in code, so agent IDs (`a01`–`a30`) are stable and the dashboard,
  demo simulator, and tests describe the same office.
- The library stays the single source of truth on the tablet; the Bridge stores versions
  rather than merging them. There is still no conflict resolution or CRDT.
- Media paths are absolute in the library, so a pull must rewrite paths after downloading
  missing media. That is implemented in `BridgeClient` and is the fragile part of sync.
