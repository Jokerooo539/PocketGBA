package dev.pocketgba.app

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

internal class EmulatorAudioPlayer(sampleRate: Int) : AutoCloseable {
    private val track: AudioTrack
    @Volatile private var running = true
    private val worker: Thread

    init {
        require(sampleRate in 8000..96000) { "Unsupported emulator audio sample rate." }
        val minimumBuffer = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        require(minimumBuffer > 0) { "Android does not support the emulator audio format." }

        track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(maxOf(minimumBuffer * 2, 8192))
            .build()

        check(track.state == AudioTrack.STATE_INITIALIZED) {
            "Android could not initialize game audio."
        }
        track.play()

        worker = Thread({
            val samples = ShortArray(2048)
            while (running) {
                val count = NativeGba.readAudio(samples)
                if (count > 0) {
                    var offset = 0
                    while (offset < count && running) {
                        val written = track.write(samples, offset, count - offset, AudioTrack.WRITE_BLOCKING)
                        if (written <= 0) {
                            running = false
                            break
                        }
                        offset += written
                    }
                } else {
                    try {
                        Thread.sleep(2)
                    } catch (_: InterruptedException) {
                        if (!running) break
                    }
                }
            }
        }, "PocketGBA-Audio").apply {
            isDaemon = true
            start()
        }
    }

    override fun close() {
        running = false
        worker.interrupt()
        runCatching { worker.join(500) }
        runCatching { track.pause() }
        runCatching { track.flush() }
        track.release()
    }
}
