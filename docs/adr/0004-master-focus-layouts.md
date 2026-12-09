# 0004 — Two layouts: Master and Focus

- Status: superseded by ADR 0006 (the shell keeps a Focus mode)
- Date: 2026-12-08

## Context

TileNote's original idea was a tiled workspace. On Android, the window manager already
tiles applications, and implementing inner tiling inside one app would add complexity
before the writing experience is proven. The reference prototype explored three variants:
a rail-and-spread layout, a command strip, and a spatial desk.

## Decision

Ship two layouts:

- **Master** — rail (76 dp) + library (344 dp) + paper. The working layout on an
  11-inch tablet.
- **Focus** — paper plus a slim header and the tool dock. The writing layout.

Below 900 dp the shell becomes one pane at a time: library, page, or settings. Navigation
is a single `UiState` with no Navigation Compose dependency, so back handling is explicit:
settings → library, focus → master, page → library.

Only the vertical rail is fixed; the library width is a token, not a user-resizable split.

## Consequences

The app does what a tablet notes app needs without recreating a desktop tiling manager.
The state-driven shell is easy to test and reason about. Arbitrary tiles, draggable
splits, and multiple pages side by side are deferred.

## Superseded

M1 now ships an internal Auto-Tile workspace with up to four page panels and draggable
splits; see ADR 0006. Focus remains as a chrome-hiding mode rather than a separate layout.
