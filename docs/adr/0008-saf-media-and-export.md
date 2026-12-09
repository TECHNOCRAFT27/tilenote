# 0008 — Media and export through SAF and app-private copies

- Status: accepted
- Date: 2026-12-08

## Context

M1 needs to place images, links, and audio on a page, and to export a page as PDF or PNG.
Reading arbitrary files or writing to shared storage would need broad storage permissions,
which are hostile on a modern Android tablet and unnecessary for a notes app. Picker grants
are also temporary, and a page must keep rendering an image after the app restarts.

## Decision

- Insert media with `ActivityResultContracts.OpenDocument` (`image/*`, `audio/*`). Copy the
  chosen file into app-private `files/media/` with a generated name, then store the
  absolute path on the `Element`. The copy is capped at 40 MB.
- Open links with `Intent.ACTION_VIEW`; if no app handles the URL, show a short message.
- Play audio with `MediaPlayer`, released when the element leaves composition.
- Export with `ActivityResultContracts.CreateDocument` (`application/pdf`,
  `image/png`). Write through `ContentResolver.openOutputStream`; no storage permission.
- Render screen, PNG, and PDF from the same `PageRenderer`, so what is exported matches
  what was drawn.
- Keep links and audio as labelled chips on the page; images render as clipped bitmaps.

## Consequences

- No manifest storage permissions and no MediaStore queries.
- Imported files survive restarts because TileNote owns its copy; clearing the library
  deletes `files/media/` as well.
- Media is duplicated: the original stays with the user and the app-private copy is used
  for rendering. A 40 MB cap bounds the cost.
- Export writes one page at a time, not a whole notebook.
- The schema stores only element geometry, kind, label, and target; an older build that
  does not understand a future kind can ignore it without losing ink or other elements.
