# 0005 — Reproducible Docker build, no host Android tooling

- Status: accepted
- Date: 2026-12-08

## Context

The host has Docker but no JDK, Gradle, Android SDK, or `adb`. Installing those with
`sudo` would mutate the machine and be hard to reproduce. The project also needs to stay
buildable without Android Studio.

## Decision

A single image, `tilenote-android:36`, based on `ubuntu:24.04`, containing:

- OpenJDK 21 (headless),
- Android command-line tools, platform 36, build-tools 36.0.0,
- Gradle 8.14.8.

The `cli/tilenote` Python script builds the image, runs Gradle as the host UID/GID, and
mounts a named volume for the Gradle cache. It never calls `sudo` and never installs host
packages. Device commands use host `adb` when present, otherwise the image's `adb` with
USB passthrough.

The image includes `tilenote-gradle`, a small wrapper that serialises Gradle runs on the
shared cache with `flock` and removes lock files left by a killed container.

## Consequences

Builds are reproducible and the host stays clean. The first setup downloads roughly
2 GB. Gradle output files are owned by the host user because the container runs with the
host UID/GID. Docker group membership is effectively root-equivalent; only this pinned
Dockerfile is built.
