package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * The note symbol, after Material's `edit_note`: three lines of text and a
 * pencil writing beside them. Drawn, like the app's other symbols.
 */
@Composable
internal fun NoteIcon(size: Dp = 24.dp, modifier: Modifier = Modifier) {
    val color = LocalContentColor.current
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val stroke = w * 0.085f
        listOf(0.25f to 0.6f, 0.42f to 0.6f, 0.59f to 0.38f).forEach { (y, end) ->
            drawLine(color, Offset(w * 0.1f, w * y), Offset(w * end, w * y), stroke, StrokeCap.Round)
        }
        // The pencil: a thick body going up to the right, its point at the
        // lower left, as in the Material symbol.
        drawLine(color, Offset(w * 0.53f, w * 0.85f), Offset(w * 0.86f, w * 0.52f), w * 0.17f, StrokeCap.Butt)
        drawLine(color, Offset(w * 0.45f, w * 0.93f), Offset(w * 0.53f, w * 0.85f), w * 0.08f, StrokeCap.Round)
    }
}

/** A text typed and not saved yet, wherever a note is shown. */
internal const val NOT_SAVED = "Not saved"

/** In place of a note's text emptied and not saved yet. */
internal const val EMPTIED = "Emptied: saving it deletes the note."

/** While GitHub has not answered yet. */
private const val SAVING = "Saving..."

/**
 * The Notes tab, reading: the note on the board's position in a frame like
 * Ask AI's, its text scrolling and deaf to taps (scrolling never starts the
 * editing), and "Edit" pinned in the lower right corner, where Ask AI has
 * its button. On the playing board too, editable: notes are allowed in
 * correspondence, as books are (developer). A text not saved yet is shown as
 * it was left, "Not saved" in the Draft switch's place.
 */
@Composable
internal fun NotesTab(state: AnalysisState, modifier: Modifier) {
    state.revision
    val colors = MaterialTheme.colorScheme
    val notes = state.notes
    if (notes == null) {
        Text("No notes in this build.", modifier.padding(horizontal = 12.dp, vertical = 8.dp), color = colors.onSurfaceVariant)
        return
    }
    val note = state.noteHere?.let { notes.view(it) }
    val text = note?.text?.takeIf { it.isNotBlank() }
    // No Clear here: one tap would delete the note for good (developer).
    NoteFrame(
        modifier,
        "Edit",
        state::editNote,
        // Left while it was being sent: not again until GitHub answers.
        enabled = notes.saving == null || notes.saving != state.noteHere,
        left = {
            when {
                note == null -> {}
                !note.isSaved -> Text(NOT_SAVED, Modifier.padding(start = 10.dp), style = MaterialTheme.typography.bodyMedium)
                notes.saving == note.key -> Text(SAVING, Modifier.padding(start = 10.dp), style = MaterialTheme.typography.bodyMedium)
                else -> DraftSwitch(note.draft, onChange = { notes.setDraft(note.key, it) })
            }
        },
    ) {
        ScrollColumn(Modifier.fillMaxSize()) {
            val area = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)
            if (text != null) {
                NoteText(text, area)
            } else {
                Text(
                    if (note == null) "No note for this position." else EMPTIED,
                    area,
                    style = MaterialTheme.typography.bodyMedium,
                    // Italic, as the question's placeholder (AskTab); not
                    // grey, which was hard to read (developer).
                    fontStyle = FontStyle.Italic,
                    color = colors.onSurface,
                )
            }
        }
    }
}

/** On, the note is not for the book yet. The word is part of the switch: a
 * tap on either moves it. */
@Composable
private fun DraftSwitch(draft: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.toggleable(draft, role = Role.Switch, onValueChange = onChange).padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Switch(checked = draft, onCheckedChange = null)
        Text("Draft", style = MaterialTheme.typography.bodyMedium)
    }
}

/** The note's outlined frame, and below it, never over the text, a row
 * with [left] on the left and the [button] on the right, as the question's
 * (developer, 2026-12-22): as tall as the board's bottom bar, which it
 * lines up with in landscape. */
@Composable
private fun NoteFrame(
    modifier: Modifier,
    button: String,
    onClick: () -> Unit,
    enabled: Boolean,
    left: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.background(colors.surface).padding(8.dp)) {
        Box(Modifier.fillMaxWidth().weight(1f).border(1.dp, colors.outline, RoundedCornerShape(20.dp)).padding(6.dp)) {
            content()
        }
        Row(
            Modifier.fillMaxWidth().height(BOTTOM_BAR),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            left()
            Spacer(Modifier.weight(1f))
            Button(onClick = onClick, enabled = enabled) { Text(button) }
        }
    }
}

