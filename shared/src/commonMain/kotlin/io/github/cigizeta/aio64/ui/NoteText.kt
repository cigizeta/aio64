package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.cigizeta.aio64.notes.MarkdownBlock
import io.github.cigizeta.aio64.notes.MarkdownKind
import io.github.cigizeta.aio64.notes.MarkdownRun
import io.github.cigizeta.aio64.notes.readMarkdown

/** A note's text, formatted. */
@Composable
internal fun NoteText(text: String, modifier: Modifier) {
    val blocks = remember(text) { readMarkdown(text) }
    Column(modifier) { blocks.forEach { NoteBlock(it) } }
}

/** As the Wikibook's pages, with taller lines: the moves' boxes need the
 * room. */
@Composable
private fun NoteBlock(block: MarkdownBlock) {
    val body = MaterialTheme.typography.bodyMedium.copy(lineHeight = 24.sp)
    when (block.kind) {
        MarkdownKind.HEADING -> BoxedText(
            block.runs,
            Modifier.padding(top = 8.dp, bottom = 4.dp),
            (if (block.level <= 2) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall)
                .copy(fontWeight = FontWeight.Bold),
        )
        MarkdownKind.PARAGRAPH -> BoxedText(block.runs, Modifier.padding(bottom = 8.dp), body)
        MarkdownKind.ITEM -> Row(Modifier.padding(start = 16.dp * (block.level - 1), bottom = 4.dp)) {
            Text("•", Modifier.widthIn(min = 16.dp).padding(end = 4.dp), style = body)
            BoxedText(block.runs, Modifier.weight(1f), body)
        }
        MarkdownKind.QUOTE -> BoxedText(
            block.runs,
            Modifier.padding(start = 16.dp, bottom = 8.dp),
            body.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
        )
    }
}

/** Text whose moves are in bordered boxes, a thin divider for each pipe
 * (developer, 2026-12-26). Drawn behind the text, not elements in it: a long
 * line of moves goes on to the next line, in a box there too. */
@Composable
private fun BoxedText(runs: List<MarkdownRun>, modifier: Modifier, style: TextStyle) {
    val link = SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline)
    val text = remember(runs, link) { annotated(runs, link) }
    var layout by remember(text) { mutableStateOf<TextLayoutResult?>(null) }
    val border = MaterialTheme.colorScheme.outline
    Text(
        text,
        modifier.drawBehind {
            // Not one of another text, for a frame after a change. The
            // characters alone: the links' style is added to the layout's.
            layout?.takeIf { it.layoutInput.text.text == text.text }?.let { drawBoxes(it, text, border) }
        },
        style = style,
        onTextLayout = { layout = it },
    )
}

/** Marks a line of moves in the text shown. */
private const val MOVES = "moves"

/** Keeps the box's sides off the moves, without breaking the line there. */
private const val INSIDE = "\u00A0"

private fun annotated(runs: List<MarkdownRun>, link: SpanStyle): AnnotatedString = buildAnnotatedString {
    fun AnnotatedString.Builder.content(run: MarkdownRun) {
        if (!run.moves) {
            append(run.text)
            return
        }
        pushStringAnnotation(MOVES, "")
        append(INSIDE)
        for (c in run.text) {
            // There for the space it takes and for screen readers: the
            // divider is drawn over it, as tall as the box.
            if (c == '|') withStyle(SpanStyle(color = Color.Transparent)) { append(c) } else append(c)
        }
        append(INSIDE)
        pop()
    }
    for (run in runs) {
        val style = SpanStyle(
            fontWeight = if (run.bold) FontWeight.Bold else null,
            fontStyle = if (run.italic) FontStyle.Italic else null,
        )
        withStyle(style) {
            val url = run.link
            if (url == null) content(run) else withLink(LinkAnnotation.Url(url, TextLinkStyles(link))) { content(run) }
        }
    }
}

private fun DrawScope.drawBoxes(layout: TextLayoutResult, text: AnnotatedString, color: Color) {
    val width = 1.dp.toPx()
    for (moves in text.getStringAnnotations(MOVES, 0, text.length)) {
        for (line in layout.getLineForOffset(moves.start)..layout.getLineForOffset(moves.end - 1)) {
            val start = maxOf(moves.start, layout.getLineStart(line))
            // Without the space the line was broken at.
            val end = minOf(moves.end, layout.getLineEnd(line, visibleEnd = true))
            if (start >= end) continue
            val left = layout.getBoundingBox(start).left
            val right = layout.getBoundingBox(end - 1).right
            // A little apart from the boxes of the lines above and below.
            val top = layout.getLineTop(line) + width
            val bottom = layout.getLineBottom(line) - width
            drawRoundRect(color, Offset(left, top), Size(right - left, bottom - top), CornerRadius(4.dp.toPx()), style = Stroke(width))
            for (at in start until end) {
                if (text[at] != '|') continue
                val x = layout.getBoundingBox(at).center.x
                drawLine(color, Offset(x, top), Offset(x, bottom), width)
            }
        }
    }
}
