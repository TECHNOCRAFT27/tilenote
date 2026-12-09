# 0003 — Atomic JSON files instead of Room or DataStore

- Status: accepted
- Date: 2026-12-08

## Context

M1 needs durable notebooks on a single device, with no schema churn yet. Room brings a
compiler, migrations, and SQL; DataStore is good for small preferences but awkward for a
document that is edited as a whole and needs a backup.

## Decision

One versioned JSON file per library, written with `kotlinx.serialization`:

1. encode the whole library,
2. write to a temp file in the same directory and `fsync` it,
3. copy the previous file to `library.json.bak`,
4. atomically rename the temp file over `library.json` (falling back to a normal move
   when the filesystem cannot do an atomic rename).

A single writer thread serialises saves, so a slow write cannot reorder before an older
one. Reads fall back to the backup if the primary file is corrupt. A library from a newer
schema is refused.

## Consequences

Pros: inspectable file, trivial backup, no database dependency, easy tests.

Cons: the entire library is rewritten after each change. That is acceptable at 145 pages
and a few thousand stroke points, but it is the first thing to change when strokes grow.
The store is not designed for concurrent processes.
