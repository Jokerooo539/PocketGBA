package dev.pocketgba.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val Ink = Color(0xFF10151D)
private val Panel = Color(0xFF1B2530)
private val Mint = Color(0xFF7BE0C1)
private val Soft = Color(0xFFACB9C7)

private object NativeGba {
    init { System.loadLibrary("pocketgba_jni") }
    external fun start(rom: ByteArray, save: ByteArray): Boolean
    external fun lastError(): String
    external fun drawFrame(bitmap: Bitmap)
    external fun setKeys(keys: Int)
    external fun saveData(): ByteArray?
    external fun setFastForward(enabled: Boolean)
    external fun setRewinding(enabled: Boolean)
    external fun quickSave(): ByteArray?
    external fun quickLoad(state: ByteArray): Boolean
    external fun stop()
}

private class GameCanvasView(context: Context) : View(context) {
    private val frame = Bitmap.createBitmap(240, 160, Bitmap.Config.ARGB_8888)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var active = true

    init { setBackgroundColor(android.graphics.Color.BLACK) }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!active) return
        NativeGba.drawFrame(frame)
        val scale = minOf(width / 240f, height / 160f)
        val drawWidth = 240f * scale
        val drawHeight = 160f * scale
        val target = RectF((width - drawWidth) / 2, (height - drawHeight) / 2, (width + drawWidth) / 2, (height + drawHeight) / 2)
        canvas.drawBitmap(frame, null, target, paint)
        postInvalidateOnAnimation()
    }

    override fun onDetachedFromWindow() {
        active = false
        super.onDetachedFromWindow()
    }
}

