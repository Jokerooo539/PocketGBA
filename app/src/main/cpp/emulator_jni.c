#include <jni.h>
#include <android/bitmap.h>
#include <android/log.h>
#include <mgba/core/core.h>
#include <mgba/core/config.h>
#include <mgba/core/interface.h>
#include <mgba-util/vfs.h>

#include <stdint.h>
#include <math.h>
#include <stdlib.h>
#include <string.h>

#define AUDIO_RING_FRAMES 16384
#define AUDIO_READ_MAX_SAMPLES 4096

static struct mCore* s_core;
static color_t* s_frame;
static uint8_t* s_rom_data;
static size_t s_width;
static size_t s_height;
static const char* s_last_error = "No launch attempt has been made.";
static unsigned s_fast_forward_frames = 1;
static bool s_rewinding;
static uint8_t* s_rewind_states;
static color_t* s_rewind_frames;
static size_t s_state_size;
static unsigned s_rewind_count;
static unsigned s_rewind_head;
static unsigned s_frame_ticks;
static int16_t s_audio_ring[AUDIO_RING_FRAMES * 2];
static unsigned s_audio_read;
static unsigned s_audio_write;
static unsigned s_audio_sample_rate = 32768;

#define REWIND_SLOTS 30
#define REWIND_INTERVAL 3
#define REWIND_SLOTS 30
#define REWIND_INTERVAL 3

static void clear_rewind(void) {
	free(s_rewind_states); s_rewind_states = NULL;
	free(s_rewind_frames); s_rewind_frames = NULL;
	s_rewind_count = s_rewind_head = s_frame_ticks = 0;
}

static void audio_rate_changed(struct mAVStream* stream, unsigned rate) {
	(void) stream;
	if (rate >= 8000 && rate <= 96000) s_audio_sample_rate = rate;
}

static void audio_post_frame(struct mAVStream* stream, int16_t left, int16_t right) {
	(void) stream;
	if (s_fast_forward_frames > 1) return;
	unsigned next = (s_audio_write + 1) % AUDIO_RING_FRAMES;
	if (next == s_audio_read) s_audio_read = (s_audio_read + 1) % AUDIO_RING_FRAMES;
	s_audio_ring[s_audio_write * 2] = left;
	s_audio_ring[s_audio_write * 2 + 1] = right;
	s_audio_write = next;
}

