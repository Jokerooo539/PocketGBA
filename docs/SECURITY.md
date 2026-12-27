# Security and data integrity

## Input boundaries

Treat every content URI, ROM, ZIP archive, persisted preference, battery save, and save state as untrusted. Validate before use and reject invalid data without partially changing the active game session.

## ROM import

- Use Android's Storage Access Framework and retain only the URI permission granted by the user.
- Bound decompressed ROM reads. The current application limit is 32 MiB.
- Do not extract ZIP entries to filesystem paths.
- Reject empty archives and archives without a GBA entry.
- Consider archive entry count, decompression ratio, and duplicate GBA entries in future hardening work.

## Per-game identity

The previous implementation used Kotlin/JVM `String.hashCode()` in preference and file paths. That value is only 32 bits and can collide. Per-game storage now uses SHA-256 over the exact persisted URI string. Existing preference keys and save files are migrated lazily when accessed.

A collision in an old hash-based key may already have caused two games to share data. Migration cannot reconstruct data overwritten before this change.

## Save integrity

- Keep saves and save states in app-private storage.
- Treat malformed or truncated save-state files as load failures.
- Prefer atomic replacement for writes so interruption does not destroy the previous valid save.
- Do not log ROM or save contents.

## JNI

JNI entry points must validate null references, array lengths, native state, and allocation results. Acquired JNI array elements and native allocations must be released on every path. Core access must be serialized across start, draw, input, save, load, and stop.

## Remaining audit work

This change is not a complete native security audit. The JNI implementation still needs dedicated review and tests for lifecycle synchronization, malformed state handling, integer bounds, and allocation-failure cleanup. Device testing is required after native changes.
