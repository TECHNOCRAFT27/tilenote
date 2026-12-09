# 0002 — Split the document model from the Android app

- Status: accepted
- Date: 2026-12-08

## Context

The persistence, undo, and hit-testing rules are the parts most worth testing. Putting
them inside the Android module makes them slow to test and easy to entangle with Compose
and `Context`.

## Decision

Two Gradle modules:

- `:core:document` — pure Kotlin/JVM. No Android imports. Holds models, JSON codec,
  atomic store, undo stack, eraser geometry, and sample data.
- `:app` — Compose shell, custom View, ViewModel, theme, resources.

The app depends on core; core depends on nothing Android.

## Consequences

Core tests run as plain JVM tests (`:core:document:test`) without an emulator. The
boundary forces UI state to be expressed as data (`UiState`) rather than hidden inside
Compose. More modules than an M1 demo strictly needs, but the split pays for itself the
first time storage is changed.
