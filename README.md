# TileNote

An offline-first handwritten notebook for Android tablets. M2 is a daily-use prototype:
a Jetpack Compose shell around a custom Android `View` that draws ink with `Canvas`.

<p align="center"><em>Quiet tablet notes · Xiaomi-inspired light surfaces · local by default</em></p>

## What M2 is

- **An empty, local library** on first launch: create notebooks, add pages, write.
- **Three-area shell**: navigation rail, folders, pages, and a large writing workspace.
  The folder and page columns are resizable on wide screens.
- **Internal Auto-Tile workspace** (not Linux window management). Open up to four pages:
  one panel is full width, two split side by side, three use one large panel plus two
  stacked, four become a grid. Switch between **Auto**, **Main**, and **Grid**, drag the
  split handles, focus a panel, maximise it, or close it. Undo history is per panel.
  A tab strip lists the open pages once there is more than one, and **Focus** maximises
  the active page and hides the side columns for full-screen writing.
- **Tool dock**: pen, pencil, highlighter, eraser; three quick sizes plus a continuous
  thickness slider; an eight-colour ink palette plus six highlighter colours; a custom
  HSV colour picker with a saved dock palette; undo/redo. All controls are touch-sized.
  The dock can be docked to the bottom or **floated** and dragged anywhere; its position
  and its visible sections survive a relaunch.
- **Appearance**: Redmi-style light surfaces and yellow accent by default, with dark or
  custom themes available in Settings. Accent, toolbar, and page colours can be changed;
  up to 12 named themes can be saved and re-applied.
- **Paper styles**: dots, ruled, or blank, applied to every page from Settings.
- **Media on the page**: insert an image, paste one from the clipboard, a link, or an
  audio clip, or record a voice note with the microphone. Images can be dragged, resized,
  rotated, cropped, snapped to an aspect ratio, and placed either above the ink or
  beneath it so handwriting draws over the photo. Image files are decoded with a cache.
  Recordings show their duration, play/pause from the page, and ask before deletion.
- **Smart calculator**: a dependency-free expression evaluator (precedence, brackets,
  powers, percent, `sqrt`, `log`, `sin`, …) with the result insertable on the page as a
  text card.
- **Optional assistant**: on-device answers for counts, outlines, dates, and sums need no
  setup. A user-configured HTTPS, OpenAI-compatible endpoint and key enable external
  answers; the key stays in app-private preferences, is never written to the library,
  and is only sent to that endpoint when the user presses **Ask model**. The assistant is
  explicit about being unconfigured rather than pretending to answer.
- **Export**: write the focused page to a user-chosen PDF or PNG through the Storage
  Access Framework (no storage permission).
- **Canvas viewport** from 10% to 600%: two-finger pinch zoom and two-finger pan on the
  page, a logarithmic top-bar slider (with ±10% buttons where space allows), and a
  reset-to-100% control. Each open panel keeps its own viewport, and pan is clamped so
  the page cannot be lost.
- **Remembered sidebars**: the folder and page columns can be hidden from the rail, and
  their visibility survives a relaunch.
- **Local persistence** to one versioned JSON file with crash-safe writes, saved after
  every change. Notebook folders are derived from the notebook's subject, so the library
  schema did not need a migration.
- Search across notebook titles, subjects, and page titles.

M2 is still deliberately small. There is no account, telemetry, cloud, stylus pressure,
tilt, hover, palm rejection, full text editing layer, page reordering, or partial-pixel
erasing. Network access is used only by the opt-in assistant and the opt-in local Bridge.

## Desktop companion, Bridge, and live office

Three pieces ship alongside the tablet app, all from the same repository and with no
build step or third-party dependency:

- **Bridge** (`bridge/`) — a Python 3 standard-library server that stores files in
  SQLite, serves both web apps, and exposes a REST + Server-Sent Events API on the LAN.
- **Desktop companion** (`web/desktop/`) — an installable PWA at `/desktop/` that opens
  the same `library.json` the tablet writes, draws with pen/highlighter/eraser, exports
  PNG, and pushes or pulls the library and its media. It now opens in a **Glass dark**
  theme (switch to Paper light), shows a six-step first-run tutorial, explains every
  tool button with a hover tip + example, and can delete pages, notebooks and placed
  images as well as bridge files.
- **Virtual office** (`web/dashboard/`) — a live floor plan at `/` with ten
  departments, sixty agent seats, full-text search and status filters, an org chart,
  an activity feed, live standup and per-agent inspectors, updated over SSE.
- **Download site** (`web/site/`) — a plain-language glass landing page at `/site/`
  with download links, feature cards and a 30-second getting-started guide.

```bash
python3 bridge/server.py --demo     # dashboard at http://localhost:8787/
python3 bridge/test_bridge.py       # 20 end-to-end HTTP tests
python3 bridge/subagent_feed.py     # stream audit + UX swarm onto the dashboard
```

