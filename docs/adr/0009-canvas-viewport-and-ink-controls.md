# 0009 — Per-panel canvas viewport and continuous ink controls

- Status: accepted
- Date: 2026-12-08

## Context

The first M1 pass scaled the page by resizing a Compose box. That kept strokes in page
coordinates but offered no panning and made zoom feel like a layout change rather than a
camera move. The tool dock also offered only three fixed widths and preset colours.

Writing on a 11" tablet needs a stable canvas: the page should move and scale under the
finger while one-finger input still draws, and the tool controls should feel continuous
without adding a graphics or colour-picker dependency.

## Decision

- **The custom `InkCanvasView` owns the viewport transform.** `PageRenderer` keeps drawing
  in fixed page units (1240 × 1754); the view applies a base fit scale, a 0.6–3.0 zoom
  factor, and a pixel pan offset. Strokes therefore need no coordinate migration.
- **One finger draws/erases; two fingers pan and pinch.** A second pointer cancels any
  in-progress stroke, then the centroid drag pans and the span ratio zooms around the
  focal point. Pan is clamped, leaving at least 120 dp of paper visible.
- **The viewport lives on `PagePanelState`**, not on the whole workspace. Pinch affects
  the tile under the fingers; the top-bar slider, ±10% buttons, and reset act on the
  focused tile. Viewport state stays session-only.
- **Compose overlays follow the view.** Media chips sit in a box sized and offset from the
  same panel zoom/pan. The custom view reports settled viewport values after a gesture or
  external zoom so the overlay cannot drift; during a pinch the chips lag until release.
- **Continuous thickness.** A per-tool slider writes an optional `strokeWidthOverride`
  (pen/pencil 2–16, highlighter 8–36 page units). The three preset dots remain as quick
  targets and clear the override.
- **Custom colours stay local.** An in-app HSV picker (Compose sliders, no new dependency)
  sets the ink colour. Chosen colours can be kept in `AppSettings.savedColors` (up to 8),
  which is an additive, defaulted field in schema v1 and is written through the existing
  atomic store. The dock shows saved swatches alongside the presets.

## Consequences

- Drawing latency is unchanged: pinch/pan paint in the retained View; no Compose gesture
  layer sits between the finger and the ink path.
- Split layouts behave independently; the focused tile's zoom is what the top bar shows.
- The overlay lag during a pinch is a known, bounded visual artifact; verifying it on the
  Redmi Pad SE remains a device check.
- No new runtime dependency, no schema bump, and the export path still shares
  `PageRenderer`; exported files never include the on-screen viewport.
