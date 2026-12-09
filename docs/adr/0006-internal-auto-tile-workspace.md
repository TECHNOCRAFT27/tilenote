# 0006 — Internal Auto-Tile workspace

- Status: accepted
- Date: 2026-12-08

## Context

M1 needs to show several pages at once while writing: a source page beside a summary, or
three or four references around a new page. The earlier Master/Focus layout exposed one
page and deferred tiling. A true Android window manager would be the wrong layer: TileNote
only needs to place its own page panels inside its own rectangle, on one device, without
free-form windows or floating chrome.

The tile maths must be testable without Android, and the UI must not accumulate a window
manager's edge cases (overlaps, z-order, floating panels, persistent geometry).

## Decision

Add a small internal tiling model in `core/document/layout/TileLayout.kt`:

- `TileRect` uses normalised 0..1 coordinates, so one solver plan works at any size.
- `TileMode` is `AUTO`, `MAIN`, or `GRID`. `AUTO` resolves to `MAIN` for two or three
  panels and `GRID` for four. Users can override the mode.
- `MAIN` is one large panel on the left with the rest stacked on the right. `GRID` places
  panels in a 2×2-style arrangement.
- Splits are clamped (`A`, vertical: 0.32–0.76; `B`, horizontal: 0.28–0.72).
- `MAX_PANELS = 4`; a fifth panel is refused with a message.

The Compose layer (`WorkspaceGrid`) converts rectangles to pixels, measures fixed panel
sizes, and adds 14 dp drag handles. The state model keeps panels, focus, mode, ratios,
maximised panel, and per-panel undo history in memory. Panel layout is not persisted.

## Consequences

- Multi-page writing works with one solver that has unit tests for 1, 2, 3, and 4 panels.
- No free-form windows, no z-order, no saved desktop layout to migrate.
- Panels are session state; a fresh launch reopens the last page in one panel.
- Zoom and pan are per panel and session-only; see ADR 0009 for the viewport decision.
- The UI needs a strip of header per panel (title, split, maximise, close), which costs
  vertical space in four-up layouts.