`subagent_feed.py` uploads a proof card per sub-agent and reports all 36 seats (the
original 6 audit agents plus 30 new UX, experience-QA and innovation agents) every 3
seconds, so the dashboard shows each one's screenshot, short description, status and
progress live. Regenerate the 36 cards with `python3 bridge/make_subagent_proof.py`; the
rendered PNGs and their source HTML live in [`docs/subagent-proof/`](docs/subagent-proof/).

Startup prints the LAN URL to open on the tablet or laptop. On the tablet, Settings →
**Bridge & file exchange** takes that URL; **Push** uploads the library and its media,
**Pull** fetches the newest library and asks before replacing the local one. Push is
additive — earlier library versions stay on the bridge until deleted.

The API is intentionally unauthenticated and cleartext: it is for a trusted home or
office network. Put it behind a TLS reverse proxy with authentication before exposing it
beyond one. The full endpoint list, agent report schema, and storage layout are in
[`docs/bridge-protocol.md`](docs/bridge-protocol.md).

## Layout

```
┌────┬──────────┬────────────────┬──────────────────────────────┐
│ T  │ Folders  │ Pages          │ Notebook · Page 3/12         │
│ ▣  │ All notes│ ▸ Biology      │  ┌─────────┬──────────────┐  │
│ ▤  │ Biology 3│   Organelles   │  │         │              │  │
│ ⚙  │ Maths   2│   Mitosis      │  │  paper  │    paper     │  │
│    │          │ ▸ Maths        │  │         │              │  │
│    │          │   Vectors      │  └─────────┴──────────────┘  │
│    │          │                │  [Pen Pencil Marker Eraser]  │
└────┴──────────┴────────────────┴──────────────────────────────┘
```

Below 900 dp the shell collapses to the rail plus the pages column; opening a page
shows the workspace alone with a back arrow. Android back follows the same path
(workspace → pages, settings → workspace, full screen → tiled shell).

## Build and run

Everything runs through Docker. The host needs Docker, Python 3, and nothing else —
no JDK, no Android SDK, no Android Studio, no `sudo`.

```bash
./cli/tilenote setup     # build the pinned Android image (first run downloads ~2 GB)
./cli/tilenote doctor    # docker, image, wrapper, device
./cli/tilenote build     # assemble the debug APK
./cli/tilenote test      # JVM unit tests for the core module
./cli/tilenote lint      # Android lint report
./cli/tilenote install   # install on a USB-connected tablet
./cli/tilenote run       # install + launch
./cli/tilenote clean     # remove local build outputs
```

`install`/`run` use a host `adb` when present, otherwise the image's `adb` with
`/dev/bus/usb` passed through (requires Docker privileges for that one command).

Gradle caches live in the named volume `tilenote-gradle`. If an earlier build was killed,
the CLI stops its own leftover containers and clears the stale Gradle lock files before
the next build, so the shared cache cannot deadlock.

Detailed tablet steps and the acceptance checklist are in
[`docs/device-testing.md`](docs/device-testing.md).

On the Xiaomi Redmi Pad SE: enable **Developer options → USB debugging** and
**Install via USB**. HyperOS can refuse `adb install` until those are enabled; the CLI
prints the device error verbatim instead of guessing.

## Project structure

```
app/                         Android app
  ui/theme/                  colours, type scale, dimensions, hand-drawn glyph icons
  ui/App.kt                  shell: rail, resizable folders/pages columns, focus mode
  ui/library/                folder sidebar and notebook/page list, search, rename
  ui/workspace/              Auto-Tile grid, page panels, media overlays, tool dock
  ui/assistant/              on-device helper, optional HTTPS model client, key store
  ui/canvas/InkCanvasView    custom View: MotionEvent + Canvas
  ui/WorkspaceViewModel.kt   panels, tool state, per-panel undo, media, export
  render/PageRenderer.kt     shared page drawing for the canvas and exports
  export/PageExporter.kt     PNG/PDF output through SAF
core/document/               pure Kotlin/JVM, no Android imports
  calc/                      dependency-free expression parser
  model/                     Library, Notebook, Page, Stroke, Element, theme, dock
  layout/                    normalised Auto-Tile solver (1–4 panels)
  codec/                     versioned kotlinx.serialization envelope
  store/                     atomic file store with backup
  edit/                      undo stack, eraser hit-testing
bridge/                      Python 3 stdlib Bridge: REST, SSE, SQLite, static hosting
  server.py                  HTTP API, SSE hub, demo simulator, LAN URLs
  storage.py                 SQLite schema, blobs, agents, events, office snapshot
  org.py                     ten departments, sixty stable agent seats + UX swarm tasks
  test_bridge.py             end-to-end HTTP suite
  subagent_feed.py           live sub-agent proof stream (screenshots + reports, 3s)
  make_subagent_proof.py     renders the proof cards in docs/subagent-proof/
web/dashboard/               live virtual-office dashboard (served at /)
web/desktop/                 installable desktop companion PWA (served at /desktop/)
web/site/                    glass download / landing page (served at /site/)
docs/subagent-proof/         per-sub-agent work screenshots shown on the dashboard
docs/screenshots/            dashboard/desktop captures used in docs
cli/tilenote                 Python 3 standard library CLI
docker/Dockerfile.android    JDK 21 + Android SDK 36 + Gradle 8.14.8
docs/adr/                    architecture decisions
docs/bridge-protocol.md      Bridge endpoints, report schema, storage, limits
docs/device-testing.md       tablet setup and acceptance checklist
prototype/                   throwaway HTML exploration (not built or shipped)
```

