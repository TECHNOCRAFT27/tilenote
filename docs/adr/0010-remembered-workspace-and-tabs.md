# 0010 — Remembered workspace, tabs, and a wider zoom range

- Status: accepted
- Date: 2026-12-09

## Context

The shell could already open up to four page panels side by side, but three things made
daily use awkward:

- Sidebar visibility was session-only, so every launch restored both columns (and Focus
  mode could not be reached without hiding them first).
- The zoom clamp was 60–300%, which is too narrow for a dense page and too wide a jump
  for close handwriting. The top-bar slider was also linear, pushing 100% into the
  left-hand edge of the track.
- Multiple open pages were only visible as tiles. With an Auto/Main/Grid arrangement,
  switching back to a specific page meant finding its tile; there was no compact list of
  what is open.

Focus mode hid the side columns but still showed every tile, so it was not a true
full-screen writing view.

## Decision

- **Persist only the small UI preferences that matter between launches.** `AppSettings`
  gains an additive, defaulted `ui: UiPrefs` with `foldersVisible` and `pagesVisible`.
  Toggles write through the existing atomic store. Panel layout, split ratios, per-panel
  viewport, tool choice, open tabs, and full-screen state stay session state — restoring
  stale splits or a maximised panel would surprise more than help.
- **Zoom is 10–600% and the slider is logarithmic.** `CanvasZoom` in the core model owns
  the bounds and the slider mapping, so the view, ViewModel, tests, and UI share one
  source of truth. A log scale keeps 100% near the middle of the track.
- **A tab strip lists open panels.** It appears when more than one page is open, shows
  each page title, switches focus on tap, closes a panel with its own control, and can
  start another panel. It is a view of `panels`, not a second navigation model: the
  existing per-panel undo, viewport, and autosave behaviour is unchanged.
- **Focus becomes full screen.** Entering focus maximises the focused panel and hides the
  rail and side columns; leaving clears the maximise. The top-bar control, rail control,
  and Android back all use the same action.

## Consequences

- Sidebar state survives a process kill; libraries written by older builds decode with
  both sidebars visible because the new fields are defaulted.
- No schema bump, no new dependency. The tab strip is ordinary Compose over the panel
  list, so it cannot desynchronise from the tiles.
- 10% makes the paper small enough that strokes are hard to hit; this is an overview
  zoom, not an editing zoom. The reset control is unchanged at 100%.
- The tab strip costs 38 dp of vertical workspace whenever two or more pages are open.
  That is deliberate: with several tiles, the title bar alone does not say which pages
  are open.
- Device verification is still required for tab hit targets, pinch behaviour at 600%,
  and the log slider's feel on the Redmi Pad SE.
