package io.github.cigizeta.aio64.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextDecoration
import io.github.cigizeta.aio64.notes.MoveMark
import io.github.cigizeta.aio64.notes.checkMoveLines
import io.github.cigizeta.aio64.notes.notePosition

/** The [text] of [key]'s note, exactly as it was typed (developer,
 * 2026-12-29: no Markdown, the notes are for playing chess), the mistakes in
 * its moves marked. */
@Composable
internal fun NoteText(key: String, text: String, modifier: Modifier) {
    val marks = remember(key, text) { notePosition(key)?.let { checkMoveLines(text, it) }.orEmpty() }
    val colors = MaterialTheme.colorScheme
    Text(
        marked(text, marks, colors.error, colors.outline),
        modifier,
        style = MaterialTheme.typography.bodyMedium,
    )
}

/** [text] with a mistake underlined, in [wrong] too, unlike a spell checker's,
 * and the moves after it, not checked, in [unchecked]. */
internal fun marked(text: String, marks: List<MoveMark>, wrong: Color, unchecked: Color): AnnotatedString =
    AnnotatedString(
        text,
        marks.map {
            val style = if (it.reason != null) {
                SpanStyle(color = wrong, textDecoration = TextDecoration.Underline)
            } else {
                SpanStyle(color = unchecked)
            }
            AnnotatedString.Range(style, it.start, it.end)
        },
    )
