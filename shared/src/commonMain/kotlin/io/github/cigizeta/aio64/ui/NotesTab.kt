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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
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

/**
 * The Notes tab, reading: the board's game's note in a frame like Ask
 * AI's, its text scrolling and deaf to taps (scrolling never starts the
 * editing), and "Edit" pinned in the lower right corner, where Ask AI has
 * its button. On the playing board too, editable: notes are allowed in
 * correspondence, as books are (developer).
 */
@Composable
internal fun NotesTab(state: AnalysisState, modifier: Modifier) {
    state.revision
    val colors = MaterialTheme.colorScheme
    val notes = state.notes
    val message = when {
        notes == null -> "No notes in this build."
        else -> null
    }
    if (message != null || notes == null) {
        Text(message.orEmpty(), modifier.padding(horizontal = 12.dp, vertical = 8.dp), color = colors.onSurfaceVariant)
        return
    }
    val game = state.noteGame
    val text = game?.let { notes.text(it) }
    // No Clear here: one tap would delete the note for good (developer).
    NoteFrame(modifier, "Edit", state::editNote, canClear = false, onClear = null) {
        ScrollColumn(Modifier.fillMaxSize()) {
            Text(
                text ?: "No note for this game.",
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                // No note: italic, as the question's placeholder (AskTab);
                // not grey, which was hard to read (developer).
                fontStyle = if (text == null) FontStyle.Italic else null,
                color = colors.onSurface,
            )
        }
    }
}

/** The note's outlined frame, and below it, never over the text, a row
 * with Clear, if [onClear], on the left and the [button] on the right, as the question's
 * (developer, 2026-12-22): as tall as the board's bottom bar, which it
 * lines up with in landscape. */
@Composable
private fun NoteFrame(
    modifier: Modifier,
    button: String,
    onClick: () -> Unit,
    canClear: Boolean,
    onClear: (() -> Unit)?,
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
            // As the question's Clear (AskTab).
            if (onClear != null) {
                OutlinedButton(
                    onClick = onClear,
                    enabled = canClear,
                    modifier = Modifier.height(40.dp),
                    border = BorderStroke(1.dp, if (canClear) colors.primary else colors.outline),
                ) { Text("Clear") }
            }
            Spacer(Modifier.weight(1f))
            Button(onClick = onClick) { Text(button) }
        }
    }
}

/**
 * The note being edited. In portrait ([bar]), over the whole screen above
 * the keyboard (the keyboard rules the board out): a top bar with a back
 * arrow and the game written about, then the text. In landscape, under the
 * tab row: no bar, which would repeat the screen's title and back arrow
 * (developer), but the frame of the note read, Done where Edit was. The
 * cursor starts at the text's start, what is in view, then goes where
 * tapped. Kept as a draft a second after the last keystroke; the session
 * ends with the back arrow or Done, the keyboard closing (Android's Back
 * closes it first), or this screen going.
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
        notes.saveDraft()
    }
    // The keyboard is not open yet when this screen appears: only its
    // closing after it opened ends the session.
    var opened by remember(session) { mutableStateOf(false) }
    LaunchedEffect(keyboardOpen) {
        if (keyboardOpen) opened = true else if (opened) notes.endEditing()
    }
    DisposableEffect(session) { onDispose { notes.endEditing() } }

    val field = @Composable { fieldModifier: Modifier ->
        BasicTextField(
            value = value,
            onValueChange = {
                value = it
                notes.type(it.text)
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
            "Done",
            notes::endEditing,
            canClear = value.text.isNotEmpty(),
            onClear = {
                value = TextFieldValue("")
                notes.type("")
            },
        ) {
            field(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp))
        }
        return
    }
    Column(modifier.background(colors.surface)) {
        Row(
            Modifier.fillMaxWidth().height(48.dp).background(colors.surfaceVariant).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start,
        ) {
            TextButton(
                onClick = notes::endEditing,
                modifier = Modifier.semantics { contentDescription = "Back to the board" },
            ) { BackArrow() }
            Text(
                "Note: ${session.title}",
                style = MaterialTheme.typography.titleMedium,
                color = colors.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        field(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp, vertical = 12.dp))
    }
}

/** An arrow pointing left, as Android's top bars have. */
@Composable
private fun BackArrow() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val w = size.width
        val stroke = 2.5.dp.toPx()
        drawLine(color, Offset(w * 0.18f, w / 2), Offset(w * 0.84f, w / 2), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.18f, w / 2), Offset(w * 0.45f, w * 0.23f), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.18f, w / 2), Offset(w * 0.45f, w * 0.77f), stroke, StrokeCap.Round)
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
                    Text(conflict.stored.ifEmpty { "(deleted)" })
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
            onDismissRequest = { notes.problem = null },
            confirmButton = { TextButton(onClick = { notes.problem = null }) { Text("OK") } },
            text = { Text(it) },
        )
    }
}
