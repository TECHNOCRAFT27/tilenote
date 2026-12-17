# 0011 — On-page voice notes with MediaRecorder

- Status: accepted
- Date: 2026-12-09

## Context

Pages could already import an audio file through the Storage Access Framework, but the
app had no way to capture a thought while writing. A voice note also needs a lifecycle:
microphone permission, a visible duration, stop/save rather than losing a clip when a
dialog closes, and a deliberate delete because the audio is the only copy.

The target tablet exposes a microphone but no stylus pressure; recording must not add a
background service, cloud upload, or a media dependency.

## Decision

- **Record with the platform `MediaRecorder` into app-private storage.** A small
  `VoiceNoteRecorder` writes AAC in an MPEG-4 container to `files/media/voice-<uuid>.m4a`.
  It exposes `start`, `stop` (returns file + measured duration), and `cancel` (deletes the
  partial file). `MediaRecorder(Context)` is used on API 31+, with the deprecated
  no-argument constructor on API 26–30.
- **The dialog owns the recording session.** The mic button requests `RECORD_AUDIO` with
  the Activity Result API, then opens a three-state dialog: ready → recording (live
  duration) → review (play/pause preview, save, discard). Closing or backing out of the
  dialog deletes the unreviewed file, so an abandoned clip cannot leak into storage.
- **A voice note is an ordinary `AUDIO` element.** The element gains one additive field,
  `durationMs`, and the label stays "Voice note"; the chip renders the duration next to
  the label. Imported audio gets a duration from `MediaMetadataRetriever` too. Playback
  remains the existing `MediaPlayer` chip, so exports and page geometry are unchanged.
- **Deleting a recording asks first.** The remove badge on an audio element opens a
  confirmation dialog and deletes the local file only after the user confirms. Other
  element kinds keep the existing single-tap remove.

## Consequences

- Voice notes survive a process kill because the file is local and the element is part of
  the versioned JSON; the schema stays at v1 thanks to the defaulted field.
- No new runtime dependency and no upload. The manifest declares `RECORD_AUDIO`; the
  separate `INTERNET` permission was added later for the opt-in assistant (ADR 0012).
- A recording that is stopped too quickly can fail inside `MediaRecorder.stop()`; the
  dialog catches that, deletes the unusable file, and asks for a longer take instead of
  crashing.
- The microphone is used only while the dialog is in its recording state. A future
  background-recording feature would need a foreground service with its own notification,
  which is deliberately out of scope.
- Device testing is still required for HyperOS permission prompts, actual capture level,
  and playback through the tablet speaker.
