package dev.pocketgba.app

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

private val Ink = Color(0xFF10151D)
private val Panel = Color(0xFF1B2530)
private val Mint = Color(0xFF7BE0C1)
private val Soft = Color(0xFFACB9C7)

data class RomEntry(val uri: String, val title: String)

data class PlayerSettings(
    val fastForward: Float = 2f,
    val aspectRatio: String = "Original",
    val smoothPixels: Boolean = false,
    val autoSave: Boolean = true,
    val skin: String = "Mint"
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
    var showCoreNotice by remember { mutableStateOf(false) }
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

    Surface(Modifier.fillMaxSize(), color = Ink) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("POCKET GBA", color = Mint, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    Text(if (page == "Library") "Your game shelf" else "Player settings", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                }
                Text("MVP", color = Soft, fontSize = 12.sp)
            }

            when (page) {
                "Library" -> LibraryPage(
                    modifier = Modifier.weight(1f),
                    games = games,
                    selected = selected,
                    onSelect = { game -> selected = game; override = PocketStore.loadOverride(context, game.uri, global) },
                    onImport = { romPicker.launch(arrayOf("*/*")) },
                    onPlay = { showCoreNotice = true },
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

    if (showCoreNotice) {
        AlertDialog(
            onDismissRequest = { showCoreNotice = false },
            title = { Text("Game engine is not connected yet") },
            text = { Text("Your ROM is saved in the library. The next milestone is integrating a licensed GBA engine so Pocket GBA can run it.") },
            confirmButton = { TextButton(onClick = { showCoreNotice = false }) { Text("OK") } },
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
                Column(Modifier.fillMaxWidth().padding(18.dp)) {
                    Text("A simple shelf for your GBA collection", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(5.dp))
                    Text("Import your own .gba or .zip files. Pocket GBA keeps access to the files you choose.", color = Soft, fontSize = 13.sp)
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = onImport) { Text("Import games") }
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
                    Column(Modifier.weight(1f)) {
                        Text(game.title, color = Color.White, fontWeight = FontWeight.Medium)
                        Text(if (selected == game) "Selected · core pending" else "Tap to select", color = Soft, fontSize = 12.sp)
                    }
                    TextButton(onClick = { onRemove(game) }) { Text("Remove", color = Soft) }
                }
            }
        }
        if (selected != null) {
            item {
                Spacer(Modifier.height(12.dp))
                Text("PER-GAME OPTIONS", color = Mint, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                Spacer(Modifier.height(4.dp))
                Text("These values are stored for ${selected.title} and can override global settings.", color = Soft, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                SpeedSetting(override.fastForward, { onOverrideChange(override.copy(fastForward = it)) })
                ToggleSetting("Smooth pixels", "Use filtered scaling for this game", override.smoothPixels) {
                    onOverrideChange(override.copy(smoothPixels = it))
                }
                ToggleSetting("Auto-save", "Remember this game's resume preference", override.autoSave) {
                    onOverrideChange(override.copy(autoSave = it))
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onPlay) { Text("Play") }
                    Text("Engine integration is the next milestone", color = Soft, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterVertically))
                }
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
                    Text("Settings are saved on this device. Save states, controller remapping, shaders, and the emulator engine are not connected yet.", color = Soft, fontSize = 13.sp)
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

    fun loadOverride(context: android.content.Context, uri: String, fallback: PlayerSettings): PlayerSettings = readSettings(
        context.getSharedPreferences(PREFS, 0).getString("game:${uri.hashCode()}", null), fallback
    )

    fun saveOverride(context: android.content.Context, uri: String, settings: PlayerSettings) {
        context.getSharedPreferences(PREFS, 0).edit()
            .putString("game:${uri.hashCode()}", settingsJson(settings).toString()).apply()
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
                skin = json.optString("skin", fallback.skin)
            )
        }.getOrDefault(fallback)
    }

    private fun settingsJson(settings: PlayerSettings) = JSONObject()
        .put("fastForward", settings.fastForward)
        .put("aspectRatio", settings.aspectRatio)
        .put("smoothPixels", settings.smoothPixels)
        .put("autoSave", settings.autoSave)
        .put("skin", settings.skin)
}

