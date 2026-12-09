cmake_minimum_required(VERSION 3.22.1)
project(pocketgba LANGUAGES C CXX)

include(FetchContent)
set(LIBMGBA_ONLY ON CACHE BOOL "Build only the mGBA core" FORCE)
set(M_CORE_GBA ON CACHE BOOL "Build the Game Boy Advance core" FORCE)
set(M_CORE_GB OFF CACHE BOOL "Skip the Game Boy core" FORCE)
set(DISABLE_DEPS ON CACHE BOOL "Avoid optional host dependencies" FORCE)
set(ENABLE_SCRIPTING OFF CACHE BOOL "Disable scripting in PocketGBA" FORCE)
set(USE_GDB_STUB OFF CACHE BOOL "Disable debugger stub" FORCE)
set(BUILD_TEST OFF CACHE BOOL "Disable upstream test targets" FORCE)
set(BUILD_LTO OFF CACHE BOOL "Keep Android builds compatible" FORCE)
set(BINARY_NAME mgba CACHE INTERNAL "mGBA library target")

FetchContent_Declare(
    mgba
    URL https://github.com/mgba-emu/mgba/archive/26b7884bc25a5933960f3cdcd98bac1ae14d42e2.tar.gz
    DOWNLOAD_EXTRACT_TIMESTAMP TRUE
)
FetchContent_MakeAvailable(mgba)

add_library(pocketgba_jni SHARED emulator_jni.c)
target_link_libraries(pocketgba_jni PRIVATE mgba android log jnigraphics)

