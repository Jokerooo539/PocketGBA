package dev.pocketgba.app

import androidx.compose.runtime.Composable

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
private fun skinSurface(skin: String): Color = when (skin) {
    "Slate" -> Color(0xFF354657)
    "Classic" -> Color(0xFF665C43)
    else -> Color(0xFF26343D)
}

private fun skinAccent(skin: String): Color = when (skin) {
    "Slate" -> Color(0xFFB9D8F2)
    "Classic" -> Color(0xFFFFD98E)
    else -> Mint
}

internal fun DPadControl(onKey: (Int, Boolean) -> Unit, scale: Float, opacity: Float, skin: String = "Mint") {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        HoldKey("↑", 6, onKey, Modifier.size((56 * scale).dp), opacity, skin)
        Row {
            HoldKey("←", 5, onKey, Modifier.size((56 * scale).dp), opacity, skin)
            HoldKey("↓", 7, onKey, Modifier.size((56 * scale).dp), opacity, skin)
            HoldKey("→", 4, onKey, Modifier.size((56 * scale).dp), opacity, skin)
        }
    }
}

@Composable
internal fun ActionPad(onKey: (Int, Boolean) -> Unit, scale: Float, opacity: Float, skin: String = "Mint") {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        HoldKey("B", 1, onKey, Modifier.size((66 * scale).dp), opacity, skin)
        HoldKey("A", 0, onKey, Modifier.size((66 * scale).dp), opacity, skin)
    }
}

@Composable
internal fun HoldKey(label: String, key: Int, onKey: (Int, Boolean) -> Unit, modifier: Modifier = Modifier, opacity: Float = 1f, skin: String = "Mint") {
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
        color = skinSurface(skin).copy(alpha = opacity),
        shape = RoundedCornerShape(18.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(label, color = skinAccent(skin), fontSize = if (label.length > 1) 11.sp else 17.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun HoldAction(label: String, onPress: (Boolean) -> Unit, modifier: Modifier = Modifier, skin: String = "Mint") {
    Surface(
        modifier = modifier.padding(3.dp).pointerInput(label) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                onPress(true)
                try { waitForUpOrCancellation() } finally { onPress(false) }
            }
        },
        color = skinSurface(skin),
        shape = RoundedCornerShape(18.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
            Text(label, color = skinAccent(skin), fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