@Composable
private fun GamePlayerScreen(game: RomEntry, onExit: () -> Unit) {
    val heldKeys = remember { mutableStateOf(0) }
    var fastForward by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var showControlsSettings by remember { mutableStateOf(false) }
    var showSaveManager by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var settings by remember(game.uri) {
        mutableStateOf(PocketStore.loadOverride(context, game.uri, PocketStore.loadSettings(context)))
    }
    var saveSlots by remember(game.uri) { mutableStateOf(loadSavedStateSlots(context, game)) }
    val onKey: (Int, Boolean) -> Unit = { key, pressed ->
        val bit = 1 shl key
        heldKeys.value = if (pressed) heldKeys.value or bit else heldKeys.value and bit.inv()
        NativeGba.setKeys(heldKeys.value)
    }
    fun updateSettings(next: PlayerSettings) {
        settings = next
        PocketStore.saveOverride(context, game.uri, next)
    }
    fun saveSlot(slot: SavedStateSlot) {
        val state = runCatching { NativeGba.quickSave() }.getOrNull()
        if (state == null) {
            message = "Could not create save state"
        } else {
            runCatching {
                slot.file.parentFile?.mkdirs()
                slot.file.writeBytes(state)
            }.onSuccess {
                message = "${slot.title} saved"
                saveSlots = loadSavedStateSlots(context, game)
            }.onFailure {
                message = "Could not write the save file"
            }
        }
    }
    fun loadSlot(slot: SavedStateSlot) {
        val loaded = runCatching { slot.file.isFile && NativeGba.quickLoad(slot.file.readBytes()) }.getOrDefault(false)
        message = if (loaded) "${slot.title} loaded" else "Could not load that save state"
        if (loaded) NativeGba.setRewinding(false)
    }
    fun deleteSlot(slot: SavedStateSlot) {
        if (runCatching { !slot.file.exists() || slot.file.delete() }.getOrDefault(false)) {
            message = "${slot.title} deleted"
            saveSlots = loadSavedStateSlots(context, game)
        } else {
            message = "Could not delete that save state"
        }
    }

    Column(Modifier.fillMaxSize().background(Ink).statusBarsPadding().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(game.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            TextButton(onClick = { showControlsSettings = true }) { Text("Controls", fontWeight = FontWeight.Bold) }
            TextButton(onClick = onExit) { Text("✕ Close", fontWeight = FontWeight.Bold) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { fastForward = !fastForward; NativeGba.setFastForward(fastForward) }, modifier = Modifier.weight(1f)) {
                Text(if (fastForward) "Speed 2×" else "Speed 1×", maxLines = 1)
            }
            HoldAction("⏪ Rewind", { pressed -> NativeGba.setRewinding(pressed) }, Modifier.weight(1f).height(42.dp))
            OutlinedButton(onClick = { showSaveManager = true }, modifier = Modifier.weight(1f)) { Text("Saves", maxLines = 1) }
        }
        if (message.isNotBlank()) Text(message, color = Mint, fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp))
        AndroidView(
            factory = { GameCanvasView(it) },
            modifier = Modifier.fillMaxWidth().aspectRatio(1.5f).padding(vertical = 6.dp)
        )
        Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.SpaceEvenly) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                if (settings.touchLayout == "Flipped") {
                    ActionPad(onKey, settings.controlSize, settings.controlOpacity)
                    DPadControl(onKey, settings.controlSize, settings.controlOpacity)
                } else {
                    DPadControl(onKey, settings.controlSize, settings.controlOpacity)
                    ActionPad(onKey, settings.controlSize, settings.controlOpacity)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                HoldKey("SELECT", 2, onKey, Modifier.width((70 * settings.controlSize).dp).height((50 * settings.controlSize).dp), settings.controlOpacity)
                HoldKey("START", 3, onKey, Modifier.width((70 * settings.controlSize).dp).height((50 * settings.controlSize).dp), settings.controlOpacity)
                HoldKey("L", 9, onKey, Modifier.size(width = (52 * settings.controlSize).dp, height = (44 * settings.controlSize).dp), settings.controlOpacity)
                HoldKey("R", 8, onKey, Modifier.size(width = (52 * settings.controlSize).dp, height = (44 * settings.controlSize).dp), settings.controlOpacity)
            }
        }
    }

    if (showControlsSettings) {
        AlertDialog(
            onDismissRequest = { showControlsSettings = false },
            title = { Text("Touch controls") },
            text = {
                Column {
                    Text("Layout", color = Color.White)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 5.dp)) {
                        if (settings.touchLayout == "Standard") Button(onClick = {}) { Text("Standard") }
                        else OutlinedButton(onClick = { updateSettings(settings.copy(touchLayout = "Standard")) }) { Text("Standard") }
                        if (settings.touchLayout == "Flipped") Button(onClick = {}) { Text("Flipped") }
                        else OutlinedButton(onClick = { updateSettings(settings.copy(touchLayout = "Flipped")) }) { Text("Flipped") }
                    }
                    Text("Button size · ${(settings.controlSize * 100).toInt()}%", color = Color.White, modifier = Modifier.padding(top = 12.dp))
                    Slider(
                        value = settings.controlSize,
                        onValueChange = { updateSettings(settings.copy(controlSize = it)) },
                        valueRange = 0.8f..1.05f,
                        steps = 4
                    )
                    Text("Button transparency · ${(settings.controlOpacity * 100).toInt()}%", color = Color.White, modifier = Modifier.padding(top = 4.dp))
                    Slider(
                        value = settings.controlOpacity,
                        onValueChange = { updateSettings(settings.copy(controlOpacity = it)) },
                        valueRange = 0.35f..1f,
                        steps = 5
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showControlsSettings = false }) { Text("Done") } },
            containerColor = Panel,
            titleContentColor = Color.White,
            textContentColor = Soft
        )
    }
    if (showSaveManager) {
        SaveManagerDialog(
            slots = saveSlots,
            onDismiss = { showSaveManager = false },
            onSave = ::saveSlot,
            onLoad = ::loadSlot,
            onDelete = ::deleteSlot
        )
    }
}

@Composable
private fun DPadControl(onKey: (Int, Boolean) -> Unit, scale: Float, opacity: Float) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        HoldKey("↑", 6, onKey, Modifier.size((56 * scale).dp), opacity)
        Row {
            HoldKey("←", 5, onKey, Modifier.size((56 * scale).dp), opacity)
            HoldKey("↓", 7, onKey, Modifier.size((56 * scale).dp), opacity)
            HoldKey("→", 4, onKey, Modifier.size((56 * scale).dp), opacity)
        }
    }
}

@Composable
private fun ActionPad(onKey: (Int, Boolean) -> Unit, scale: Float, opacity: Float) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        HoldKey("B", 1, onKey, Modifier.size((66 * scale).dp), opacity)
        HoldKey("A", 0, onKey, Modifier.size((66 * scale).dp), opacity)
    }
}

