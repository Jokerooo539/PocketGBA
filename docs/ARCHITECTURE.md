# Architecture

## Current application structure

PocketGBA is a single Android application module using Jetpack Compose and a native mGBA core. The runtime is split by responsibility into focused Kotlin files:

- `MainActivity.kt`: activity, navigation, and game session orchestration.
- `LibrarySettingsScreens.kt`: game library and settings screens.
- `PlayerControls.kt` and `SaveManagerDialog.kt`: touch controls and save-slot UI.
- `PlayerModels.kt`, `AppColors.kt`, and `PocketStore.kt`: app models, palette, and preferences.
- `RomReader.kt`: bounded ROM and ZIP input handling.
- `NativeGba.kt`: synchronized JNI boundary for all process-global native core calls.
- `GameCanvasView.kt`: Android view that renders the current GBA frame, applies display settings, and maps external controllers.
- `EmulatorAudioPlayer.kt`: Android AudioTrack playback worker.
- `GameFileStore.kt`: app-private save paths, legacy path migration, bounded reads, and atomic writes.
- `GameStorageKey.kt`: SHA-256 identity derived from the persisted content URI.
- `app/src/main/cpp/emulator_jni.c`: native mGBA lifecycle, video frame, input, battery save, rewind, and state operations.
- `app/src/main/cpp/CMakeLists.txt`: fetches mGBA at a pinned upstream commit and builds the JNI library.

## Native lifecycle and threading

The native core is process-global. Every JNI method is declared synchronized on the Kotlin singleton, so frame rendering, input, save/load, startup, and teardown share one monitor. This prevents concurrent entry into mGBA from the render and UI/background threads. Do not bypass `NativeGba` or call JNI through another bridge.

The core is started on an I/O dispatcher. Frame drawing remains driven by the Android view. Battery data is checkpointed when the activity enters the stopped state and when the player composable is disposed. The core is stopped when the player screen is disposed.

## Rendering

The canvas keeps the GBA frame at its 240x160 native dimensions, preserves the original aspect ratio by default, and applies the selected smoothing and aspect settings when drawing. The stretch option intentionally fills the available view bounds. Hardware controllers can use digital buttons, D-pad keys, analog sticks, and triggers. mGBA audio samples are placed in a bounded native stereo ring buffer and drained by an Android AudioTrack worker.

## Storage and ownership

- ROM bytes are read from a user-selected content URI and passed to native code.
- Native code owns its copied ROM buffer until the core stops.
- Battery saves and save states are app-private files written through Android `AtomicFile`.
- Save and state reads are bounded before data is passed to JNI.
- Existing hash-based save paths and preference keys are migrated lazily to SHA-256 identifiers.

Never add ROMs, BIOS files, screenshots, or game save files to the repository.
