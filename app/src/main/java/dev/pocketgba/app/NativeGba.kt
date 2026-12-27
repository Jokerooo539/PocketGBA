package dev.pocketgba.app

import android.graphics.Bitmap

internal object NativeGba {
    init { System.loadLibrary("pocketgba_jni") }

    @Synchronized external fun start(rom: ByteArray, save: ByteArray): Boolean
    @Synchronized external fun lastError(): String
    @Synchronized external fun drawFrame(bitmap: Bitmap)
    @Synchronized external fun setKeys(keys: Int)
    @Synchronized external fun saveData(): ByteArray?
    @Synchronized external fun audioSampleRate(): Int
    @Synchronized external fun readAudio(samples: ShortArray): Int
    @Synchronized external fun setFastForward(multiplier: Float)
    @Synchronized external fun setRewinding(enabled: Boolean)
    @Synchronized external fun quickSave(): ByteArray?
    @Synchronized external fun quickLoad(state: ByteArray): Boolean
    @Synchronized external fun stop()
}
