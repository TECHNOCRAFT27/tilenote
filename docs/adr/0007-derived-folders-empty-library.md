# 0007 — Folders derived from notebook subject; no seeded library

- Status: accepted
- Date: 2026-12-08

## Context

The three-area reference layout shows folders, notebooks, and pages. M1 already stored a
free-text `subject` on each notebook and had no folder type. The earlier prototype also
seeded five sample notebooks (145 pages) on first launch so the canvas was not empty.

Seeding had two problems: it put content the user did not write into their library, and it
made the first real state feel like a demo rather than a tool. A schema v2 with a `Folder`
entity would require a migration and more UI for creating, renaming, and moving folders
before the writing experience is proven.

## Decision

- Derive the folder list by grouping notebooks on `subject.ifBlank { "Unfiled" }`. No
  schema change and no migration.
- Treat the folder column as a filter over the notebook list. Creating a notebook assigns
  the currently selected subject, or `Unfiled`.
- Start with an empty library. First launch shows an onboarding empty state with a
  **New notebook** action, not sample content.
- Remove the sample generator and its source set entirely.

## Consequences

- The shell gets its three areas without a schema migration.
- A notebook cannot exist in two folders, and folders cannot be renamed or deleted
  independently of their notebooks yet. That is an explicit v2 concern.
- Nothing appears in the user's notebook until they create it; the empty state must carry
  enough guidance to make the first action obvious.
- Tests assert that a fresh library is empty, and the Settings screen offers
  **Clear library** instead of **Reset to sample notes**.
