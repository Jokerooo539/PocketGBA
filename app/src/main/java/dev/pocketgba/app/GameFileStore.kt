package dev.pocketgba.app

import android.content.Context
import android.util.AtomicFile
import java.io.File
import java.io.IOException

internal object GameFileStore {
    const val MAX_SAVE_BYTES = 1024 * 1024
    const val MAX_STATE_BYTES = 2 * 1024 * 1024

    fun saveFile(context: Context, game: RomEntry): File =
        migratedFile(context, "saves", game, ".sav", MAX_SAVE_BYTES)

    fun quickStateFile(context: Context, game: RomEntry): File =
        migratedFile(context, "quickstates", game, ".state", MAX_STATE_BYTES)

    fun saveSlotFile(context: Context, game: RomEntry, slot: Int): File {
        require(slot in 0..3) { "Save slot must be between 0 and 3." }
        if (slot == 0) return quickStateFile(context, game)
        val stableId = GameStorageKey.fromUri(game.uri)
        val stableFile = File(context.filesDir, "save-states/$stableId/slot-$slot.state")
        val legacyId = Integer.toHexString(game.uri.hashCode())
        val legacyFile = File(context.filesDir, "save-states/$legacyId/slot-$slot.state")
        return migrateIfNeeded(stableFile, legacyFile, MAX_STATE_BYTES)
    }

    fun readBounded(file: File, maxBytes: Int): ByteArray {
        val length = file.length()
        if (!file.isFile || length !in 1..maxBytes.toLong()) {
            throw IOException("The saved file is missing, empty, or larger than the supported limit.")
        }
        return file.inputStream().use { input ->
            val bytes = input.readBytes()
            if (bytes.size.toLong() != length || bytes.size > maxBytes) {
                throw IOException("The saved file changed while it was being read.")
            }
            bytes
        }
    }

    fun writeAtomically(file: File, bytes: ByteArray) {
        require(bytes.isNotEmpty()) { "Cannot write an empty save file." }
        val maxBytes = if (file.extension.equals("sav", ignoreCase = true)) MAX_SAVE_BYTES else MAX_STATE_BYTES
        require(bytes.size <= maxBytes) { "Save data exceeds the supported size limit." }
        val parent = file.parentFile ?: throw IOException("Save path has no parent directory.")
        if (!parent.exists() && !parent.mkdirs()) throw IOException("Could not create the save directory.")
        val atomicFile = AtomicFile(file)
        val stream = atomicFile.startWrite()
        try {
            stream.write(bytes)
            atomicFile.finishWrite(stream)
        } catch (error: Exception) {
            runCatching { atomicFile.failWrite(stream) }
            throw error
        }
    }

    private fun migratedFile(
        context: Context,
        directory: String,
        game: RomEntry,
        suffix: String,
        maxBytes: Int
    ): File {
        val stableId = GameStorageKey.fromUri(game.uri)
        val stableFile = File(context.filesDir, "$directory/$stableId$suffix")
        val legacyId = Integer.toHexString(game.uri.hashCode())
        val legacyFile = File(context.filesDir, "$directory/$legacyId$suffix")
        return migrateIfNeeded(stableFile, legacyFile, maxBytes)
    }

    private fun migrateIfNeeded(stableFile: File, legacyFile: File, maxBytes: Int): File {
        if (!stableFile.exists() && legacyFile.isFile) {
            val migrated = runCatching {
                val bytes = readBounded(legacyFile, maxBytes)
                writeAtomically(stableFile, bytes)
                if (!legacyFile.delete()) throw IOException("Could not remove the migrated legacy save.")
            }.isSuccess
            if (!migrated) return legacyFile
        }
        return stableFile
    }
}

internal data class SavedStateSlot(val id: Int, val title: String, val file: File)

internal fun loadSavedStateSlots(context: Context, game: RomEntry): List<SavedStateSlot> =
    (0..3).map { id ->
        SavedStateSlot(id, if (id == 0) "Quick save" else "Slot $id", GameFileStore.saveSlotFile(context, game, id))
    }

