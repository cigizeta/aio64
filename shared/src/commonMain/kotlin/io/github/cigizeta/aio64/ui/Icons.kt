package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp

/** A solid downward triangle, the selector's "opens a list" mark, in the
 * button's color. */
@Composable
internal fun DropTriangle() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(width = 14.dp, height = 9.dp)) {
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(0f, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width / 2, size.height)
            close()
        }
        drawPath(path, color)
    }
}

/** "Paste": a clipboard, an outlined board with a filled clip on top.
 * Same size, stroke and color as [GearIcon]. */
@Composable
internal fun PasteIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(16.dp)) {
        val w = size.width
        val stroke = 2.dp.toPx()
        drawRoundRect(
            color,
            Offset(w * 0.15f, w * 0.12f),
            Size(w * 0.7f, w * 0.83f),
            CornerRadius(w * 0.1f),
            style = Stroke(stroke),
        )
        drawRoundRect(color, Offset(w * 0.33f, 0f), Size(w * 0.34f, w * 0.24f), CornerRadius(w * 0.06f))
    }
}

/** "About": an "i" in a ring (a dot over a bar). Same size, stroke and
 * color as [GearIcon]. */
@Composable
internal fun InfoIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(16.dp)) {
        val w = size.width
        val stroke = 2.dp.toPx()
        drawCircle(color, radius = w / 2 - stroke / 2, center = Offset(w / 2, w / 2), style = Stroke(stroke))
        drawCircle(color, radius = stroke * 0.65f, center = Offset(w / 2, w * 0.3f))
        drawLine(color, Offset(w / 2, w * 0.47f), Offset(w / 2, w * 0.74f), stroke, StrokeCap.Round)
    }
}

/** "Game review": a light bulb (a ring for the glass, two short bars for
 * the base). Same size, stroke and color as [GearIcon]. */
@Composable
internal fun ReviewIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(16.dp)) {
        val w = size.width
        val stroke = 2.dp.toPx()
        drawCircle(color, radius = w * 0.3f, center = Offset(w / 2, w * 0.36f), style = Stroke(stroke))
        drawLine(color, Offset(w * 0.36f, w * 0.78f), Offset(w * 0.64f, w * 0.78f), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.4f, w * 0.95f), Offset(w * 0.6f, w * 0.95f), stroke, StrokeCap.Round)
    }
}

/** "Copy": two filled sheets, the front one (lower left) set off from the
 * back one (upper right) by a thin gap in the background color. Same size
 * and color as [GearIcon]. */
@Composable
internal fun CopyIcon() {
    val color = LocalContentColor.current
    val background = MaterialTheme.colorScheme.background
    Canvas(Modifier.size(16.dp)) {
        val w = size.width
        val sheet = Size(w * 0.62f, w * 0.72f)
        val corner = CornerRadius(w * 0.1f)
        val gap = 1.5.dp.toPx()
        val front = Offset(w * 0.05f, w * 0.23f)
        drawRoundRect(color, Offset(w * 0.33f, 0f), sheet, corner)
        drawRoundRect(
            background,
            Offset(front.x - gap, front.y - gap),
            Size(sheet.width + 2 * gap, sheet.height + 2 * gap),
            CornerRadius(corner.x + gap),
        )
        drawRoundRect(color, front, sheet, corner)
    }
}

/** A check mark: something was copied. */
@Composable
internal fun CheckIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(16.dp)) {
        val w = size.width
        val stroke = 2.dp.toPx()
        drawLine(color, Offset(w * 0.1f, w * 0.55f), Offset(w * 0.4f, w * 0.85f), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.4f, w * 0.85f), Offset(w * 0.9f, w * 0.2f), stroke, StrokeCap.Round)
    }
}

/** The settings gear: a ring with eight teeth and a hole in the middle,
 * in the button's color. */
@Composable
internal fun GearIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(16.dp)) {
        val stroke = 2.dp.toPx()
        val c = size.width / 2
        val ring = size.width * 0.3f
        drawCircle(color, radius = ring, center = Offset(c, c), style = Stroke(stroke))
        drawCircle(color, radius = size.width * 0.1f, center = Offset(c, c))
        repeat(8) { i ->
            rotate(i * 45f) {
                drawLine(
                    color,
                    Offset(c, c - ring),
                    Offset(c, c - size.width * 0.48f),
                    strokeWidth = stroke * 1.5f,
                    cap = StrokeCap.Butt,
                )
            }
        }
    }
}

/** A number in a filled circle (a badge), drawn rather than a Unicode
 * circled digit, which depends on the font. Ongoing's games on your turn,
 * in red as the bottom tab's badge: they are urgent, and one color says
 * it is one count (developer, 2026-12-22). */
@Composable
internal fun CircledCount(count: Int, modifier: Modifier = Modifier) {
    // A circle for one digit, a pill that widens for more.
    Box(
        modifier
            .height(20.dp)
            .widthIn(min = 20.dp)
            .background(MaterialTheme.colorScheme.error, CircleShape)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            count.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onError,
        )
    }
}

/** "Delete from here": a bin with a lid and handle, drawn like [GearIcon]
 * (same size, stroke and color). */
@Composable
internal fun TrashIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(16.dp)) {
        val w = size.width
        val stroke = 2.dp.toPx()
        // Lid and handle.
        drawLine(color, Offset(w * 0.08f, w * 0.22f), Offset(w * 0.92f, w * 0.22f), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.38f, w * 0.06f), Offset(w * 0.62f, w * 0.06f), stroke, StrokeCap.Round)
        // The bin, slightly narrower at the bottom.
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.2f, w * 0.32f)
            lineTo(w * 0.27f, w * 0.95f)
            lineTo(w * 0.73f, w * 0.95f)
            lineTo(w * 0.8f, w * 0.32f)
        }
        drawPath(path, color, style = Stroke(stroke, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}
