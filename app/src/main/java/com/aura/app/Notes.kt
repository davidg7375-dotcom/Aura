package com.aura.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun NotesScreen(store: AuraStore, nav: Nav) {
    var editing by remember { mutableStateOf<Note?>(null) }
    var creating by remember { mutableStateOf(false) }
    val list = sortedNotes(store.notes)

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("פתקים", onBack = { nav.back() }) {
            IconButton(onClick = { creating = true }) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(AuraColors.Green),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Rounded.Add, "פתק חדש", tint = Color.White) }
            }
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (list.isEmpty()) {
                Spacer(Modifier.height(40.dp))
                Text(
                    "אין פתקים עדיין",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = AuraColors.Ink,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("לחצו על + כדי להוסיף פתק.", fontSize = 14.sp, color = AuraColors.Muted)
            }
            list.forEach { n ->
                AuraCard(Modifier.fillMaxWidth(), onClick = { editing = n }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            if (n.title.isNotBlank()) {
                                Text(
                                    n.title,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = AuraColors.Ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (n.text.isNotBlank()) {
                                Text(
                                    n.text,
                                    fontSize = 14.sp,
                                    color = if (n.title.isBlank()) AuraColors.Ink else AuraColors.Muted,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (n.pinned) {
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.Rounded.PushPin, "מוצמד", tint = AuraColors.Green, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (creating || editing != null) {
        val n = editing
        NoteDialog(
            note = n,
            onSave = { t, x, p -> store.saveNote(n?.id, t, x, p) },
            onDelete = n?.let { { store.deleteNote(it.id) } },
            onDismiss = { creating = false; editing = null }
        )
    }
}

@Composable
private fun NoteDialog(note: Note?, onSave: (String, String, Boolean) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    var title by remember { mutableStateOf(note?.title ?: "") }
    var text by remember { mutableStateOf(note?.text ?: "") }
    var pinned by remember { mutableStateOf(note?.pinned ?: false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (note == null) "פתק חדש" else "עריכת פתק") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, singleLine = true, label = { Text("כותרת (אופציונלי)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(text, { text = it }, minLines = 4, maxLines = 8, label = { Text("הפתק") }, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = { pinned = !pinned }) {
                    Icon(Icons.Rounded.PushPin, null, tint = if (pinned) AuraColors.Green else AuraColors.Muted, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (pinned) "מוצמד למעלה" else "הצמדה למעלה", color = AuraColors.GreenDark)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.isNotBlank() || text.isNotBlank(),
                onClick = { onSave(title, text, pinned); onDismiss() }
            ) { Text("שמירה") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = { onDelete(); onDismiss() }) { Text("מחיקה", color = AuraColors.DueFg) }
                }
                TextButton(onClick = onDismiss) { Text("ביטול") }
            }
        }
    )
}
