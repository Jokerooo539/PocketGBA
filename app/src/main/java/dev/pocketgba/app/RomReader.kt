package dev.pocketgba.app

import android.content.Context
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val MAX_ROM_BYTES = 32 * 1024 * 1024

internal suspend fun readRom(context: Context, game: RomEntry): ByteArray = withContext(Dispatchers.IO) {
    val uri = Uri.parse(game.uri)
    val source = context.contentResolver.openInputStream(uri)
        ?: throw IOException("Android could not open this file.")
    source.use { input ->
        if (game.title.endsWith(".zip", ignoreCase = true)) {
            ZipInputStream(input).use { zip ->
                var entry = zip.nextEntry
                var entryCount = 0
                var skippedBytes = 0L
                val discard = ByteArray(16 * 1024)
                while (entry != null) {
                    entryCount++
                    if (entryCount > 128) throw IOException("This ZIP contains too many entries.")
                    if (!entry.isDirectory && entry.name.endsWith(".gba", ignoreCase = true)) {
                        return@withContext readLimited(zip)
                    }
                    while (true) {
                        val count = zip.read(discard)
                        if (count < 0) break
                        skippedBytes += count
                        if (skippedBytes > 64L * 1024 * 1024) {
                            throw IOException("This ZIP expands beyond the supported scan limit.")
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
                throw IOException("This ZIP file does not contain a .gba game file.")
            }
        } else {
            readLimited(input)
        }
    }
}

private fun readLimited(input: java.io.InputStream): ByteArray {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    var total = 0
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        total += count
        if (total > MAX_ROM_BYTES) throw IOException("This ROM is larger than the supported 32 MB limit.")
        output.write(buffer, 0, count)
    }
    if (total == 0) throw IOException("This file is empty.")
    return output.toByteArray()
}

