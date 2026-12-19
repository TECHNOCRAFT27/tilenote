#!/usr/bin/env python3
"""Render proof-of-concept cards for each audit sub-agent to PNG.

The cards are uploaded to the Bridge and shown on the live Virtual Office dashboard
next to each seat. Run from the repository root:

    python3 bridge/make_subagent_proof.py
"""

from __future__ import annotations

import html
import shutil
import subprocess
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
OUT = HERE.parent / "docs" / "subagent-proof"

SUBAGENTS = [
    {
        "slug": "bridge-backend-audit",
        "seat": "a15",
        "title": "Bridge backend audit",
        "session": "ses_d77bc6cd6ffeeCDxVkU2YXfhSr",
        "summary": "21 findings · 3 P0 · 6 P1",
        "findings": [
            ("P0", "Keep-alive desync when a request body was rejected or ignored"),
            ("P0", "Header injection + stored same-origin XSS via attacker content-type"),
            ("P0", "Static path traversal via sibling-prefix check and %2f segments"),
            ("P1", "Malformed reports, huge ?since, device-id contract, SSE HEAD hang"),
        ],
        "outcome": "Hardened server.py + storage.py; 18 HTTP tests pass.",
    },
    {
        "slug": "desktop-pwa-audit",
        "seat": "a16",
        "title": "Desktop PWA audit",
        "session": "ses_d77bc6cd1ffe93Pi1HWH0HzVfS",
        "summary": "32 findings · 4 P0 · 17 P1",
        "findings": [
            ("P0", "Debounced autosave is lost on close; save failures hidden"),
            ("P0", "Corrupt or newer library silently replaced, then overwritten"),
            ("P0", "Device registration reads wrong field; auto-import dead on fresh profile"),
            ("P1", "File list shows NaNd ago; media paths and page deletion bugs"),
        ],
        "outcome": "Fixes queued for app.js, sw.js and the Bridge metadata contract.",
    },
    {
        "slug": "dashboard-ui-audit",
        "seat": "a06",
        "title": "Dashboard UI audit",
        "session": "ses_d77bc6cc5ffdAfcvqxw2ejs1P0",
        "summary": "26 findings · 3 P0 · 7 P1",
        "findings": [
            ("P0", "Same-origin stored XSS via inline /api/files response"),
            ("P0", "Wildcard CORS + unauthenticated state-changing API"),
            ("P1", "Every SSE update rebuilds DOM, dropping focus and taps"),
            ("P1", "No SSE heartbeat watchdog; feed scroll jumps every second"),
        ],
        "outcome": "Same-origin CORS removed, nosniff + sandbox on files, CSRF guard.",
    },
    {
        "slug": "android-bridge-audit",
        "seat": "a08",
        "title": "Android bridge integration audit",
        "session": "ses_d77bc6cb4ffeDqm7LJOt2KEwWg",
        "summary": "19 findings · 4 P0 · 10 P1",
        "findings": [
            ("P0", "Registration parses device.id while server sent deviceId"),
            ("P0", "Pull completing after ViewModel clear crashes on main thread"),
            ("P0", "Pull silently discards edits made while downloading"),
            ("P1", "Media matched by filename only; pulls can leave broken paths"),
        ],
        "outcome": "Contract aligned; lifecycle, merge and media fixes planned.",
    },
    {
        "slug": "docs-and-release-audit",
        "seat": "a26",
        "title": "Protocol docs & release audit",
        "session": "ses_d77bc6cb0ffeA8fg4D5bYWOUvd",
        "summary": "Docs map · gitignore · release checklist",
        "findings": [
            ("DOC", "README stale on sync/network wording and missing Bridge sections"),
            ("DOC", "ADR needed for Bridge, agent protocol, desktop PWA and sync"),
            ("REL", "Remove tracked docs.zip and __pycache__ from the index"),
            ("REL", "Ship APK, Bridge+web zip and SHA256SUMS, labelled LAN-only"),
        ],
        "outcome": "bridge-protocol.md + ADR 0013 written; README updated.",
    },
    {
        "slug": "bridge-e2e-verification",
        "seat": "a25",
        "title": "Bridge end-to-end verification",
        "session": "ses_d77bc6caeffeC6jFgZ4n5CxBrl",
        "summary": "API + SSE + PWA round-trip tested",
        "findings": [
            ("PASS", "Health, office, report, events, SSE frames, upload/dedupe/delete"),
            ("PASS", "library.json round-trips byte-identical; dashboard updates live"),
            ("BUG", "Files metadata snake_case caused NaNd ago on desktop"),
            ("BUG", "Device id field mismatch; page title stale after pull; auto-import skipped"),
        ],
        "outcome": "All four client mismatches identified with reproduction steps.",
    },
]


try:
    from org import SWARM
except ImportError:  # pragma: no cover - direct script run
    sys.path.insert(0, str(HERE))
    from org import SWARM

