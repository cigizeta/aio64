package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.VerticalScrollbarFor
import io.github.cigizeta.aio64.localDateTime
import io.github.cigizeta.aio64.notes.DeletedNote
import io.github.cigizeta.aio64.notes.notePosition
import io.github.cigizeta.aio64.notes.readMarkdown
import io.github.cigizeta.aio64.ui.board.Board

/** Notes, from More: the texts not saved, if any, a tap opening the position
 * at its Notes tab, and the trash. Not the notes saved: arranging them is the
 * job of the book's exporter, another project (developer, 2026-12-29). A
 * screen in place of the app, as TV. */
@Composable
internal fun NotesScreen(state: AnalysisState, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        TopBar("Notes", { NoteIcon() }, onBack = onBack)
        val all = state.notes ?: return@Column
        val unsaved = all.all().filter { !it.isSaved }
        // The note of the trash being read, or null.
        var reading by remember { mutableStateOf<DeletedNote?>(null) }
        // On its position a restored note, not saved yet, has its Edit and
        // Save at hand.
        fun restore(note: DeletedNote) {
            reading = null
            if (all.restore(note)) state.openNote(note.key)
        }
        reading?.let { note ->
            DeletedDialog(
                note,
                onRestore = { restore(note) },
                onClose = { reading = null },
            )
        }
        val list = rememberLazyListState()
        Box(Modifier.fillMaxWidth().weight(1f)) {
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), state = list) {
                if (unsaved.isNotEmpty()) {
                    item(key = "unsaved") { Heading("$NOT_SAVED (${unsaved.size})") }
                    items(unsaved, key = { it.key }) { note ->
                        NoteLine(note.key, note.text, status = null, Modifier.clickable { state.openNote(note.key) })
                    }
                }
                if (all.deleted.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            "The trash is empty.",
                            Modifier.padding(vertical = 8.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    item(key = "trash") { Heading("Trash (${all.deleted.size})") }
                    items(all.deleted, key = { "${it.key} ${it.deleted}" }) { note ->
                        DeletedRow(note, onRead = { reading = note }, onRestore = { restore(note) })
                    }
                }
            }
            VerticalScrollbarFor(list, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        }
    }
    state.notes?.let { NoteDialogs(it) }
}

/** With the time: a position can have several notes in the trash, deleted on
 * the same day and beginning with the same line (developer, 2026-12-29). */
private fun deletedOn(note: DeletedNote): String = "Deleted on ${localDateTime(note.deleted)}"

/** A note in the trash; a tap shows it whole. */
@Composable
private fun DeletedRow(note: DeletedNote, onRead: () -> Unit, onRestore: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            NoteLine(note.key, note.text, deletedOn(note), Modifier.clickable(onClick = onRead))
        }
        TextButton(onClick = onRestore) { Text("Restore") }
    }
}

/** A note in the trash, whole, to tell it from another of its position. */
@Composable
private fun DeletedDialog(note: DeletedNote, onRestore: () -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(deletedOn(note), style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                NoteText(note.text, Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(onClick = onRestore) { Text("Restore") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Close") } },
    )
}

@Composable
private fun Heading(text: String) {
    Text(text, Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.titleMedium)
}

/** A small diagram, the note's first line, and its [status]. */
@Composable
private fun NoteLine(key: String, text: String, status: String?, modifier: Modifier = Modifier) {
    val position = remember(key) { notePosition(key) } ?: return
    // Without the Markdown's marks: a heading, most often.
    val first = remember(text) { readMarkdown(text).firstOrNull()?.text }
    Row(
        Modifier.fillMaxWidth().then(modifier).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Board(
            position = position,
            flipped = false,
            lastMove = null,
            selected = null,
            targets = emptySet(),
            dragEnabled = false,
            // Only a picture: the tap is the row's.
            onPress = {},
            onRelease = { _, _ -> },
            modifier = Modifier.size(80.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(
                first ?: EMPTIED,
                style = MaterialTheme.typography.bodyMedium,
                fontStyle = if (first == null) FontStyle.Italic else null,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (status != null) {
                Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