## Data

- File: app-private `files/tilenote/library.json`.
- Media: app-private `files/media/`; referenced by absolute path in the JSON. Voice notes
  are `voice-<uuid>.m4a` in the same folder.
- Format: pretty-printed JSON with `schemaVersion`.
- Every change is written to a temp file, flushed with `fsync`, preceded by a `.bak`
  copy, then moved into place atomically.
- If the primary file is corrupt, the backup is read.
- A file from a newer schema is refused instead of silently losing fields.
- Panel layout, split ratios, per-panel viewport, open tabs, full-screen state, and tool
  choices are session state. The library, paper style, sidebar visibility, dock position
  and sections, theme colours and saved themes, saved custom colours, and the last-open
  notebook/page id are persisted.
- The optional assistant endpoint, model name, and key live in app-private
  `SharedPreferences` (`assistant`), never in `library.json`, and are excluded from cloud
  backup and device transfer by `backup_rules.xml` / `data_extraction_rules.xml`.
  Removing the key returns the assistant to on-device mode.

## Pinned toolchain

| Part | Version |
| --- | --- |
| Gradle | 8.14.8 |
| Android Gradle Plugin | 8.13.2 |
| JDK | 21 |
| Kotlin + Compose compiler | 2.5.0 |
| Compose BOM | 2026.06.01 |
| compileSdk / targetSdk | 36 / 36 |
| minSdk | 26 |

Compose BOM 2026.12.00 was rejected because it requires `compileSdk 37` and AGP 9.1+;
staying on AGP 8.13.x keeps the build on a stable, well-understood Gradle plugin.

## Verified vs unverified

Verified on this machine (2026-12-09) inside `tilenote-android:36`:

| Check | Result |
| --- | --- |
| `:app:assembleDebug` | **passes** — `app/build/outputs/apk/debug/app-debug.apk` |
| Version | 0.2.0 (versionCode 2, M2) |
| APK size | 12,339,245 bytes (≈ 11.8 MiB) |
| `aapt2 dump badging` | package `dev.tilenote.app`, minSdk 26, target/compile 36, launchable `dev.tilenote.app.MainActivity` |
| Native ABIs | `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64` (arm64 covers the Redmi Pad SE) |
| `:core:document:test` | **25 / 25 pass** — codec with elements, image transform fields and voice-note duration, newer-schema refusal, legacy defaults, saved custom colours, UI preferences (including dock position/groups), theme settings/normalisation/saved themes, dock-group normalisation, zoom/log-slider mapping, paper styles, atomic store + backup recovery, empty library, undo/redo, eraser geometry, Auto-Tile solver, calculator precedence/errors/formatting |
| `:app:lintDebug` | build passes; **0 errors, 10 warnings** (five “newer dependency” notes and five KTX style suggestions) |

The five dependency warnings are deliberate: `activity-compose 1.13.0`, `lifecycle 2.11.1`
and `core-ktx 1.19.1` declare `minCompileSdk 37` and AGP 9.1, so staying on compileSdk 36
and AGP 8.13.2 means pinning their last compatible releases.

**Not verified yet — requires the tablet:**

- Compose rendering on a real display, touch drawing, marker translucency, eraser feel.
- Two-finger pan/pinch feel, viewport clamping at 10% and 600%, the log-slider feel,
  and media-chip alignment at the end of a gesture.
- Tab strip hit targets, tab close, and full-screen enter/exit with multiple panels.
- Sidebar visibility surviving a force-stop, and the rail toggles at tablet width.
- Auto-Tile resizing by finger, panel focus/maximise/close, per-panel undo isolation.
- Media insertion (image/link/audio), voice recording and permission handling, audio
  playback, and SAF export on HyperOS.
- Persistence across a process kill, rotation, Android back, focus/master transitions.
- HyperOS install behaviour (`INSTALL_FAILED_USER_RESTRICTED` and friends).
- Performance on the Snapdragon 680 with several open panels and media-heavy pages.
- Theme switching and guide legibility on the tablet panel, saved-theme round trips.
- Floating-dock dragging, rotation placement, and dock-section toggles.
- Image drag/resize/rotate/crop/aspect/layer feel, especially at 600% zoom.
- Calculator and assistant keyboard/IME behaviour, and real assistant endpoint calls.

Do not treat the APK build as proof that the UI works. Use
[`docs/device-testing.md`](docs/device-testing.md) for the acceptance checklist.

## Licence

GPL-3.0-or-later. See `LICENSE`.