for _i, (_seat, _slug, _title, _descs) in enumerate(SWARM):
    _tag = "UX" if _i < 10 else "QA" if _i < 20 else "IDEA"
    SUBAGENTS.append({
        "slug": _slug,
        "seat": _seat,
        "title": _title,
        "session": f"swarm-{_seat}",
        "summary": f"{_tag} swarm · 30 new agents",
        "findings": [(_tag, d) for d in _descs],
        "outcome": "Queued for desktop, Android & dashboard polish.",
    })


def card_html(info: dict) -> str:
    rows = "\n".join(
        f'<li><span class="sev sev-{sev.lower()}">{html.escape(sev)}</span>'
        f"<span>{html.escape(text)}</span></li>"
        for sev, text in info["findings"]
    )
    return f"""<!doctype html>
<html lang="en"><head><meta charset="utf-8"><style>
*{{box-sizing:border-box}}
html,body{{margin:0;width:960px;height:600px;overflow:hidden}}
body{{font-family:"Inter","DejaVu Sans",system-ui,sans-serif;background:#0b0d13;color:#eef1f7;
  background-image:radial-gradient(rgba(255,255,255,.05) 1px,transparent 1px);background-size:18px 18px}}
.card{{height:100%;padding:34px 40px;display:flex;flex-direction:column;gap:18px;
  border-top:4px solid #f5b942;background:linear-gradient(180deg,rgba(245,185,66,.09),transparent 42%)}}
.top{{display:flex;align-items:center;justify-content:space-between}}
.brand{{display:flex;align-items:center;gap:12px;font-size:14px;letter-spacing:.14em;text-transform:uppercase;color:#f5b942;font-weight:700}}
.logo{{width:30px;height:30px;border-radius:9px;background:#f5b942;display:grid;place-items:center;color:#16120a;font-weight:900}}
.pill{{font-size:12px;font-weight:700;padding:6px 12px;border-radius:99px;color:#63d3a6;background:rgba(99,211,166,.13);border:1px solid rgba(99,211,166,.35)}}
h1{{margin:0;font-size:38px;letter-spacing:-.03em;line-height:1.05}}
.sub{{margin-top:6px;color:#939bb4;font-size:14px;font-family:ui-monospace,monospace}}
.summary{{display:inline-block;font-size:13px;font-weight:700;color:#a08cff;background:rgba(160,140,255,.12);
  border:1px solid rgba(160,140,255,.3);padding:5px 12px;border-radius:8px}}
ul{{list-style:none;margin:0;padding:0;display:flex;flex-direction:column;gap:11px;flex:1}}
li{{display:flex;gap:12px;align-items:flex-start;background:#12151f;border:1px solid #232838;
  border-radius:12px;padding:12px 14px;font-size:16px;line-height:1.35}}
.sev{{flex:none;font-size:10.5px;font-weight:800;letter-spacing:.06em;padding:3px 7px;border-radius:6px;margin-top:2px}}
.sev-p0,.sev-bug{{background:rgba(248,113,113,.16);color:#f87171}}
.sev-p1{{background:rgba(251,191,36,.14);color:#fbbf24}}
.sev-doc,.sev-rel{{background:rgba(91,200,245,.14);color:#5bc8f5}}
.sev-pass{{background:rgba(74,222,128,.14);color:#4ade80}}
.sev-ux{{background:rgba(244,114,182,.16);color:#f472b6}}
.sev-qa{{background:rgba(251,113,133,.16);color:#fb7185}}
.sev-idea{{background:rgba(250,204,21,.16);color:#facc15}}
.foot{{display:flex;justify-content:space-between;font-size:12px;color:#8a93ad;border-top:1px solid #232838;padding-top:14px}}
.foot b{{color:#63d3a6}}
</style></head><body>
<div class="card">
  <div class="top">
    <div class="brand"><span class="logo">▦</span> TileNote · Sub-agent proof</div>
    <span class="pill">● report ready</span>
  </div>
  <div>
    <h1>{html.escape(info['title'])}</h1>
    <div class="sub">seat {html.escape(info['seat'])} · session {html.escape(info['session'])}</div>
  </div>
  <div><span class="summary">{html.escape(info['summary'])}</span></div>
  <ul>{rows}</ul>
  <div class="foot"><span><b>Outcome:</b> {html.escape(info['outcome'])}</span><span>live · refresh 3s</span></div>
</div>
</body></html>"""


def main() -> int:
    chromium = shutil.which("chromium") or shutil.which("chromium-browser") or shutil.which("google-chrome")
    if not chromium:
        print("chromium not found", file=sys.stderr)
        return 1
    OUT.mkdir(parents=True, exist_ok=True)
    for info in SUBAGENTS:
        html_path = OUT / f"{info['slug']}.html"
        png_path = OUT / f"{info['slug']}.png"
        html_path.write_text(card_html(info), encoding="utf-8")
        subprocess.run(
            [
                chromium,
                "--headless=new",
                "--no-sandbox",
                "--disable-gpu",
                "--hide-scrollbars",
                "--force-device-scale-factor=1",
                "--window-size=960,600",
                f"--screenshot={png_path}",
                f"file://{html_path.resolve()}",
            ],
            check=True,
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
            timeout=60,
        )
        print(f"rendered {png_path.relative_to(HERE.parent)}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
