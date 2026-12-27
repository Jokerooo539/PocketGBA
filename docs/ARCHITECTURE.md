# Architecture

## Current application shape

PocketGBA currently uses one Android application module, Jetpack Compose, and a native mGBA core.

- `app/src/main/java/dev/pocketgba/app/MainActivity.kt` contains the activity, Compose screens, input controls, ROM import/read helpers, persistence, and JNI declarations.
- `app/src/main/cpp/emulator_jni.c` owns the mGBA core lifecycle, frame buffer, input state, battery-save transfer, rewind ring buffer, and save-state operations.
- `app/src/main/cpp/CMakeLists.txt` fetches mGBA at a pinned upstream commit and builds the JNI shared library.
- `app/src/main/AndroidManifest.xml` defines the launcher activity and application configuration.

## Target direction

Refactor incrementally rather than replacing the working emulator in one change.

1. `ui/`: Compose screens and reusable components.
2. `library/`: ROM library state and import orchestration.
3. `storage/`: URI persistence, stable game identity, battery saves, and save-state files.
4. `settings/`: global and per-game settings.
5. `emulator/`: Kotlin-facing emulator session interface and lifecycle.
6. `cpp/`: JNI bridge and native mGBA ownership.

The Kotlin emulator boundary should own start, input, frame, save, rewind, and stop operations. UI code should not manipulate native resources directly.

## Native lifecycle

The native core is process-global. All operations must remain serialized. Rendering, input, quick save/load, battery-save extraction, and teardown must not race. Moving emulation to a dedicated thread requires a command queue or equivalent synchronization and a defined shutdown barrier.

## Data ownership

- ROM bytes are read from a user-selected content URI and passed to native code.
- Native code owns its copied ROM buffer until the core stops.
- Battery-save bytes are copied between Kotlin app-private files and the native core.
- Save-state bytes are copied through JNI and stored in app-private files.
- Persisted game entries retain the user-selected URI and display name.

Never add ROMs, BIOS files, game screenshots, or save files to the repository.
