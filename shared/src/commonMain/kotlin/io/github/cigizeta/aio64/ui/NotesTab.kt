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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.notes.EVALUATIONS
import io.github.cigizeta.aio64.notes.checkMoveLines
import io.github.cigizeta.aio64.notes.movedTo
import io.github.cigizeta.aio64.notes.notePosition
import io.github.cigizeta.aio64.prompt.Prompt
import io.github.cigizeta.aio64.shareText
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
 * it was left, under "Not saved". In a calculation, only read: no buttons
 * (developer, 2026-12-29).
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
    val here = state.noteHere
    // Nor while a newer text is on its way: the editing would start from the
    // old one.
    val free = here == null || (notes.saving != here && notes.loading != here)
    // After a pause, so that positions passed quickly cost no call. Again on
    // return to the app, and once the editor is left.
    LaunchedEffect(here, notes.editing == null, state.timesShown) {
        delay(300)
        notes.show(here)
    }
    DisposableEffect(notes) { onDispose { notes.show(null) } }
    val failed = notes.loadProblem?.takeIf { it.first == here }?.second
    // Of this position's note alone: a move of the opponent's, arriving
    // meanwhile, takes the question away.
    var deleting by remember(note?.key) { mutableStateOf(false) }
    if (deleting && note != null) {
        DeleteDialog(
            onDelete = {
                deleting = false
                notes.delete(note.key)
            },
            onCancel = { deleting = false },
        )
    }
    NoteFrame(
        modifier,
        "Edit".takeUnless { state.calculating },
        state::editNote,
        // Left while it was being sent: not again until GitHub answers.
        enabled = free,
        // Here, not in the editor, so that what is deleted is in sight and
        // Save has no dangerous neighbour. It asks first, though the note
        // only goes to the trash (developer, 2026-12-26).
        beside = {
            if (note != null && !state.calculating) {
                TextButton(onClick = { deleting = true }, enabled = notes.saving == null) {
                    Text("Delete", color = if (notes.saving == null) colors.error else colors.outline)
                }
            }
        },
        left = {
            when {
                note == null -> {}
                notes.saving == note.key -> Text(SAVING, Modifier.padding(start = 10.dp), style = MaterialTheme.typography.bodyMedium)
                // The text as shown, saved or not. No AI during a live game,
                // as for Ask AI.
                text != null && state.analysisAllowed -> ProofreadMenu(state, text)
            }
        },
    ) {
        ScrollColumn(Modifier.fillMaxSize()) {
            val area = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)
            // Known before Save: no more is written on top of an old text.
            if (here != null && notes.inConflict(here)) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "This note has changed on GitHub.",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.error,
                    )
                    if (!state.calculating) TextButton(onClick = { notes.compare(here) }, enabled = notes.saving == null && notes.loading == null) {
                        Text(if (notes.loading == here) "Loading..." else "Compare")
                    }
                }
            }
            if (failed != null && note != null) {
                Text(
                    "GitHub has a newer version of this note, but it could not be downloaded. $failed",
                    area,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.error,
                )
            }
            if (note?.isSaved == false) {
                Text(
                    NOT_SAVED,
                    Modifier.padding(start = 10.dp, top = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            if (note != null && text != null) {
                NoteText(note.key, text, area)
            } else {
                Text(
                    when {
                        note != null -> EMPTIED
                        failed != null -> "GitHub has a note for this position, but it could not be downloaded. $failed"
                        here != null && notes.has(here) -> "Loading..."
                        else -> "No note for this position."
                    },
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

/** Before a note is deleted, by Delete or by saving it emptied. */
@Composable
private fun DeleteDialog(onDelete: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Delete this note?") },
        text = { Text("It goes to the trash, in More > Notes, where you can restore it for 30 days.") },
        confirmButton = { TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
    )
}

/** Hands the note's [text] to the AI app chosen in its menu, the last used
 * first, to have its English mistakes pointed out (developer, 2026-12-29).
 * Nothing without an AI app. */
@Composable
private fun ProofreadMenu(state: AnalysisState, text: String) {
    val apps = rememberAiApps(state)
    if (apps.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    Box {
        Row(
            Modifier.clickable { open = !open }.padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Proofread", style = MaterialTheme.typography.bodyMedium)
            DropTriangle()
        }
        AiAppsMenu(
            open,
            apps.sortedByDescending { it.id == state.aiApp },
            onClose = { open = false },
            label = { "With ${it.name}" },
        ) { app ->
            state.chooseAiApp(app.id)
            message = shareText(Prompt.proofread(text, state.tree.current.position.fen), app).message(app, "note")
        }
    }
    message?.let {
        AlertDialog(
            onDismissRequest = {},
            confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } },
            text = { Text(it) },
        )
    }
}

/** The note's outlined frame, and below it, never over the text, a row
 * with [left] on the left and the [button] on the right, after what stands
 * [beside] it, as the question's
 * (developer, 2026-12-22): as tall as the board's bottom bar, which it
 * lines up with in landscape. */
@Composable
private fun NoteFrame(
    modifier: Modifier,
    /** Null: none, its row staying empty. */
    button: String?,
    onClick: () -> Unit,
    enabled: Boolean,
    left: @Composable () -> Unit = {},
    beside: @Composable () -> Unit = {},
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
            // What the buttons leave: a long reason goes on two lines.
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { left() }
            beside()
            Spacer(Modifier.width(8.dp))
            if (button != null) Button(onClick = onClick, enabled = enabled) { Text(button) }
        }
    }
}

/**
 * The note being edited. In portrait ([bar]), over the whole screen above
 * the keyboard (the keyboard rules the board out): a top bar with the
 * position written about and a back arrow. In landscape, under the tab row:
 * no bar, which would repeat the screen's title and back arrow (developer).
 * In both, the frame of the note read, Save where Edit was. The cursor starts where it was left in
 * the last note edited, in any other at the text's start, then goes where
 * tapped. Kept a second after the last keystroke. Only Save saves; the
 * back arrow, the keyboard closing (Android's Back closes it first), or this
 * screen going, leave the text unsaved, as it is.
 */
@Composable
internal fun NoteEditor(notes: NotesState, keyboardOpen: Boolean, modifier: Modifier, bar: Boolean = true) {
    val session = notes.editing ?: return
    val colors = MaterialTheme.colorScheme
    var value by remember(session) {
        // The text may have become shorter meanwhile.
        val cursor = notes.lastCursor?.takeIf { it.first == session.key }?.second?.coerceAtMost(session.text.length)
        mutableStateOf(TextFieldValue(session.text, TextRange(cursor ?: 0)))
    }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(session) {
        focus.requestFocus()
        keyboard?.show()
    }
    // The mistakes in the moves, marked a second after the last keystroke: a
    // move half typed is not one.
    val position = remember(session) { notePosition(session.key) }
    fun check(text: String) = position?.let { checkMoveLines(text, it) }.orEmpty()
    var marks by remember(session) { mutableStateOf(check(session.text)) }
    LaunchedEffect(value.text) {
        delay(1000)
        notes.keep()
        marks = check(value.text)
    }
    // The keyboard is not open yet when this screen appears: only its
    // closing after it opened leaves the editor. Not when a dialog closes it
    // (a failed save's, Discard's): the editor stays, to go on.
    var opened by remember(session) { mutableStateOf(false) }
    var discarding by remember(session) { mutableStateOf(false) }
    var deleting by remember(session) { mutableStateOf(false) }
    LaunchedEffect(keyboardOpen) {
        val asked = notes.problem != null || notes.conflict != null || discarding || deleting
        if (keyboardOpen) opened = true else if (opened && !asked) notes.leave()
    }
    DisposableEffect(session) {
        onDispose {
            notes.lastCursor = session.key to value.selection.end
            notes.leave()
        }
    }

    // What is sent is what is shown: nothing is typed meanwhile. The field
    // stays enabled, or the keyboard would close, which leaves the editor.
    val saving = notes.saving != null
    fun edit(typed: TextFieldValue) {
        if (saving) return
        val new = typed.closingBracket(value)
        marks = marks.movedTo(value.text, new.text)
        value = new
        notes.type(new.text)
    }
    // The colors alone: the text, the cursor and the undo are not touched.
    val marking = remember(marks, colors) {
        VisualTransformation { TransformedText(marked(it.text, marks, colors.error, colors.outline), OffsetMapping.Identity) }
    }
    val field = @Composable { fieldModifier: Modifier ->
        BasicTextField(
            value = value,
            onValueChange = ::edit,
            visualTransformation = marking,
            modifier = fieldModifier.focusRequester(focus),
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
        )
    }
    if (deleting) {
        DeleteDialog(
            onDelete = {
                deleting = false
                notes.save()
            },
            onCancel = {
                deleting = false
                keyboard?.show()
            },
        )
    }
    if (discarding) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Discard your changes?") },
            text = {
                Text(
                    if (notes.isNew) "This note was never saved: what you wrote is lost."
                    else "The note goes back to how it was last saved. What you wrote since then is lost.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    discarding = false
                    notes.discard()
                }) { Text("Discard", color = colors.error) }
            },
            dismissButton = {
                TextButton(onClick = {
                    discarding = false
                    keyboard?.show()
                }) { Text("Cancel") }
            },
        )
    }
    Column(modifier.background(colors.surface)) {
        if (bar) TopBar(session.title, { NoteIcon() }, onBack = notes::leave)
        EvaluationKeys { sign ->
            val at = value.selection
            edit(TextFieldValue(value.text.replaceRange(at.min, at.max, sign), TextRange(at.min + sign.length)))
            focus.requestFocus()
        }
        // As the note read (NotesTab), so editing looks like the same text
        // made editable.
        NoteFrame(
            Modifier.fillMaxWidth().weight(1f),
            if (saving) SAVING else "Save",
            {
                // Refused for a mistake: the cursor goes there, and the reason
                // shows.
                if (notes.saveDeletes) deleting = true else notes.save()?.let {
                    marks = check(value.text)
                    value = value.copy(selection = TextRange(it.end))
                    focus.requestFocus()
                }
            },
            enabled = !saving,
            // Why the move at the cursor is marked.
            left = {
                val cursor = value.selection.end
                marks.firstOrNull { it.reason != null && cursor in it.start..it.end }?.reason?.let {
                    Text(
                        it,
                        Modifier.padding(start = 10.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.error,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            // Not Delete, which here could mean the note or what was just
            // typed (developer, 2026-12-26).
            beside = {
                if (notes.isChanged) {
                    TextButton(onClick = { discarding = true }, enabled = !saving) { Text("Discard") }
                }
            },
        ) {
            field(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp))
        }
    }
}

/** With "]" or ")" added after the cursor, when "[" or "(" was just typed
 * into [old]. */
private fun TextFieldValue.closingBracket(old: TextFieldValue): TextFieldValue {
    val cursor = selection.end
    val typedOne = text.length == old.text.length + 1 && selection.collapsed && cursor == old.selection.end + 1
    if (!typedOne) return this
    val closing = when (text[cursor - 1]) {
        '[' -> "]"
        '(' -> ")"
        else -> return this
    }
    return copy(text = text.replaceRange(cursor, cursor, closing))
}

/** The evaluations, most of which no keyboard has (developer, 2026-12-29): a
 * tap types that sign and nothing else, no space nor brackets. From White
 * winning to Black winning, then unclear. */
@Composable
private fun EvaluationKeys(onType: (String) -> Unit) {
    Row(Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(horizontal = 8.dp)) {
        for (sign in EVALUATIONS) {
            Box(
                Modifier
                    .weight(1f)
                    .height(40.dp)
                    // The text keeps the focus: on the phone the keyboard
                    // closing would leave the editor.
                    .focusProperties { canFocus = false }
                    .clickable(role = Role.Button) { onType(sign) }
                    .semantics { contentDescription = meaning(sign) },
                contentAlignment = Alignment.Center,
            ) {
                Text(sign, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            }
        }
    }
}

private fun meaning(evaluation: String): String = when (evaluation) {
    "+\u2212" -> "White is winning"
    "±" -> "White is clearly better"
    "⩲" -> "White is slightly better"
    "=" -> "Equal"
    "⩱" -> "Black is slightly better"
    "∓" -> "Black is clearly better"
    "\u2212+" -> "Black is winning"
    else -> "Unclear"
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
                    Text("The one you do not keep goes to the trash.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { notes.resolve(keepMine = true) }) { Text("Keep this device's") } },
            dismissButton = {
                // To decide later: both texts stay as they are.
                TextButton(onClick = notes::postpone) { Text("Cancel") }
                TextButton(onClick = { notes.resolve(keepMine = false) }) { Text("Keep the stored one") }
            },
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
