# Pocket GBA

An independent Android GBA emulator project, started from a clean codebase. It uses an original name and interface and does not modify or copy Donut Boy Pro.

## First milestone

- Import files through Android's document picker and keep their names and access URIs in a local library.
- Save global preferences and per-game overrides separately.
- Provide original settings screens for playback speed, display shape, pixel smoothing, auto-save preference, and preferred skin.

## Current state

This is the independent app foundation. ROM browsing and preference storage are implemented. It does not run games yet; the GBA emulation core, save-state engine, controller input/remapping, shaders, active display settings, and skin renderer still need implementation and device testing. Until those pieces are connected, settings are saved preferences and do not change game playback.

Build with Android Studio after installing an Android SDK and Gradle. No ROMs, BIOS files, game assets, or Pizza Boy code are included.

