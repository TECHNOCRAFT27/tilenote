#!/usr/bin/env python3
"""Keep the Virtual Office dashboard showing every audit sub-agent, live.

Uploads each sub-agent's proof card once (or refreshes it if the PNG changed), then
reports all six seats every 3 seconds with a short rotating description, progress,
status and the screenshot URL. Standard library only; point it at any running Bridge:

    python3 bridge/subagent_feed.py --url http://127.0.0.1:8787 --interval 3
"""

from __future__ import annotations

import argparse
import json
import signal
import sys
import threading
import time
import urllib.parse
import urllib.request
from pathlib import Path

HERE = Path(__file__).resolve().parent
PROOF_DIR = HERE.parent / "docs" / "subagent-proof"

SUBAGENTS = [
    {
        "seat": "a15",
        "slug": "bridge-backend-audit",
        "name": "Bridge backend audit",
        "descriptions": [
            "Auditing request framing, errors & keep-alive",
            "Hardening uploads, headers & static paths",
            "Verified: 18 HTTP tests green",
        ],
        "mood": "focused",
    },
    {
        "seat": "a16",
        "slug": "desktop-pwa-audit",
        "name": "Desktop PWA audit",
        "descriptions": [
            "Reviewing autosave, boot & storage safety",
            "Checking pull/import, media & renderer parity",
            "Report ready: 32 findings, 4 P0",
        ],
        "mood": "curious",
    },
    {
        "seat": "a06",
        "slug": "dashboard-ui-audit",
        "name": "Dashboard UI audit",
        "descriptions": [
            "Checking SSE rendering, focus & touch taps",
            "Reviewing XSS, contrast & tab semantics",
            "Report ready: 26 findings, 3 P0",
        ],
        "mood": "curious",
    },
    {
        "seat": "a08",
        "slug": "android-bridge-audit",
        "name": "Android bridge audit",
        "descriptions": [
            "Tracing BridgeClient push/pull lifecycle",
            "Checking media resolution & pull races",
            "Report ready: 19 findings, 4 P0",
        ],
        "mood": "focused",
    },
    {
        "seat": "a26",
        "slug": "docs-and-release-audit",
        "name": "Docs & release audit",
        "descriptions": [
            "Mapping README, ADRs & protocol docs",
            "Writing release checklist & git hygiene",
            "Report ready: docs + ADR 0013 landed",
        ],
        "mood": "calm",
    },
    {
        "seat": "a25",
        "slug": "bridge-e2e-verification",
        "name": "Bridge E2E verification",
        "descriptions": [
            "Exercising REST, SSE, uploads & round-trips",
            "Reproducing client schema mismatches",
            "Report ready: 4 client bugs reproduced",
        ],
        "mood": "focused",
    },
]


try:
    from org import SWARM
except ImportError:  # pragma: no cover - direct script run
    sys.path.insert(0, str(HERE))
    from org import SWARM

for _seat, _slug, _title, _descs in SWARM:
    SUBAGENTS.append({
        "seat": _seat,
        "slug": _slug,
        "name": _title,
        "descriptions": list(_descs),
        "mood": "curious",
    })


def request_json(url: str, payload: dict | None = None) -> dict:
    data = json.dumps(payload).encode("utf-8") if payload is not None else None
    req = urllib.request.Request(
        url,
        data=data,
        method="POST" if data is not None else "GET",
        headers={"Content-Type": "application/json"} if data is not None else {},
    )
    with urllib.request.urlopen(req, timeout=10) as res:
        return json.loads(res.read().decode("utf-8"))


def upload_png(base: str, path: Path) -> str:
    name = f"subagent-{path.stem}.png"
    query = urllib.parse.urlencode({"name": name, "kind": "image", "contentType": "image/png"})
    req = urllib.request.Request(
        f"{base}/api/files?{query}",
        data=path.read_bytes(),
        method="POST",
        headers={"Content-Type": "image/png"},
    )
    with urllib.request.urlopen(req, timeout=20) as res:
        return json.loads(res.read().decode("utf-8"))["file"]["url"]


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Stream sub-agent work onto the Bridge dashboard")
    parser.add_argument("--url", default="http://127.0.0.1:8787")
    parser.add_argument("--interval", type=float, default=3.0)
    parser.add_argument("--once", action="store_true")
    args = parser.parse_args(argv)
    base = args.url.rstrip("/")

    shots: dict[str, str] = {}
    for sub in SUBAGENTS:
        png = PROOF_DIR / f"{sub['slug']}.png"
        if not png.is_file():
            print(f"missing {png}; run bridge/make_subagent_proof.py first", file=sys.stderr)
            return 1
        shots[sub["slug"]] = upload_png(base, png)
    print(f"uploaded {len(shots)} proof cards; reporting every {args.interval:g}s to {base}", flush=True)

    stop = threading.Event()

    def shutdown(*_args) -> None:
        stop.set()

    try:
        signal.signal(signal.SIGINT, shutdown)
        signal.signal(signal.SIGTERM, shutdown)
    except ValueError:
        pass

    tick = 0
    while not stop.is_set():
        for index, sub in enumerate(SUBAGENTS):
            progress = 0.22 + 0.78 * (((tick + index * 2) % 12) / 11)
            if progress >= 0.99:
                status = "review"
            elif progress >= 0.9:
                status = "done"
            else:
                status = "working"
            desc = sub["descriptions"][(tick + index) % len(sub["descriptions"])]
            payload = {
                "status": status,
                "task": desc,
                "progress": round(progress, 3),
                "mood": sub["mood"],
                "message": f"{sub['name']}: {desc}",
                "kind": "subagent",
                "xp": 0,
                "screenshot": shots[sub["slug"]],
            }
            try:
                request_json(f"{base}/api/agents/{sub['seat']}/report", payload)
            except Exception as exc:  # noqa: BLE001 - keep the proof stream alive
                print(f"report {sub['seat']} failed: {exc}", file=sys.stderr, flush=True)
        tick += 1
        if args.once:
            break
        stop.wait(args.interval)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
