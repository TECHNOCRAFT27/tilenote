# 0012 — Themes, a floating dock, editable images, and optional local-first tools

- Status: accepted
- Date: 2026-12-09

## Context

M2 adds the features that make the notebook feel personal and finishes the media story:
appearance presets, a dock that can get out of the way, real image manipulation, and two
optional writing helpers. Each could have grown its own storage format, its own network
stack, or an expensive dependency. The target tablet remains a Redmi Pad SE with no stylus
pressure and limited headroom, and the product promise is still offline-first.

Two constraints shaped the work:

- The library schema is v1 and must stay readable by older builds. Anything new has to be
  additive with defaults (the same reason `durationMs` was safe in ADR 0011).
- No new runtime dependency without approval. That rules out a colour-scheme library, an
  expression library, and an HTTP client.

## Decision

- **Appearance is data, not a build variant.** `ThemeSettings` stores `mode`, `accentArgb`,
  `toolbarArgb`, `pageArgb`, and up to 12 named `SavedTheme` copies in `AppSettings`. The
  existing static `Ink` object becomes a palette-backed façade, so every call site keeps
  compiling; `TileNoteTheme(theme)` resolves the palette and keys its content by the theme
  values, forcing the tree to re-read them. Paper and guide colours flow through
  `PageRenderer`, the canvas, and the exporter from the same value.
- **The dock is one composable with two positions.** `UiPrefs` stores `toolbarFloating`,
  its position as a fraction of the workspace, and the visible `DockGroups`. The floating
  form is the same `ToolDock` inside a draggable wrapper, so toggling position cannot
  invent a second set of controls. Fractions survive rotation and window-size changes.
- **Image edits are non-destructive fields on `Element`.** `rotation`, four crop fractions,
  and `layer` are applied at draw time by `PageRenderer.drawImage`. The source file is
  never rewritten, so crop/rotate are reversible and export matches the screen. An
  `UNDER_INK` layer is drawn by the custom canvas before strokes, which makes
  draw-over-photo possible. Unselected under-ink photos deliberately do not intercept
  touches; a small badge selects them for editing.
- **The calculator is a small recursive-descent parser in `core`.** `SmartCalc` supports
  precedence, brackets, powers, percent, unary minus, constants, and a short function list
  (`sqrt`, `abs`, `ln`, `log`, `sin`, `cos`, `tan`, `round`, …). It returns a typed result
  instead of throwing, and the UI inserts an ordinary `TEXT` element.
- **The assistant is local-first and opt-in.** `LocalAssistant` answers only what it can
  derive from the open document (counts, outline, date, sums). Free-form answers require
  a user-entered HTTPS, OpenAI-compatible endpoint and key. The endpoint, model, and key
  live in app-private `SharedPreferences`, never in the library JSON. The manifest declares
  `INTERNET` only for this feature and sets `usesCleartextTraffic="false"`; the client
  refuses non-HTTPS endpoints and speaks plain `HttpURLConnection` + `org.json`.
- **Assistant/calculator output is a text card.** Both reuse `ElementKind.TEXT` and the
  existing element geometry and undo path rather than adding a new document concept.

## Consequences

- Old libraries decode unchanged: every new field and list has a default, and the schema
  stays at v1. A saved theme is just four values plus a name, so it cannot drift from the
  live appearance model.
- The palette façade mutates `Ink.palette` during composition. This is deliberately paired
  with `key(theme.key)`; any future code that reads `Ink` outside that keyed subtree would
  see a stale palette. The alternative (passing colours through every call site) would
  have touched the whole UI for no behavioural gain.
- Crop and rotation are display transforms. Repeated crops do not degrade the source, but
  an export writes only the cropped result; the original remains the app-private file.
- The under-ink badge is a compromise: the photo cannot swallow the stylus, but selecting
  it takes one deliberate tap on a 22 dp badge. Drawing over a selected photo is blocked
  until the check badge deselects it.
- `INTERNET` is visible in the manifest even for users who never configure the assistant.
  The app still performs no request unless the user asks a question; there is no telemetry,
  sync, or background traffic. A future build that drops the assistant can drop the
  permission.
- The assistant sends the typed question plus a short page summary (title, counts, element
  labels/targets, never ink pixels) to the configured endpoint. This is disclosed in the
  dialog and in Settings before configuration. The key is also excluded from Android cloud
  backup and device transfer (`backup_rules.xml`, `data_extraction_rules.xml`), so restoring
  a tablet does not silently move it.
- Device verification is still required for dock dragging/rotation, colour legibility on
  the tablet panel, image gesture feel at 600% zoom, and keyboard/IME behaviour in the
  calculator and assistant dialogs.