/**
 * The note being edited. In portrait ([bar]), over the whole screen above
 * the keyboard (the keyboard rules the board out): a top bar with the
 * position written about, Save and a back arrow, then the text. In
 * landscape, under the tab row: no bar, which would repeat the screen's title
 * and back arrow (developer), but the frame of the note read, Save where Edit
 * was. Delete asks nothing: the note goes to the trash. The cursor starts at
 * the text's start, what is in view, then goes
 * where tapped. Kept a second after the last keystroke. Only Save saves; the
 * back arrow, the keyboard closing (Android's Back closes it first), or this
 * screen going, leave the text unsaved, as it is.
 */
@Composable
internal fun NoteEditor(notes: NotesState, keyboardOpen: Boolean, modifier: Modifier, bar: Boolean = true) {
    val session = notes.editing ?: return
    val colors = MaterialTheme.colorScheme
    var value by remember(session) { mutableStateOf(TextFieldValue(session.text, TextRange(0))) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(session) {
        focus.requestFocus()
        keyboard?.show()
    }
    LaunchedEffect(value.text) {
        delay(1000)
        notes.keep()
    }
    // The keyboard is not open yet when this screen appears: only its
    // closing after it opened leaves the editor. Not when a failed save's
    // dialog closes it: the editor stays, to try again.
    var opened by remember(session) { mutableStateOf(false) }
    LaunchedEffect(keyboardOpen) {
        val asked = notes.problem != null || notes.conflict != null
        if (keyboardOpen) opened = true else if (opened && !asked) notes.leave()
    }
    DisposableEffect(session) { onDispose { notes.leave() } }

    // What is sent is what is shown: nothing is typed meanwhile. The field
    // stays enabled, or the keyboard would close, which leaves the editor.
    val saving = notes.saving != null
    // An empty page on a position without a note: nothing to delete.
    val canDelete = !saving && (value.text.isNotBlank() || notes.has(session.key))
    val delete = @Composable {
        TextButton(onClick = notes::delete, enabled = canDelete) {
            Text("Delete", color = if (canDelete) colors.error else colors.outline)
        }
    }
    val field = @Composable { fieldModifier: Modifier ->
        BasicTextField(
            value = value,
            onValueChange = {
                if (!saving) {
                    value = it
                    notes.type(it.text)
                }
            },
            modifier = fieldModifier.focusRequester(focus),
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
        )
    }
    if (!bar) {
        // As the note read (NotesTab), so editing looks like the same text
        // made editable.
        NoteFrame(
            modifier,
            if (saving) SAVING else "Save",
            { notes.save() },
            enabled = !saving,
            left = {
                delete()
                Spacer(Modifier.width(8.dp))
                // As the question's Clear (AskTab).
                val canClear = !saving && value.text.isNotEmpty()
                OutlinedButton(
                    onClick = {
                        value = TextFieldValue("")
                        notes.type("")
                    },
                    enabled = canClear,
                    modifier = Modifier.height(40.dp),
                    border = BorderStroke(1.dp, if (canClear) colors.primary else colors.outline),
                ) { Text("Clear") }
            },
        ) {
            field(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp))
        }
        return
    }
    Column(modifier.background(colors.surface)) {
        TopBar(
            session.title,
            { NoteIcon() },
            action = {
                delete()
                Button(onClick = { notes.save() }, Modifier.height(36.dp), enabled = !saving) { Text(if (saving) SAVING else "Save") }
            },
            onBack = notes::leave,
        )
        field(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp, vertical = 12.dp))
    }
}

/** A note's save refused, or failed: said once, and for a refusal resolved
 * on the spot, one text winning. */
@Composable
internal fun NoteDialogs(notes: NotesState) {
    notes.conflict?.let { conflict ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text("The note changed meanwhile") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Stored:", style = MaterialTheme.typography.titleSmall)
                    Text(conflict.stored?.text ?: "(deleted)")
                    Text("This device's:", style = MaterialTheme.typography.titleSmall)
                    Text(conflict.mine.ifEmpty { "(empty)" })
                }
            },
            confirmButton = { TextButton(onClick = { notes.resolve(keepMine = true) }) { Text("Keep this device's") } },
            dismissButton = { TextButton(onClick = { notes.resolve(keepMine = false) }) { Text("Keep the stored one") } },
        )
    }
    notes.problem?.let {
        AlertDialog(
            onDismissRequest = {},
            confirmButton = { TextButton(onClick = { notes.problem = null }) { Text("OK") } },
            text = { Text(it) },
        )
    }
}
