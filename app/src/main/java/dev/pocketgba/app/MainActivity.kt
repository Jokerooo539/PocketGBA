package dev.pocketgba.app

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
private fun GamePlayerScreen(game: RomEntry, onExit: () -> Unit) {
    val heldKeys = remember { mutableStateOf(0) }
    var fastForward by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var showControlsSettings by remember { mutableStateOf(false) }
    var showSaveManager by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(game.uri) {
        val audioPlayer = runCatching { EmulatorAudioPlayer(NativeGba.audioSampleRate()) }.getOrNull()
        onDispose { audioPlayer?.close() }
    }
    DisposableEffect(lifecycleOwner, game.uri) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                runCatching {
                    NativeGba.saveData()?.let { data ->
                        GameFileStore.writeAtomically(GameFileStore.saveFile(context, game), data)
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching {
                NativeGba.saveData()?.let { data ->
                    GameFileStore.writeAtomically(GameFileStore.saveFile(context, game), data)
                }
            }
            NativeGba.stop()
        }
    }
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
                GameFileStore.writeAtomically(slot.file, state)
            }.onSuccess {
                message = "${slot.title} saved"
                saveSlots = loadSavedStateSlots(context, game)
            }.onFailure {
                message = "Could not write the save file"
            }
        }
    }
    fun loadSlot(slot: SavedStateSlot) {
        val loaded = runCatching { slot.file.isFile && NativeGba.quickLoad(GameFileStore.readBounded(slot.file, GameFileStore.MAX_STATE_BYTES)) }.getOrDefault(false)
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
            OutlinedButton(onClick = { fastForward = !fastForward; NativeGba.setFastForward(if (fastForward) settings.fastForward else 1f) }, modifier = Modifier.weight(1f)) {
                Text(if (fastForward) "Speed ${settings.fastForward.toInt()}×" else "Speed 1×", maxLines = 1)
            }
            HoldAction("⏪ Rewind", { pressed -> NativeGba.setRewinding(pressed) }, Modifier.weight(1f).height(42.dp), settings.skin)
            OutlinedButton(onClick = { showSaveManager = true }, modifier = Modifier.weight(1f)) { Text("Saves", maxLines = 1) }
        }
        if (message.isNotBlank()) Text(message, color = Mint, fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp))
        AndroidView(
            factory = { GameCanvasView(it) },
            modifier = Modifier.fillMaxWidth().aspectRatio(if (settings.aspectRatio == "4:3") 4f / 3f else 1.5f).padding(vertical = 6.dp),
            update = {
                it.setRenderSettings(settings.aspectRatio, settings.smoothPixels)
                it.onControllerKey = onKey
                it.requestFocus()
            }
        )
        Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.SpaceEvenly) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                if (settings.touchLayout == "Flipped") {
                    ActionPad(onKey, settings.controlSize, settings.controlOpacity, settings.skin)
                    DPadControl(onKey, settings.controlSize, settings.controlOpacity, settings.skin)
                } else {
                    DPadControl(onKey, settings.controlSize, settings.controlOpacity, settings.skin)
                    ActionPad(onKey, settings.controlSize, settings.controlOpacity, settings.skin)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                HoldKey("SELECT", 2, onKey, Modifier.width((70 * settings.controlSize).dp).height((50 * settings.controlSize).dp), settings.controlOpacity, settings.skin)
                HoldKey("START", 3, onKey, Modifier.width((70 * settings.controlSize).dp).height((50 * settings.controlSize).dp), settings.controlOpacity, settings.skin)
                HoldKey("L", 9, onKey, Modifier.size(width = (52 * settings.controlSize).dp, height = (44 * settings.controlSize).dp), settings.controlOpacity, settings.skin)
                HoldKey("R", 8, onKey, Modifier.size(width = (52 * settings.controlSize).dp, height = (44 * settings.controlSize).dp), settings.controlOpacity, settings.skin)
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
    var selected by remember {
        val lastSelectedUri = PocketStore.loadLastSelectedGame(context)
        mutableStateOf(games.firstOrNull { it.uri == lastSelectedUri })
    }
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
            val save = withContext(Dispatchers.IO) {
                val file = GameFileStore.saveFile(context, game)
                if (file.isFile) runCatching { GameFileStore.readBounded(file, GameFileStore.MAX_SAVE_BYTES) }.getOrNull() else null
            }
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
                runCatching { NativeGba.saveData()?.let { data -> GameFileStore.writeAtomically(GameFileStore.saveFile(context, game), data) } }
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
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        BrandLogoMark(global.appLogo, Modifier.size(46.dp))
                        Column {
                            Text("BERRYBOY PRO", color = Mint, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                            Text(if (page == "Library") "Your game shelf" else "Player settings", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                        }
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
                        onSelect = { game ->
                            val gameSettings = PocketStore.loadOverride(context, game.uri, global)
                            selected = game
                            override = gameSettings
                            PocketStore.saveLastSelectedGame(context, game.uri.takeIf { gameSettings.autoSave })
                        },
                        onImport = { romPicker.launch(arrayOf("application/octet-stream", "application/zip", "*/*")) },
                        onPlay = { selected?.let { queuedGame = it } },
                        onRemove = { game ->
                            games.remove(game)
                            PocketStore.saveGames(context, games)
                            if (selected == game) {
                                selected = null
                                PocketStore.saveLastSelectedGame(context, null)
                            }
                        },
                        override = override,
                        onOverrideChange = { next ->
                            override = next
                            selected?.let {
                                PocketStore.saveOverride(context, it.uri, next)
                                PocketStore.saveLastSelectedGame(context, it.uri.takeIf { next.autoSave })
                            }
                        }
                    )
                    else -> SettingsPage(
                        modifier = Modifier.weight(1f),
                        settings = global,
                        onChange = { next ->
                            global = next
                            PocketStore.saveSettings(context, next)
                            selected?.let { game ->
                                val gameSettings = PocketStore.loadOverride(context, game.uri, next)
                                PocketStore.saveLastSelectedGame(context, game.uri.takeIf { gameSettings.autoSave })
                            }
                        }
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

