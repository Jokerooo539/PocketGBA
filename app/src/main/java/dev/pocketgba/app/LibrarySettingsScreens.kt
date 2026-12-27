package dev.pocketgba.app

import androidx.compose.runtime.Composable

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun LibraryPage(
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
internal fun SettingsPage(modifier: Modifier, settings: PlayerSettings, onChange: (PlayerSettings) -> Unit) {
    LazyColumn(modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
        item {
            Text("APP IDENTITY", color = Mint, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        BrandLogoMark(settings.appLogo, Modifier.size(58.dp))
                        Column {
                            Text("BERRYBOY PRO", color = Color.White, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                            Text("${settings.appLogo} logo selected", color = Mint, fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Choose your app logo", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text("Your choice is saved on this device and shown in the app header.", color = Soft, fontSize = 12.sp)
                    Spacer(Modifier.height(10.dp))
                    brandLogoNames.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            pair.forEach { name ->
                                Box(Modifier.weight(1f)) {
                                    BrandLogoChoice(settings.appLogo == name, name) { onChange(settings.copy(appLogo = name)) }
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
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
