#include <jni.h>
#include <android/bitmap.h>
#include <android/log.h>
#include <mgba/core/core.h>
#include <mgba/core/config.h>
#include <mgba/core/interface.h>
#include <mgba-util/vfs.h>

#include <stdint.h>
#include <stdlib.h>

static struct mCore* s_core;
static color_t* s_frame;
static uint8_t* s_rom_data;
static size_t s_width;
static size_t s_height;
static const char* s_last_error = "No launch attempt has been made.";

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
	s_core->runFrame(s_core);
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
}

