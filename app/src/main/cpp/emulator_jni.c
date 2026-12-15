#include <jni.h>
#include <android/bitmap.h>
#include <android/log.h>
#include <mgba/core/core.h>
#include <mgba/core/config.h>
#include <mgba/core/interface.h>
#include <mgba-util/vfs.h>

#include <stdint.h>
#include <stdlib.h>
#include <string.h>

static struct mCore* s_core;
static color_t* s_frame;
static uint8_t* s_rom_data;
static size_t s_width;
static size_t s_height;
static const char* s_last_error = "No launch attempt has been made.";
static float s_speed = 1.0f;
static float s_speed_accumulator;
static bool s_rewinding;
static uint8_t* s_rewind_states;
static color_t* s_rewind_frames;
static size_t s_state_size;
static unsigned s_rewind_count;
static unsigned s_rewind_head;
static unsigned s_rewind_slots;
static unsigned s_capture_ticks;
static unsigned s_rewind_ticks;
static unsigned s_capture_interval = 15;
static unsigned s_rewind_seconds = 5;

#define MAX_REWIND_MEMORY (64u * 1024u * 1024u)
#define MAX_REWIND_SLOTS 120
#define REWIND_HOLD_STEP_INTERVAL 3

static void clear_rewind(void) {
	free(s_rewind_states); s_rewind_states = NULL;
	free(s_rewind_frames); s_rewind_frames = NULL;
	s_rewind_count = s_rewind_head = s_rewind_slots = 0;
	s_capture_ticks = s_rewind_ticks = 0;
}

static void configure_rewind(unsigned seconds) {
	clear_rewind();
	if (!s_core || !s_state_size || s_state_size > 2 * 1024 * 1024) return;
	size_t frame_bytes = s_width * s_height * sizeof(color_t);
	if (frame_bytes > MAX_REWIND_MEMORY || s_state_size > MAX_REWIND_MEMORY - frame_bytes) return;
	size_t bytes_per_slot = s_state_size + frame_bytes;
	unsigned available = (unsigned) (MAX_REWIND_MEMORY / bytes_per_slot);
	unsigned wanted = seconds * 4;
	if (wanted > MAX_REWIND_SLOTS) wanted = MAX_REWIND_SLOTS;
	if (available < 2) return;
	s_rewind_slots = wanted < available ? wanted : available;
	s_rewind_states = calloc(s_rewind_slots, s_state_size);
	s_rewind_frames = calloc(s_rewind_slots, s_width * s_height * sizeof(color_t));
	if (!s_rewind_states || !s_rewind_frames) {
		clear_rewind();
		return;
	}
	s_capture_interval = (seconds * 60 + s_rewind_slots - 1) / s_rewind_slots;
	if (!s_capture_interval) s_capture_interval = 1;
}

