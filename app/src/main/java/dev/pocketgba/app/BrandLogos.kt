package dev.pocketgba.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight

internal val brandLogoNames = listOf("Portal", "Orbit", "D-pad", "Crystal", "Motion", "Pixel Grid")

@androidx.compose.runtime.Composable
internal fun BrandLogoMark(name: String, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val mint = Color(0xFF7BE0C1)
        val violet = Color(0xFF9B7BFF)
        val cyan = Color(0xFF58D9F5)
        val gold = Color(0xFFFFD166)
        when (name) {
            "Orbit" -> {
                drawCircle(violet, radius = w * .37f, style = Stroke(w * .075f))
                drawCircle(mint, radius = w * .23f, style = Stroke(w * .055f))
                drawLine(gold, Offset(w * .12f, h * .78f), Offset(w * .82f, h * .18f), w * .055f, cap = StrokeCap.Round)
                drawCircle(Color.White, radius = w * .07f, center = Offset(w * .5f, h * .5f))
            }
            "D-pad" -> {
                drawRoundRect(violet, Offset(w*.37f,h*.12f), Size(w*.26f,h*.76f), androidx.compose.ui.geometry.CornerRadius(w*.07f))
                drawRoundRect(mint, Offset(w*.12f,h*.37f), Size(w*.76f,h*.26f), androidx.compose.ui.geometry.CornerRadius(w*.07f))
                drawCircle(gold, w*.07f, Offset(w*.5f,h*.5f))
            }
            "Crystal" -> {
                val p = Path().apply { moveTo(w*.5f,h*.06f); lineTo(w*.88f,h*.35f); lineTo(w*.72f,h*.88f); lineTo(w*.28f,h*.88f); lineTo(w*.12f,h*.35f); close() }
                drawPath(p, violet, style = Stroke(w*.065f))
                val core = Path().apply { moveTo(w*.5f,h*.22f); lineTo(w*.72f,h*.4f); lineTo(w*.5f,h*.76f); lineTo(w*.28f,h*.4f); close() }
                drawPath(core, mint)
                drawLine(gold, Offset(w*.5f,h*.22f), Offset(w*.5f,h*.76f), w*.035f)
            }
            "Motion" -> {
                val p = Path().apply { moveTo(w*.12f,h*.68f); cubicTo(w*.34f,h*.1f,w*.58f,h*.92f,w*.88f,h*.28f) }
                drawPath(p, violet, style = Stroke(w*.16f, cap = StrokeCap.Round))
                drawPath(p, mint, style = Stroke(w*.055f, cap = StrokeCap.Round))
                drawCircle(gold, w*.07f, Offset(w*.86f,h*.25f))
            }
            "Pixel Grid" -> {
                val cells = listOf(0 to 1,1 to 0,1 to 1,1 to 2,2 to 1,2 to 2,3 to 0,3 to 1,3 to 2)
                cells.forEachIndexed { i, cell ->
                    drawRoundRect(if (i % 3 == 0) violet else if (i % 3 == 1) mint else cyan,
                        Offset(w*(.16f+cell.first*.18f),h*(.14f+cell.second*.24f)),Size(w*.14f,h*.18f),
                        androidx.compose.ui.geometry.CornerRadius(w*.025f))
                }
            }
            else -> {
                drawRoundRect(violet, Offset(w*.1f,h*.1f), Size(w*.8f,h*.8f), androidx.compose.ui.geometry.CornerRadius(w*.2f), style = Stroke(w*.075f))
                drawRoundRect(mint, Offset(w*.23f,h*.23f), Size(w*.54f,h*.54f), androidx.compose.ui.geometry.CornerRadius(w*.14f), style = Stroke(w*.07f))
                drawRect(gold, Offset(w*.42f,h*.42f), Size(w*.16f,h*.16f))
                drawRect(cyan, Offset(w*.61f,h*.61f), Size(w*.11f,h*.11f))
            }
        }
    }
}

@androidx.compose.runtime.Composable
internal fun BrandLogoChoice(selected: Boolean, name: String, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = if (selected) Color(0xFF263B40) else Panel)
    ) {
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            BrandLogoMark(name, Modifier.size(38.dp))
            Column(Modifier.weight(1f)) {
                Text(name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(if (selected) "Selected logo" else "Tap to use", color = if (selected) Mint else Soft, fontSize = 10.sp)
            }
            if (selected) Text("✓", color = Mint, fontWeight = FontWeight.Bold)
        }
    }
}