@Composable
private fun HoldKey(label: String, key: Int, onKey: (Int, Boolean) -> Unit, modifier: Modifier = Modifier, opacity: Float = 1f) {
    Surface(
        modifier = modifier.padding(3.dp).pointerInput(key) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                onKey(key, true)
                try {
                    waitForUpOrCancellation()
                } finally {
                    onKey(key, false)
                }
            }
        },
        color = Color(0xFF26343D).copy(alpha = opacity),
        shape = RoundedCornerShape(18.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(label, color = Mint, fontSize = if (label.length > 1) 11.sp else 17.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun HoldAction(label: String, onPress: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.padding(3.dp).pointerInput(label) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                onPress(true)
                try { waitForUpOrCancellation() } finally { onPress(false) }
            }
        },
        color = Color(0xFF26343D),
        shape = RoundedCornerShape(18.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
            Text(label, color = Mint, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

private const val MAX_ROM_BYTES = 32 * 1024 * 1024

private fun migratedGameFile(context: Context, directory: String, game: RomEntry, suffix: String): File {
    val stableId = GameStorageKey.fromUri(game.uri)
    val stableFile = File(context.filesDir, "$directory/$stableId$suffix")
    val legacyId = Integer.toHexString(game.uri.hashCode())
    val legacyFile = File(context.filesDir, "$directory/$legacyId$suffix")
    if (!stableFile.exists() && legacyFile.isFile) {
        val migrated = runCatching {
            stableFile.parentFile?.mkdirs()
            legacyFile.copyTo(stableFile, overwrite = false)
            legacyFile.delete()
        }.isSuccess
        if (!migrated) return legacyFile
    }
    return stableFile
}

private fun saveFile(context: Context, game: RomEntry): File =
    migratedGameFile(context, "saves", game, ".sav")

private fun quickStateFile(context: Context, game: RomEntry): File =
    migratedGameFile(context, "quickstates", game, ".state")

private fun saveSlotFile(context: Context, game: RomEntry, slot: Int): File {
    if (slot == 0) return quickStateFile(context, game)
    val stableId = GameStorageKey.fromUri(game.uri)
    val stableFile = File(context.filesDir, "save-states/$stableId/slot-$slot.state")
    val legacyId = Integer.toHexString(game.uri.hashCode())
    val legacyFile = File(context.filesDir, "save-states/$legacyId/slot-$slot.state")
    if (!stableFile.exists() && legacyFile.isFile) {
        val migrated = runCatching {
            stableFile.parentFile?.mkdirs()
            legacyFile.copyTo(stableFile, overwrite = false)
            legacyFile.delete()
        }.isSuccess
        if (!migrated) return legacyFile
    }
    return stableFile
}

private data class SavedStateSlot(val id: Int, val title: String, val file: File)

private fun loadSavedStateSlots(context: Context, game: RomEntry): List<SavedStateSlot> =
    (0..3).map { id ->
        SavedStateSlot(id, if (id == 0) "Quick save" else "Slot $id", saveSlotFile(context, game, id))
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

private suspend fun readRom(context: Context, game: RomEntry): ByteArray = withContext(Dispatchers.IO) {
    val uri = Uri.parse(game.uri)
    val source = context.contentResolver.openInputStream(uri) ?: throw IOException("Android could not open this file.")
    source.use { input ->
        if (game.title.endsWith(".zip", ignoreCase = true)) {
            ZipInputStream(input).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && entry.name.endsWith(".gba", ignoreCase = true)) return@withContext readLimited(zip)
                    entry = zip.nextEntry
                }
                throw IOException("This ZIP file does not contain a .gba game file.")
            }
        } else readLimited(input)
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

data class RomEntry(val uri: String, val title: String)

data class PlayerSettings(
    val fastForward: Float = 2f,
    val aspectRatio: String = "Original",
    val smoothPixels: Boolean = false,
    val autoSave: Boolean = true,
    val skin: String = "Mint",
    val controlSize: Float = 1f,
    val controlOpacity: Float = 0.85f,
    val touchLayout: String = "Standard"
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(
                primary = Mint,
                background = Ink,
                surface = Panel,
                onBackground = Color.White,
                onSurface = Color.White
            )) {
                PocketGbaApp()
            }
        }
    }
}

