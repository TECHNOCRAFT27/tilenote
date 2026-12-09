# TileNote

An offline-first handwritten notebook for Android tablets. M1 is a working prototype:
a Jetpack Compose shell around a custom Android `View` that draws ink with `Canvas`.

<p align="center"><em>Graphite chrome · violet accent · warm paper · no cloud</em></p>

## What M1 is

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
- **Paper styles**: dots, ruled, or blank, applied to every page from Settings.
- **Media on the page**: insert an image, a link, or an audio clip, or record a voice
  note with the microphone. Images, audio, and recordings are copied into app-private
  storage so they keep working after the picker grant expires. Recordings show their
  duration, play/pause from the page, and ask before deletion.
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

M1 is deliberately small. There is no account, sync, telemetry, cloud, stylus pressure,
tilt, hover, palm rejection, text layer, page reordering, or partial-pixel erasing.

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

Detailed tablet steps and the M1 acceptance checklist are in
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
  ui/canvas/InkCanvasView    custom View: MotionEvent + Canvas
  ui/WorkspaceViewModel.kt   panels, tool state, per-panel undo, media, export
  render/PageRenderer.kt     shared page drawing for the canvas and exports
  export/PageExporter.kt     PNG/PDF output through SAF
core/document/               pure Kotlin/JVM, no Android imports
  model/                     Library, Notebook, Page, Stroke, Element, tool sizes
  layout/                    normalised Auto-Tile solver (1–4 panels)
  codec/                     versioned kotlinx.serialization envelope
  store/                     atomic file store with backup
  edit/                      undo stack, eraser hit-testing
cli/tilenote                 Python 3 standard library CLI
docker/Dockerfile.android    JDK 21 + Android SDK 36 + Gradle 8.14.8
docs/adr/                    architecture decisions
docs/device-testing.md       tablet setup and M1 acceptance checklist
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
  choices are session state. The library, paper style, sidebar visibility, saved custom
  colours, and the last-open notebook/page id are persisted.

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
| APK size | 12,157,881 bytes (≈ 11.6 MiB) |
| `aapt2 dump badging` | package `dev.tilenote.app`, minSdk 26, target/compile 36, launchable `dev.tilenote.app.MainActivity` |
| Native ABIs | `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64` (arm64 covers the Redmi Pad SE) |
| `:core:document:test` | **18 / 18 pass** — codec with elements and voice-note duration, newer-schema refusal, legacy defaults, saved custom colours, UI preferences, zoom/log-slider mapping, paper styles, atomic store + backup recovery, empty library, undo/redo, eraser geometry, Auto-Tile solver (1–4 panels, main/grid, clamping) |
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

Do not treat the APK build as proof that the UI works. Use
[`docs/device-testing.md`](docs/device-testing.md) for the acceptance checklist.

## Licence

GPL-3.0-or-later. See `LICENSE`.
