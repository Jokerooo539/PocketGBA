# BerryBoy Pro

An independent Android GBA emulator project, started from a clean codebase. It uses an original name and interface and does not modify or copy Donut Boy Pro.

## Current milestone

- Import files through Android's document picker and keep their names and access URIs in a local library.
- Save global preferences and per-game overrides separately.
- Provide original settings screens for playback speed, display shape, pixel smoothing, auto-save preference, and preferred skin.
- Run GBA ROMs with the mGBA core, show video, provide touch controls, and stream stereo audio through Android AudioTrack.
- Support common Bluetooth/USB gamepad buttons, D-pad, analog sticks, and shoulder triggers with a default GBA mapping.
- Provide larger touch controls, a compact 3:2 game display, fast-forward, rewind, and per-game quick save/load states.
- Load `.gba` files and `.zip` archives containing a `.gba` file; keep battery save data when a game is closed.
- Manage a quick save and three per-game manual state slots, and customize touch button size, transparency, and handed layout.
- Apply per-game display shape and pixel-smoothing preferences, and use the selected fast-forward multiplier.

## Current state

BerryBoy Pro is an independent app and does not modify or copy Donut Boy Pro. The mGBA 0.10.5 core is fetched at a pinned upstream commit during the Android build; its MPL-2.0 notice is included at `app/src/main/cpp/THIRD_PARTY_NOTICES.md`. Games need to be files the user is allowed to use. No ROMs or BIOS files are included. Touch gameplay, stereo audio output, common external-controller input, battery saves, rewind, quick saves, three manual save-state slots, per-game touch layout controls, pixel smoothing, display shape, and configurable fast-forward are connected. Controller remapping, shaders, and real-device compatibility testing remain future work. Test the build on an Android device before treating it as a release.

Build with Android Studio after installing an Android SDK and Gradle. No ROMs, BIOS files, game assets, or Pizza Boy code are included.

## Build a debug APK with GitHub Actions

The `Build BerryBoy Pro APK` workflow runs for pushes and pull requests targeting `main`, or when started manually from the repository's **Actions** tab. After a successful run, download the `BerryBoy-Pro-debug-apk` artifact from that workflow run. It is a debug build for testing, not a Play Store release.

