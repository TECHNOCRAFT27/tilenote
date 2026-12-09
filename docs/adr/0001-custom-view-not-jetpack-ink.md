# 0001 — A custom Android View for ink, not Jetpack Ink

- Status: accepted
- Date: 2026-12-08

## Context

The drawing layer must handle touch input and paint strokes. Jetpack Ink is the modern
Android library for stylus input, but it depends on native code (C++/JNI). This project
has a standing constraint against Rust/C++/JNI/NDK, and the target tablet has no
pressure-sensitive stylus assumptions.

## Decision

Implement `InkCanvasView` as a plain `View`:

- `MotionEvent` for input (`ACTION_DOWN/MOVE/UP/CANCEL`, historical points,
  `requestUnbufferedDispatch`).
- `Canvas`/`Paint`/`Path` for output.
- Stroke points stored in a fixed 1240 × 1754 page space and transformed into the view,
  so documents do not depend on the screen they were written on.
- A separate Compose wrapper (`InkCanvas`) bridges immutable state into the retained View.

Input is single-pointer by design. A second finger cancels the gesture rather than
jumping the line toward it. Palm rejection is not claimed.

## Consequences

Pros: no native toolchain, small dependency surface, full control of eraser and undo,
easy to reason about on a Snapdragon 680.

Cons: no pressure, tilt, hover, prediction, or low-latency stylus pipeline. Zoom/pan and
smoothing beyond midpoint quadratic curves are future work. Text is not part of the
canvas.
