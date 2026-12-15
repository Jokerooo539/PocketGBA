# Pocket GBA

An independent Android GBA emulator project, started from a clean codebase. It uses an original name and interface and does not modify or copy Donut Boy Pro.

## Current milestone

- Import files through Android's document picker and keep their names and access URIs in a local library.
- Save global preferences and per-game overrides separately.
- Provide original settings screens for playback speed, display shape, pixel smoothing, auto-save preference, and preferred skin.
- Run GBA ROMs with the mGBA core, show video, and provide touch controls.
- Provide resizable touch controls, a compact 3:2 game display, selectable playback speeds, configurable 5–30 second rewind, and per-game quick save/load states.
- Load `.gba` files and `.zip` archives containing a `.gba` file; keep battery save data when a game is closed.

## Current state

PocketGBA is an independent app and does not modify or copy Donut Boy Pro. The mGBA 0.10.5 core is fetched at a pinned upstream commit during the Android build; its MPL-2.0 notice is included at `app/src/main/cpp/THIRD_PARTY_NOTICES.md`. Games need to be files the user is allowed to use. No ROMs or BIOS files are included. Touch gameplay, battery saves, selectable rewind history, adjustable playback speed, and quick save/load states are connected; audio, external-controller remapping, shaders, and applying saved video preferences during play are later milestones. Test the build on an Android device before treating it as a release.

Build with Android Studio after installing an Android SDK and Gradle. No ROMs, BIOS files, game assets, or Pizza Boy code are included.

## Build a debug APK with GitHub Actions

The `Build PocketGBA APK` workflow runs for pushes and pull requests targeting `main`, or when started manually from the repository's **Actions** tab. After a successful run, download the `PocketGBA-debug-apk` artifact from that workflow run. It is a debug build for testing, not a Play Store release.

