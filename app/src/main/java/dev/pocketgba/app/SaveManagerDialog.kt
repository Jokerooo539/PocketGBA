package dev.pocketgba.app

import androidx.compose.runtime.Composable

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun SaveManagerDialog(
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