@Composable
private fun PocketGbaApp() {
    val context = LocalContext.current
    val games = remember {
        mutableStateListOf<RomEntry>().apply { addAll(PocketStore.loadGames(context)) }
    }
    var global by remember { mutableStateOf(PocketStore.loadSettings(context)) }
    var selected by remember { mutableStateOf<RomEntry?>(null) }
    var page by remember { mutableStateOf("Library") }
    var queuedGame by remember { mutableStateOf<RomEntry?>(null) }
    var playing by remember { mutableStateOf<RomEntry?>(null) }
    var loadingGame by remember { mutableStateOf(false) }
    var playError by remember { mutableStateOf<String?>(null) }
    var override by remember(selected?.uri, global) {
        mutableStateOf(selected?.let { PocketStore.loadOverride(context, it.uri, global) } ?: global)
    }

    val romPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val entry = RomEntry(uri.toString(), PocketStore.displayName(context, uri))
            if (games.none { it.uri == entry.uri }) {
                games.add(entry)
                PocketStore.saveGames(context, games)
            }
        }
    }

    androidx.compose.runtime.LaunchedEffect(queuedGame) {
        val game = queuedGame ?: return@LaunchedEffect
        loadingGame = true
        playError = null
        try {
            val save = withContext(Dispatchers.IO) { saveFile(context, game).takeIf { it.isFile }?.readBytes() }
            val rom = withContext(Dispatchers.IO) { readRom(context, game) }
            val started = withContext(Dispatchers.IO) { NativeGba.start(rom, save ?: ByteArray(0)) }
            if (started) playing = game else playError = NativeGba.lastError()
        } catch (error: LinkageError) {
            playError = "The native mGBA library could not load. Install the latest BerryBoy Pro APK from the successful build."
        } catch (error: Exception) {
            playError = error.message ?: "Could not open this game file."
        } finally {
            loadingGame = false
            queuedGame = null
        }
    }

    Surface(Modifier.fillMaxSize(), color = Ink) {
        if (playing != null) {
            val game = playing!!
            fun exitGame() {
                runCatching { NativeGba.saveData()?.let { data -> saveFile(context, game).apply { parentFile?.mkdirs(); writeBytes(data) } } }
                NativeGba.stop()
                playing = null
            }
            BackHandler(onBack = ::exitGame)
            GamePlayerScreen(game, onExit = ::exitGame)
        } else {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("BERRYBOY PRO", color = Mint, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                        Text(if (page == "Library") "Your game shelf" else "Player settings", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                    }
                    Surface(color = Panel, shape = RoundedCornerShape(50)) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(color = Mint, shape = RoundedCornerShape(50), modifier = Modifier.size(7.dp)) {}
                            Spacer(Modifier.size(7.dp))
                            Text("mGBA CORE", color = Soft, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        }
                    }
                }

                when (page) {
                    "Library" -> LibraryPage(
                        modifier = Modifier.weight(1f),
                        games = games,
                        selected = selected,
                        onSelect = { game -> selected = game; override = PocketStore.loadOverride(context, game.uri, global) },
                        onImport = { romPicker.launch(arrayOf("application/octet-stream", "application/zip", "*/*")) },
                        onPlay = { selected?.let { queuedGame = it } },
                        onRemove = { game -> games.remove(game); PocketStore.saveGames(context, games); if (selected == game) selected = null },
                        override = override,
                        onOverrideChange = { next ->
                            override = next
                            selected?.let { PocketStore.saveOverride(context, it.uri, next) }
                        }
                    )
                    else -> SettingsPage(
                        modifier = Modifier.weight(1f),
                        settings = global,
                        onChange = { next -> global = next; PocketStore.saveSettings(context, next) }
                    )
                }

                NavigationBar(containerColor = Panel) {
                    listOf("Library", "Settings").forEach { item ->
                        NavigationBarItem(
                            selected = page == item,
                            onClick = { page = item },
                            icon = { Text(if (item == "Library") "▦" else "⚙", fontSize = 18.sp) },
                            label = { Text(item) }
                        )
                    }
                }
            }
        }
    }

    if (loadingGame) {
        AlertDialog(onDismissRequest = {}, title = { Text("Opening game") }, text = { Text("Loading the game engine and preparing the ROM…") }, confirmButton = {}, containerColor = Panel)
    }
    if (playError != null) {
        AlertDialog(
            onDismissRequest = { playError = null },
            title = { Text("Could not start game") },
            text = { Text(playError!!) },
            confirmButton = { TextButton(onClick = { playError = null }) { Text("OK") } },
            containerColor = Panel,
            titleContentColor = Color.White,
            textContentColor = Soft
        )
    }
}