static struct mAVStream s_audio_stream = {
	.audioRateChanged = audio_rate_changed,
	.postAudioFrame = audio_post_frame
};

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
	clear_rewind();
	s_state_size = 0;
	s_width = s_height = 0;
	s_audio_read = s_audio_write = 0;
	s_audio_sample_rate = 32768;
	clear_rewind();
	s_state_size = 0;
	s_width = s_height = 0;
	if (!rom) return fail(env, "No ROM data was provided.");
	jsize rom_size = (*env)->GetArrayLength(env, rom);
	if ((*env)->ExceptionCheck(env)) return fail(env, "Android could not inspect the ROM data.");
	if (rom_size <= 0) return fail(env, "The selected ROM is empty.");
	if ((size_t) rom_size > 32u * 1024u * 1024u) return fail(env, "The selected ROM exceeds the 32 MiB limit.");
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
	s_core->setAVStream(s_core, &s_audio_stream);
	s_core->setAudioBufferSize(s_core, 4096);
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

	if (save) {
		jsize save_size = (*env)->GetArrayLength(env, save);
		if ((*env)->ExceptionCheck(env)) {
			mCoreConfigDeinit(&s_core->config);
			s_core->deinit(s_core);
			s_core = NULL;
			free(s_rom_data); s_rom_data = NULL;
			return fail(env, "Android could not inspect the saved battery data.");
		}
		if (save_size < 0 || (size_t) save_size > 1024u * 1024u) {
			mCoreConfigDeinit(&s_core->config);
			s_core->deinit(s_core);
			s_core = NULL;
			free(s_rom_data); s_rom_data = NULL;
			return fail(env, "The saved battery data exceeds the 1 MiB limit.");
		}
		if (save_size > 0) {
			jbyte* save_data = (*env)->GetByteArrayElements(env, save, NULL);
			if (!save_data) {
				mCoreConfigDeinit(&s_core->config);
				s_core->deinit(s_core);
				s_core = NULL;
				free(s_rom_data); s_rom_data = NULL;
				return fail(env, "Android could not access the saved battery data.");
			}
			bool restored = s_core->savedataRestore(s_core, save_data, (size_t) save_size, true);
			(*env)->ReleaseByteArrayElements(env, save, save_data, JNI_ABORT);
			if (!restored) {
				mCoreConfigDeinit(&s_core->config);
				s_core->deinit(s_core);
				s_core = NULL;
				free(s_rom_data); s_rom_data = NULL;
				return fail(env, "The saved battery data is not valid for this game.");
			}
		}
	}

	unsigned width = 0, height = 0;
	s_core->desiredVideoDimensions(s_core, &width, &height);
	if (width != 240 || height != 160) {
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
	if (s_state_size > 0 && s_state_size <= 2 * 1024 * 1024) {
		s_rewind_states = calloc(REWIND_SLOTS, s_state_size);
		s_rewind_frames = calloc(REWIND_SLOTS * s_width * s_height, sizeof(color_t));
		if (!s_rewind_states || !s_rewind_frames) clear_rewind();
	}
	s_fast_forward_frames = 1;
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
	    info.format != ANDROID_BITMAP_FORMAT_RGBA_8888 || info.width != s_width || info.height != s_height ||
	    info.stride < info.width * 4u) return;
	void* pixels = NULL;
	if (AndroidBitmap_lockPixels(env, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS || !pixels) return;
	if (s_rewinding && s_rewind_count > 0 && s_rewind_states && s_rewind_frames) {
		if (++s_frame_ticks >= REWIND_INTERVAL) {
			s_frame_ticks = 0;
			s_rewind_head = (s_rewind_head + REWIND_SLOTS - 1) % REWIND_SLOTS;
			--s_rewind_count;
			if (s_core->loadState(s_core, s_rewind_states + s_rewind_head * s_state_size)) {
				memcpy(s_frame, s_rewind_frames + s_rewind_head * s_width * s_height, s_width * s_height * sizeof(color_t));
			} else {
				s_rewind_count = 0;
			}
		}
	} else {
		unsigned frames = s_fast_forward_frames;
		for (unsigned i = 0; i < frames; ++i) {
			s_core->runFrame(s_core);
			if (s_rewind_states && s_rewind_frames && ++s_frame_ticks >= REWIND_INTERVAL) {
				s_frame_ticks = 0;
				if (s_core->saveState(s_core, s_rewind_states + s_rewind_head * s_state_size)) {
					memcpy(s_rewind_frames + s_rewind_head * s_width * s_height, s_frame, s_width * s_height * sizeof(color_t));
					s_rewind_head = (s_rewind_head + 1) % REWIND_SLOTS;
					if (s_rewind_count < REWIND_SLOTS) ++s_rewind_count;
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
Java_dev_pocketgba_app_NativeGba_setFastForward(JNIEnv* env, jobject self, jfloat multiplier) {
	(void) env; (void) self;
	if (!isfinite(multiplier)) multiplier = 1.0f;
	if (multiplier < 1.0f) multiplier = 1.0f;
	if (multiplier > 8.0f) multiplier = 8.0f;
	s_fast_forward_frames = (unsigned) (multiplier + 0.5f);
	if (s_fast_forward_frames < 1) s_fast_forward_frames = 1;
	if (s_fast_forward_frames > 8) s_fast_forward_frames = 8;
	if (s_fast_forward_frames > 1) s_audio_read = s_audio_write;
}

JNIEXPORT void JNICALL
Java_dev_pocketgba_app_NativeGba_setRewinding(JNIEnv* env, jobject self, jboolean enabled) {
	(void) env; (void) self;
	s_rewinding = enabled == JNI_TRUE;
	s_frame_ticks = 0;
}

JNIEXPORT jint JNICALL
Java_dev_pocketgba_app_NativeGba_audioSampleRate(JNIEnv* env, jobject self) {
	(void) env; (void) self;
	return (jint) s_audio_sample_rate;
}

JNIEXPORT jint JNICALL
Java_dev_pocketgba_app_NativeGba_readAudio(JNIEnv* env, jobject self, jshortArray output) {
	(void) self;
	if (!output) return 0;
	jsize length = (*env)->GetArrayLength(env, output);
	if ((*env)->ExceptionCheck(env) || length < 2) return 0;
	jsize count = length;
	if (count > AUDIO_READ_MAX_SAMPLES) count = AUDIO_READ_MAX_SAMPLES;
	count &= ~1;
	int16_t samples[AUDIO_READ_MAX_SAMPLES];
	jsize copied = 0;
	while (copied < count && s_audio_read != s_audio_write) {
		samples[copied++] = s_audio_ring[s_audio_read * 2];
		samples[copied++] = s_audio_ring[s_audio_read * 2 + 1];
		s_audio_read = (s_audio_read + 1) % AUDIO_RING_FRAMES;
	}
	if (copied > 0) {
		(*env)->SetShortArrayRegion(env, output, 0, copied, (const jshort*) samples);
		if ((*env)->ExceptionCheck(env)) return 0;
	}
	return copied;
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
	if (!s_core || !state || !s_state_size || s_state_size > 2u * 1024u * 1024u) return JNI_FALSE;
	jsize state_size = (*env)->GetArrayLength(env, state);
	if ((*env)->ExceptionCheck(env) || state_size < 0 || (size_t) state_size != s_state_size) return JNI_FALSE;
	jbyte* bytes = (*env)->GetByteArrayElements(env, state, NULL);
	if (!bytes) return JNI_FALSE;
	bool loaded = s_core->loadState(s_core, bytes);
	(*env)->ReleaseByteArrayElements(env, state, bytes, JNI_ABORT);
	if (loaded) { s_rewind_count = s_rewind_head = s_frame_ticks = 0; }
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
	if (!s_core) {
		free(s_frame); s_frame = NULL;
		free(s_rom_data); s_rom_data = NULL;
		clear_rewind();
		s_width = s_height = s_state_size = 0;
		s_fast_forward_frames = 1;
		s_rewinding = false;
		s_audio_read = s_audio_write = 0;
		return;
	}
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
	s_fast_forward_frames = 1;
	s_rewinding = false;
	s_state_size = 0;
	s_audio_read = s_audio_write = 0;
}

