# Security and data integrity

## Input boundaries

Treat every content URI, ROM, ZIP archive, persisted preference, battery save, and save state as untrusted. Validate before use and reject invalid data without partially changing the active game session.

## ROM import

- Use Android's Storage Access Framework and retain only the URI permission granted by the user.
- Bound raw and decompressed ROM reads to 32 MiB.
- ZIP scans are limited to 128 entries and 64 MiB of decompressed non-ROM entries before a GBA file is found.
- Do not extract ZIP entries to filesystem paths.
- Reject empty archives and archives without a GBA entry.
- ZIP entry names are inspected only; they are never used as output paths.

## Per-game identity

Per-game storage uses SHA-256 over the exact persisted URI string. Existing preference keys and save paths based on Kotlin/JVM `String.hashCode()` are migrated lazily. The legacy value is copied to an atomic new file before the old file is removed.

A collision in an old hash-based key may already have caused two games to share data. Migration cannot reconstruct data overwritten before this change.

## Save integrity

- Keep saves and save states in app-private storage.
- Use Android `AtomicFile` for replacement so an interrupted write can recover the previous valid file.
- Bound battery saves to 1 MiB and save states to 2 MiB on both Kotlin and JNI boundaries.
- Reject empty, oversized, and truncated saved files before loading.
- Do not log ROM or save contents.

## JNI and lifecycle

- All native entry points are serialized by synchronized methods on the Kotlin JNI singleton.
- Validate null references, array lengths, native state, bitmap dimensions, bitmap stride, ROM/save size limits, and allocation results.
- Reject saved battery data if mGBA reports that it cannot restore the supplied data.
- Keep native allocations and JNI array access lifetimes explicit.
- Rewind history is only advanced when mGBA successfully saves a state; failed rewind loads clear the rewind history.
- Fast-forward is clamped to a bounded multiplier.
- Battery data is checkpointed on activity stop and player disposal.

## Remaining audit work

This hardening pass does not replace a full native security review. Device testing is still needed for app background/foreground transitions, low-memory conditions, save migration from real installations, and all supported CPU ABIs.
