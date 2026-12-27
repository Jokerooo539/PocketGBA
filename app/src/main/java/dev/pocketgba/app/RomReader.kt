package dev.pocketgba.app

import android.content.Context
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val MAX_ROM_BYTES = 32 * 1024 * 1024

private data class SavedStateSlot(val id: Int, val title: String, val file: File)

private fun loadSavedStateSlots(context: Context, game: RomEntry): List<SavedStateSlot> =
    (0..3).map { id ->
        SavedStateSlot(id, if (id == 0) "Quick save" else "Slot $id", GameFileStore.saveSlotFile(context, game, id))
    }

@Composable
private fun SaveManagerDialog(
    slots: List<SavedStateSlot>,
    onDismiss: () -> Unit,
    onSave: (SavedStateSlot) -> Unit,
    onLoad: (SavedStateSlot) -> Unit,
    onDelete: (SavedStateSlot) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save management") },
        text = {
            Column {
                slots.forEach { slot ->
                    val exists = slot.file.isFile
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(slot.title, color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (exists) java.text.SimpleDateFormat("MMM d, h:mm a", java.util.Locale.getDefault())
                                    .format(java.util.Date(slot.file.lastModified())) else "Empty",
                                color = Soft,
                                fontSize = 10.sp
                            )
                        }
                        Button(onClick = { onSave(slot) }, modifier = Modifier.width(64.dp).height(40.dp)) {
                            Text("Save", fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = { onLoad(slot) },
                            enabled = exists,
                            modifier = Modifier.width(64.dp).height(40.dp)
                        ) { Text("Load", fontSize = 11.sp) }
                        if (exists) {
                            TextButton(onClick = { onDelete(slot) }, modifier = Modifier.width(42.dp)) { Text("×") }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        containerColor = Panel,
        titleContentColor = Color.White,
        textContentColor = Soft
    )
}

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

