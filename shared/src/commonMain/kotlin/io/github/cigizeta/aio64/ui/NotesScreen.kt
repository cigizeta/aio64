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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.VerticalScrollbarFor
import io.github.cigizeta.aio64.notes.notePosition
import io.github.cigizeta.aio64.notes.readMarkdown
import io.github.cigizeta.aio64.ui.board.Board

/** Notes, from More: every note, the last changed first; a tap opens its
 * position, at the Notes tab (developer, 2026-12-26). A screen in place of
 * the app, as TV. */
@Composable
internal fun NotesScreen(state: AnalysisState, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        TopBar("Notes", { NoteIcon() }, onBack = onBack)
        val notes = state.notes?.all().orEmpty()
        if (notes.isEmpty()) {
            Text(
                "No notes yet. Write one in the Notes tab of any board.",
                Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }
        val list = rememberLazyListState()
        Box(Modifier.fillMaxWidth().weight(1f)) {
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), state = list) {
                items(notes, key = { it.key }) { NoteRow(it, onOpen = { state.openNote(it.key) }) }
            }
            VerticalScrollbarFor(list, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        }
    }
}

/** A small diagram, the note's first line, and whether it is a draft or not
 * saved. */
@Composable
private fun NoteRow(note: NotesState.View, onOpen: () -> Unit) {
    val position = remember(note.key) { notePosition(note.key) } ?: return
    // Without the Markdown's marks: a heading, most often.
    val first = remember(note.text) { readMarkdown(note.text).firstOrNull()?.text }
    val status = when {
        !note.isSaved -> NOT_SAVED
        note.draft -> "Draft"
        else -> null
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(vertical = 6.dp),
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
