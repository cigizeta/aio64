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
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.VerticalScrollbarFor
import io.github.cigizeta.aio64.localDateTime
import io.github.cigizeta.aio64.notes.DeletedNote
import io.github.cigizeta.aio64.notes.notePosition
import io.github.cigizeta.aio64.notes.readMarkdown
import io.github.cigizeta.aio64.ui.AnalysisState.NotesList
import io.github.cigizeta.aio64.ui.board.Board

/** In the menu, under the title "Notes". */
private val NotesList.entry: String
    get() = when (this) {
        NotesList.NotSaved -> NOT_SAVED
        NotesList.Conflicts -> "Conflicts"
        NotesList.Trash -> "Trash"
    }

/** On the list's own screen, where nothing else says that it is about notes
 * (developer, 2026-12-29). */
private val NotesList.title: String
    get() = when (this) {
        NotesList.NotSaved -> "Notes not saved"
        NotesList.Conflicts -> "Notes in conflict"
        NotesList.Trash -> "Notes in the trash"
    }

/**
 * Notes, from More: a menu of what needs the user, each a list of its own,
 * the texts not saved, those in conflict with GitHub's, and the trash. Not
 * the notes saved: arranging them is the job of the book's exporter, another
 * project (developer, 2026-12-29). A screen in place of the app, as TV.
 */
@Composable
internal fun NotesScreen(state: AnalysisState) {
    Column(Modifier.fillMaxSize()) {
        val list = state.notesList
        TopBar(list?.title ?: "Notes", { NoteIcon() }, onBack = state::notesBack)
        val notes = state.notes ?: return@Column
        // A note in conflict, not saved either, is under Conflicts alone.
        val (conflicts, unsaved) = notes.all().filter { !it.isSaved }.partition { notes.inConflict(it.key) }
        val area = Modifier.fillMaxWidth().weight(1f)
        when (list) {
            null -> Column(area.padding(vertical = 8.dp)) {
                NotesList.entries.forEach {
                    val count = when (it) {
                        NotesList.NotSaved -> unsaved.size
                        NotesList.Conflicts -> conflicts.size
                        NotesList.Trash -> notes.deleted.size
                    }
                    DropdownMenuItem(
                        modifier = MENU_ITEM,
                        contentPadding = MENU_PADDING,
                        text = { Text("${it.entry} ($count)") },
                        trailingIcon = { ArrowIcon(forward = true, toEnd = false) },
                        onClick = { state.openNotesList(it) },
                    )
                }
            }
            NotesList.NotSaved -> NotesToOpen(state, unsaved, "Every note is saved.", area)
            NotesList.Conflicts -> NotesToOpen(state, conflicts, "No conflicts.", area)
            NotesList.Trash -> Trash(state, notes, area)
        }
    }
    state.notes?.let { NoteDialogs(it) }
}

/** Previews only, no Save on them: a note is saved on the board, the whole of
 * it and its position in sight (developer, 2026-12-29). */
@Composable
private fun NotesToOpen(state: AnalysisState, notes: List<NotesState.View>, empty: String, modifier: Modifier) {
    PagedNotes(state, notes, { it.key }, empty, modifier) { note ->
        NoteLine(note.key, note.text, status = null, Modifier.clickable { state.openNote(note.key) })
    }
}

/** The last deleted first; a tap shows the note whole, and there is Restore. */
@Composable
private fun Trash(state: AnalysisState, notes: NotesState, modifier: Modifier) {
    // The note being read, or null.
    var reading by remember { mutableStateOf<DeletedNote?>(null) }
    reading?.let { note ->
        DeletedDialog(
            note,
            // On its position a restored note, not saved yet, has its Edit
            // and Save at hand.
            onRestore = {
                reading = null
                if (notes.restore(note)) state.openNote(note.key)
            },
            onClose = { reading = null },
        )
    }
    PagedNotes(state, notes.deleted, { "${it.key} ${it.deleted}" }, "The trash is empty.", modifier) { note ->
        NoteLine(note.key, note.text, deletedOn(note), Modifier.clickable { reading = note })
    }
}

/** [notes] in pages ([paged]), [empty] without any. */
@Composable
private fun <T> PagedNotes(
    state: AnalysisState,
    notes: List<T>,
    id: (T) -> String,
    empty: String,
    modifier: Modifier,
    row: @Composable (T) -> Unit,
) {
    val pages = pageCount(notes.size)
    // The last page may be gone: its only note saved or restored.
    val page = state.notesPage.coerceIn(0, pages - 1)
    Box(modifier) {
        // Another page starts at its top.
        key(page) {
            val scroll = rememberLazyListState()
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), state = scroll) {
                if (notes.isEmpty()) {
                    item {
                        Text(
                            empty,
                            Modifier.padding(vertical = 8.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                paged(page, pages, onPage = { state.notesPage = it }) {
                    items(notes.drop(page * PAGE).take(PAGE), key = id) { row(it) }
                }
            }
            VerticalScrollbarFor(scroll, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        }
    }
}

/** With the time: a position can have several notes in the trash, deleted on
 * the same day and beginning with the same line (developer, 2026-12-29). */
private fun deletedOn(note: DeletedNote): String = "Deleted on ${localDateTime(note.deleted)}"

/** A note in the trash, whole, under its position: what to restore is
 * decided here, not on a preview (developer, 2026-12-29). */
@Composable
private fun DeletedDialog(note: DeletedNote, onRestore: () -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(deletedOn(note), style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Diagram(note.key, 200.dp, Modifier.align(Alignment.CenterHorizontally))
                NoteText(note.text, Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(onClick = onRestore) { Text("Restore") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Close") } },
    )
}

/** Note [key]'s position, only a picture. */
@Composable
private fun Diagram(key: String, size: Dp, modifier: Modifier = Modifier) {
    val position = remember(key) { notePosition(key) } ?: return
    Board(
        position = position,
        flipped = false,
        lastMove = null,
        selected = null,
        targets = emptySet(),
        dragEnabled = false,
        onPress = {},
        onRelease = { _, _ -> },
        modifier = modifier.size(size),
    )
}

/** A small diagram, the note's first line, and its [status]. The tap is the
 * row's, [modifier]. */
@Composable
private fun NoteLine(key: String, text: String, status: String?, modifier: Modifier = Modifier) {
    // Without the Markdown's marks: a heading, most often.
    val first = remember(text) { readMarkdown(text).firstOrNull()?.text }
    Row(
        Modifier.fillMaxWidth().then(modifier).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Diagram(key, 80.dp)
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
