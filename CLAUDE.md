# PocketGBA development guide

This guide adapts the intent of the original collab-mcp instructions to this Android/Kotlin and native C project. Do not apply Bun, TypeScript, MCP, or server-specific rules here.

## Project boundaries
- PocketGBA is an independent Android Game Boy Advance emulator.
- Preserve application ID `dev.pocketgba.app`, the BerryBoy Pro identity, mGBA integration, and existing user save data unless explicitly approved.
- Keep mGBA pinned to an immutable upstream commit.
- Do not include ROMs, BIOS files, copyrighted game assets, proprietary emulator code, or user game data.
- Keep third-party notices and license texts accurate.
- Never add business, pricing, strategy, or customer material to this public repository.

## Architecture
- Separate UI, emulator lifecycle, storage, library, settings, and native integration incrementally.
- Compose UI must not own native memory or bypass the emulator lifecycle boundary.
- Keep JNI declarations and native signatures synchronized.
- Serialize access to the process-global native core. Start, draw, input, save, load, and stop must not race.
- Keep persistence path construction in storage helpers.
- Prefer small, testable Kotlin classes and pure functions over large composables or global mutable state.

## Kotlin and Android
- Use Kotlin and Gradle. Do not introduce Bun or Node tooling into runtime code.
- Keep Android Gradle Plugin and Kotlin versions pinned unless an upgrade is tested.
- Keep Java and Kotlin targets aligned with Java 17.
- Follow Kotlin official formatting and `.editorconfig`.
- Handle nullable Android APIs safely.
- Use Android's Storage Access Framework for user-selected files. Do not request broad storage permissions for ordinary ROM imports.
- Preserve persistable URI grants.
- Do not block the main thread with ROM reads, decompression, disk I/O, or expensive native initialization.
- Do not silently swallow failures in security-sensitive or data-integrity paths.

## Native C and JNI
- Validate JNI references, lengths, sizes, and native state before use.
- Check allocation results and JNI exceptions; release acquired JNI resources on every path.
- Keep native ownership and teardown rules explicit.
- Bound allocations and guard integer conversions.
- Do not expose raw native pointers to Kotlin.
- Keep CMake and native dependencies pinned and reproducible.
- Run native checks and device tests after native changes. Never claim they passed unless executed.

## Storage and security
- Treat ROMs, ZIP archives, save files, save states, URIs, and preferences as untrusted input.
- Enforce decompressed ROM size limits and never extract untrusted ZIP paths.
- Use collision-resistant per-game identifiers and preserve user data during migration.
- Prefer atomic writes for important save data.
- Validate save-state size and compatibility before native loading.
- Keep application data app-private unless the user explicitly exports it.
- Never log ROM contents, save contents, credentials, or private user data.
- Fail closed when validation or native initialization fails.

## Dependencies and licensing
- Keep dependencies minimal and direct versions exact.
- Review transitive dependencies and license impact before adding libraries.
- Preserve mGBA MPL-2.0 attribution and license files.
- Do not claim the whole repository has a license unless a root license file exists and is verified.

## Tests and quality gates
- Put JVM unit tests under `app/src/test` and Android instrumentation tests under `app/src/androidTest`.
- Name Kotlin test files `*Test.kt`.
- Test storage identity, migration, malformed input, ZIP limits, and save-state validation.
- Run from the repository root when the Android SDK and toolchain are installed:

```sh
gradle --no-daemon :app:lintDebug
gradle --no-daemon :app:testDebugUnitTest
gradle --no-daemon :app:assembleDebug
```

- Run all three before declaring a change complete.
- If Gradle, Android SDK, NDK, CMake, or network access is unavailable, report the exact limitation.
- Never report a test, build, lint, or device check as passed unless it ran and succeeded.

## GitHub Actions
- Grant workflows only the permissions they need.
- Pin third-party actions to full commit SHAs and retain short version comments.
- Use concurrency cancellation for redundant builds.
- Do not expose secrets in logs.
- Build and test pull requests before merging.
- Keep generated APKs as workflow artifacts; do not commit build outputs.

## Documentation and commits
- Keep documentation factual and update it when behavior changes.
- Use plain ASCII in code, comments, and docs where practical.
- Use imperative, one-line commit messages, such as `add stable game storage keys`.
- Do not add attribution trailers or generated co-author lines.