static jboolean fail(JNIEnv* env, const char* message) {
	s_last_error = message;
	__android_log_print(ANDROID_LOG_ERROR, "PocketGBA", "%s", message);
	(void) env;
	return JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_dev_pocketgba_app_NativeGba_start(JNIEnv* env, jobject self, jbyteArray rom, jbyteArray save) {
	(void) self;
	if (s_core) return fail(env, "A game is already running.");
	if (!rom) return fail(env, "No ROM data was provided.");
	jsize rom_size = (*env)->GetArrayLength(env, rom);
	if (rom_size <= 0) return fail(env, "The selected ROM is empty.");
	s_rom_data = malloc((size_t) rom_size);
	if (!s_rom_data) return fail(env, "There is not enough memory to load this ROM.");
	(*env)->GetByteArrayRegion(env, rom, 0, rom_size, (jbyte*) s_rom_data);
	if ((*env)->ExceptionCheck(env)) { free(s_rom_data); s_rom_data = NULL; return fail(env, "Android could not read the ROM bytes."); }

	s_core = mCoreCreate(mPLATFORM_GBA);
	if (!s_core || !s_core->init(s_core)) {
		if (s_core) { s_core->deinit(s_core); s_core = NULL; }
		free(s_rom_data); s_rom_data = NULL;
		return fail(env, "The native mGBA core could not initialize.");
	}
	mCoreInitConfig(s_core, "pocketgba");
	mCoreLoadConfig(s_core);
	struct VFile* vf = VFileFromConstMemory(s_rom_data, (size_t) rom_size);
	if (!vf || !s_core->loadROM(s_core, vf)) {
		if (vf) vf->close(vf);
		mCoreConfigDeinit(&s_core->config);
		s_core->deinit(s_core);
		s_core = NULL;
		free(s_rom_data); s_rom_data = NULL;
		return fail(env, "mGBA rejected this ROM. Use a valid, unmodified .gba file.");
	}
	// The core keeps the VFile and its memory mapping for the life of the game.

	if (save && (*env)->GetArrayLength(env, save) > 0) {
		jsize save_size = (*env)->GetArrayLength(env, save);
		jbyte* save_data = (*env)->GetByteArrayElements(env, save, NULL);
		if (save_data) {
			s_core->savedataRestore(s_core, save_data, (size_t) save_size, true);
			(*env)->ReleaseByteArrayElements(env, save, save_data, JNI_ABORT);
		}
	}

	unsigned width = 0, height = 0;
	s_core->desiredVideoDimensions(s_core, &width, &height);
	if (!width || !height || width > 1024 || height > 1024) {
		mCoreConfigDeinit(&s_core->config);
		s_core->deinit(s_core);
		s_core = NULL;
		free(s_rom_data); s_rom_data = NULL;
		return fail(env, "mGBA returned an unsupported video size.");
	}
	s_width = width;
	s_height = height;
	s_frame = calloc(s_width * s_height, sizeof(color_t));
	if (!s_frame) {
		mCoreConfigDeinit(&s_core->config);
		s_core->deinit(s_core);
		s_core = NULL;
		free(s_rom_data); s_rom_data = NULL;
		return fail(env, "There is not enough memory to create the video frame.");
	}
	s_core->setVideoBuffer(s_core, s_frame, s_width);
	// mGBA cores must be reset after loading the ROM and configuring video before
	// the first frame is run; otherwise the CPU/board state is not initialized.
	s_core->reset(s_core);
	s_state_size = s_core->stateSize(s_core);
	configure_rewind(s_rewind_seconds);
	s_speed = 1.0f;
	s_speed_accumulator = 0.0f;
	s_rewinding = false;
	s_last_error = "mGBA core loaded successfully.";
	return JNI_TRUE;
}

JNIEXPORT jstring JNICALL
Java_dev_pocketgba_app_NativeGba_lastError(JNIEnv* env, jobject self) {
	(void) self;
	return (*env)->NewStringUTF(env, s_last_error);
}

JNIEXPORT void JNICALL
Java_dev_pocketgba_app_NativeGba_drawFrame(JNIEnv* env, jobject self, jobject bitmap) {
	(void) self;
	if (!s_core || !s_frame || !bitmap) return;
	AndroidBitmapInfo info;
	if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS ||
	    info.format != ANDROID_BITMAP_FORMAT_RGBA_8888 || info.width != s_width || info.height != s_height) return;
	void* pixels = NULL;
	if (AndroidBitmap_lockPixels(env, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS || !pixels) return;
	if (s_rewinding) {
		if (s_rewind_count > 0 && s_rewind_slots && s_rewind_states && s_rewind_frames &&
		    ++s_rewind_ticks >= REWIND_HOLD_STEP_INTERVAL) {
			s_rewind_ticks = 0;
			unsigned previous = (s_rewind_head + s_rewind_slots - 1) % s_rewind_slots;
			if (s_core->loadState(s_core, s_rewind_states + previous * s_state_size)) {
				memcpy(s_frame, s_rewind_frames + previous * s_width * s_height, s_width * s_height * sizeof(color_t));
				s_rewind_head = previous;
				--s_rewind_count;
			}
		}
	} else {
		s_speed_accumulator += s_speed;
		unsigned frames = (unsigned) s_speed_accumulator;
		s_speed_accumulator -= frames;
		for (unsigned i = 0; i < frames; ++i) {
			s_core->runFrame(s_core);
			if (s_rewind_slots && s_rewind_states && s_rewind_frames && ++s_capture_ticks >= s_capture_interval) {
				s_capture_ticks = 0;
				if (s_core->saveState(s_core, s_rewind_states + s_rewind_head * s_state_size)) {
					memcpy(s_rewind_frames + s_rewind_head * s_width * s_height, s_frame, s_width * s_height * sizeof(color_t));
					s_rewind_head = (s_rewind_head + 1) % s_rewind_slots;
					if (s_rewind_count < s_rewind_slots) ++s_rewind_count;
				}
			}
		}
	}
	for (size_t y = 0; y < s_height; ++y) {
		uint32_t* row = (uint32_t*)((uint8_t*) pixels + y * info.stride);
		for (size_t x = 0; x < s_width; ++x) {
			uint32_t c = (uint32_t) s_frame[y * s_width + x];
			uint32_t r = c & 0xFF;
			uint32_t g = (c >> 8) & 0xFF;
			uint32_t b = (c >> 16) & 0xFF;
			row[x] = 0xFF000000u | (b << 16) | (g << 8) | r;
		}
	}
	AndroidBitmap_unlockPixels(env, bitmap);
}

JNIEXPORT void JNICALL
Java_dev_pocketgba_app_NativeGba_setKeys(JNIEnv* env, jobject self, jint keys) {
	(void) env; (void) self;
	if (s_core) s_core->setKeys(s_core, (uint32_t) keys);
}

JNIEXPORT void JNICALL
Java_dev_pocketgba_app_NativeGba_setSpeed(JNIEnv* env, jobject self, jfloat multiplier) {
	(void) env; (void) self;
	if (multiplier < 1.0f) multiplier = 1.0f;
	if (multiplier > 4.0f) multiplier = 4.0f;
	s_speed = multiplier;
	s_speed_accumulator = 0.0f;
}

JNIEXPORT void JNICALL
Java_dev_pocketgba_app_NativeGba_setRewinding(JNIEnv* env, jobject self, jboolean enabled) {
	(void) env; (void) self;
	s_rewinding = enabled == JNI_TRUE;
	s_rewind_ticks = 0;
}

JNIEXPORT void JNICALL
Java_dev_pocketgba_app_NativeGba_setRewindSeconds(JNIEnv* env, jobject self, jint seconds) {
	(void) env; (void) self;
	if (seconds != 5 && seconds != 10 && seconds != 15 && seconds != 30) return;
	s_rewind_seconds = (unsigned) seconds;
	if (s_core) configure_rewind(s_rewind_seconds);
}

JNIEXPORT jboolean JNICALL
Java_dev_pocketgba_app_NativeGba_rewindAvailable(JNIEnv* env, jobject self) {
	(void) env; (void) self;
	return s_rewind_slots > 0 ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jbyteArray JNICALL
Java_dev_pocketgba_app_NativeGba_quickSave(JNIEnv* env, jobject self) {
	(void) self;
	if (!s_core || !s_state_size || s_state_size > 2 * 1024 * 1024) return NULL;
	void* state = malloc(s_state_size);
	if (!state || !s_core->saveState(s_core, state)) { free(state); return NULL; }
	jbyteArray result = (*env)->NewByteArray(env, (jsize) s_state_size);
	if (result) (*env)->SetByteArrayRegion(env, result, 0, (jsize) s_state_size, (const jbyte*) state);
	free(state);
	return result;
}

JNIEXPORT jboolean JNICALL
Java_dev_pocketgba_app_NativeGba_quickLoad(JNIEnv* env, jobject self, jbyteArray state) {
	(void) self;
	if (!s_core || !state || !s_state_size || (size_t) (*env)->GetArrayLength(env, state) != s_state_size) return JNI_FALSE;
	jbyte* bytes = (*env)->GetByteArrayElements(env, state, NULL);
	if (!bytes) return JNI_FALSE;
	bool loaded = s_core->loadState(s_core, bytes);
	(*env)->ReleaseByteArrayElements(env, state, bytes, JNI_ABORT);
	if (loaded) { s_rewind_count = s_rewind_head = s_capture_ticks = s_rewind_ticks = 0; }
	return loaded ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jbyteArray JNICALL
Java_dev_pocketgba_app_NativeGba_saveData(JNIEnv* env, jobject self) {
	(void) self;
	if (!s_core) return NULL;
	void* data = NULL;
	size_t size = s_core->savedataClone(s_core, &data);
	if (!data || !size || size > 1024 * 1024) { free(data); return NULL; }
	jbyteArray result = (*env)->NewByteArray(env, (jsize) size);
	if (result) (*env)->SetByteArrayRegion(env, result, 0, (jsize) size, (const jbyte*) data);
	free(data);
	return result;
}

JNIEXPORT void JNICALL
Java_dev_pocketgba_app_NativeGba_stop(JNIEnv* env, jobject self) {
	(void) env; (void) self;
	if (!s_core) return;
	s_core->setKeys(s_core, 0);
	mCoreConfigDeinit(&s_core->config);
	s_core->deinit(s_core);
	s_core = NULL;
	free(s_frame);
	s_frame = NULL;
	free(s_rom_data);
	s_rom_data = NULL;
	s_width = s_height = 0;
	clear_rewind();
	s_state_size = 0;
	s_speed = 1.0f;
	s_speed_accumulator = 0.0f;
	s_rewinding = false;
}