@Composable
private fun LibraryPage(
    modifier: Modifier,
    games: List<RomEntry>,
    selected: RomEntry?,
    onSelect: (RomEntry) -> Unit,
    onImport: () -> Unit,
    onPlay: () -> Unit,
    onRemove: (RomEntry) -> Unit,
    override: PlayerSettings,
    onOverrideChange: (PlayerSettings) -> Unit
) {
    LazyColumn(modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
                Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(color = Color(0xFF263B40), shape = RoundedCornerShape(16.dp), modifier = Modifier.size(58.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("GBA", color = Mint, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                        }
                    }
                    Spacer(Modifier.size(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Your games, in one place", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Text("Import a .gba file or a ZIP with a .gba inside.", color = Soft, fontSize = 12.sp)
                    }
                }
                Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 16.dp)) {
                    Button(onClick = onImport, modifier = Modifier.fillMaxWidth()) { Text("Import a game") }
                }
            }
            Spacer(Modifier.height(18.dp))
            Text("LIBRARY  ·  ${games.size}", color = Mint, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
        }
        if (games.isEmpty()) {
            item {
                Text("Your library is empty. Import a game file to get started.", color = Soft, modifier = Modifier.padding(vertical = 18.dp))
            }
        }
        items(games, key = { it.uri }) { game ->
            Card(
                Modifier.fillMaxWidth().padding(vertical = 5.dp).clickable { onSelect(game) },
                colors = CardDefaults.cardColors(containerColor = if (selected == game) Color(0xFF263B40) else Panel),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(color = if (selected == game) Mint else Color(0xFF26343D), shape = RoundedCornerShape(12.dp), modifier = Modifier.size(46.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(game.title.firstOrNull()?.uppercase() ?: "G", color = if (selected == game) Ink else Mint, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.size(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(game.title, color = Color.White, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (selected == game) "SELECTED · GBA" else "Tap to select", color = if (selected == game) Mint else Soft, fontSize = 10.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.6.sp)
                    }
                    TextButton(onClick = { onRemove(game) }) { Text("Remove", color = Soft) }
                }
            }
        }
        if (selected != null) {
            item {
                Spacer(Modifier.height(12.dp))
                Text("GAME OPTIONS", color = Mint, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                Spacer(Modifier.height(4.dp))
                Text("Saved just for ${selected.title}.", color = Soft, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                SpeedSetting(override.fastForward, { onOverrideChange(override.copy(fastForward = it)) })
                ToggleSetting("Smooth pixels", "Use filtered scaling for this game", override.smoothPixels) {
                    onOverrideChange(override.copy(smoothPixels = it))
                }
                ToggleSetting("Auto-save", "Remember this game's resume preference", override.autoSave) {
                    onOverrideChange(override.copy(autoSave = it))
                }
                Button(onClick = onPlay, modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp)) { Text("Play game") }
            }
        }
        item { Spacer(Modifier.height(14.dp)) }
    }
}

@Composable
private fun SettingsPage(modifier: Modifier, settings: PlayerSettings, onChange: (PlayerSettings) -> Unit) {
    LazyColumn(modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
        item {
            Text("PLAYBACK", color = Mint, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            SpeedSetting(settings.fastForward) { onChange(settings.copy(fastForward = it)) }
            Text("Fast-forward limit · ${settings.fastForward.toInt()}×", color = Soft, fontSize = 12.sp)
            Spacer(Modifier.height(18.dp))
            Text("VIDEO", color = Mint, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            ChoiceSetting("Screen shape", settings.aspectRatio, listOf("Original", "4:3", "Stretch")) {
                onChange(settings.copy(aspectRatio = it))
            }
            ToggleSetting("Smooth pixels", "Apply filtered scaling to the game image", settings.smoothPixels) {
                onChange(settings.copy(smoothPixels = it))
            }
            Spacer(Modifier.height(12.dp))
            Text("SAVES & CONTROLS", color = Mint, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            ToggleSetting("Auto-save preference", "Remember the selected game between launches", settings.autoSave) {
                onChange(settings.copy(autoSave = it))
            }
            ChoiceSetting("Control skin", settings.skin, listOf("Mint", "Slate", "Classic")) {
                onChange(settings.copy(skin = it))
            }
            Spacer(Modifier.height(14.dp))
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text("Feature status", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(5.dp))
                    Text("ROM playback, touch controls, rewind, and quick save states are connected. External controllers, audio, shaders, and saved video options are future work.", color = Soft, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun SpeedSetting(value: Float, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text("Fast-forward limit · ${value.toInt()}×", color = Color.White)
        Slider(value = value, onValueChange = onChange, valueRange = 2f..8f, steps = 5)
    }
}

@Composable
private fun ToggleSetting(title: String, summary: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White)
            Text(summary, color = Soft, fontSize = 12.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ChoiceSetting(title: String, value: String, choices: List<String>, onChange: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
        Text(title, color = Color.White)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 5.dp)) {
            choices.forEach { choice ->
                if (choice == value) Button(onClick = { onChange(choice) }) { Text(choice) }
                else OutlinedButton(onClick = { onChange(choice) }) { Text(choice) }
            }
        }
    }
}

private object PocketStore {
    private const val PREFS = "pocket_gba"
    private const val GAMES = "games"
    private const val SETTINGS = "settings"

    fun loadGames(context: android.content.Context): List<RomEntry> = runCatching {
        val json = JSONArray(context.getSharedPreferences(PREFS, 0).getString(GAMES, "[]"))
        (0 until json.length()).mapNotNull { index ->
            json.optJSONObject(index)?.let { RomEntry(it.optString("uri"), it.optString("title")) }
        }.filter { it.uri.isNotBlank() }
    }.getOrDefault(emptyList())

    fun saveGames(context: android.content.Context, games: List<RomEntry>) {
        val json = JSONArray()
        games.forEach { game -> json.put(JSONObject().put("uri", game.uri).put("title", game.title)) }
        context.getSharedPreferences(PREFS, 0).edit().putString(GAMES, json.toString()).apply()
    }

    fun loadSettings(context: android.content.Context): PlayerSettings = readSettings(
        context.getSharedPreferences(PREFS, 0).getString(SETTINGS, null), PlayerSettings()
    )

    fun saveSettings(context: android.content.Context, settings: PlayerSettings) {
        context.getSharedPreferences(PREFS, 0).edit().putString(SETTINGS, settingsJson(settings).toString()).apply()
    }

    fun loadOverride(context: Context, uri: String, fallback: PlayerSettings): PlayerSettings {
        val preferences = context.getSharedPreferences(PREFS, 0)
        val stableKey = "game:${GameStorageKey.fromUri(uri)}"
        val stored = preferences.getString(stableKey, null)
        if (stored != null) return readSettings(stored, fallback)

        // Migrate the previous hashCode-based key without discarding user settings.
        val legacyKey = "game:${uri.hashCode()}"
        val legacy = preferences.getString(legacyKey, null) ?: return fallback
        preferences.edit().putString(stableKey, legacy).apply()
        return readSettings(legacy, fallback)
    }

    fun saveOverride(context: Context, uri: String, settings: PlayerSettings) {
        context.getSharedPreferences(PREFS, 0).edit()
            .putString("game:${GameStorageKey.fromUri(uri)}", settingsJson(settings).toString()).apply()
    }

    fun displayName(context: android.content.Context, uri: Uri): String {
        val cursor = context.contentResolver.query(uri, null, null, null, null)
        return cursor?.use {
            val index = it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && it.moveToFirst()) it.getString(index) else null
        } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "GBA game"
    }

    private fun readSettings(raw: String?, fallback: PlayerSettings): PlayerSettings {
        if (raw == null) return fallback
        return runCatching {
            val json = JSONObject(raw)
            PlayerSettings(
                fastForward = json.optDouble("fastForward", fallback.fastForward.toDouble()).toFloat().coerceIn(2f, 8f),
                aspectRatio = json.optString("aspectRatio", fallback.aspectRatio),
                smoothPixels = json.optBoolean("smoothPixels", fallback.smoothPixels),
                autoSave = json.optBoolean("autoSave", fallback.autoSave),
                skin = json.optString("skin", fallback.skin),
                controlSize = json.optDouble("controlSize", fallback.controlSize.toDouble()).toFloat().coerceIn(0.8f, 1.05f),
                controlOpacity = json.optDouble("controlOpacity", fallback.controlOpacity.toDouble()).toFloat().coerceIn(0.35f, 1f),
                touchLayout = json.optString("touchLayout", fallback.touchLayout).let { if (it == "Flipped") it else "Standard" }
            )
        }.getOrDefault(fallback)
    }

    private fun settingsJson(settings: PlayerSettings) = JSONObject()
        .put("fastForward", settings.fastForward)
        .put("aspectRatio", settings.aspectRatio)
        .put("smoothPixels", settings.smoothPixels)
        .put("autoSave", settings.autoSave)
        .put("skin", settings.skin)
        .put("controlSize", settings.controlSize)
        .put("controlOpacity", settings.controlOpacity)
        .put("touchLayout", settings.touchLayout)
}

