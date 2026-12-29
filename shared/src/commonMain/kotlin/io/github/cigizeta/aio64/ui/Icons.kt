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
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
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
internal fun InfoIcon(side: Dp = 16.dp) {
    val color = LocalContentColor.current
    Canvas(Modifier.size(side)) {
        val w = size.width
        val stroke = 2.dp.toPx()
        drawCircle(color, radius = w / 2 - stroke / 2, center = Offset(w / 2, w / 2), style = Stroke(stroke))
        drawCircle(color, radius = stroke * 0.65f, center = Offset(w / 2, w * 0.3f))
        drawLine(color, Offset(w / 2, w * 0.47f), Offset(w / 2, w * 0.74f), stroke, StrokeCap.Round)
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

/** A check mark: something was copied, or a game is marked as studied. */
@Composable
internal fun CheckIcon(modifier: Modifier = Modifier) {
    val color = LocalContentColor.current
    Canvas(modifier.size(16.dp)) {
        val w = size.width
        val stroke = 2.dp.toPx()
        drawLine(color, Offset(w * 0.1f, w * 0.55f), Offset(w * 0.4f, w * 0.85f), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.4f, w * 0.85f), Offset(w * 0.9f, w * 0.2f), stroke, StrokeCap.Round)
    }
}

/** The settings gear: a ring with eight teeth and a hole in the middle,
 * in the button's color; [side] wide and tall. */
@Composable
internal fun GearIcon(side: Dp = 16.dp) {
    val color = LocalContentColor.current
    Canvas(Modifier.size(side)) {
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

/** "Open on Lichess": a square with an arrow leaving it at the upper right.
 * On a grid of 16, same size, stroke and color as [PasteIcon]. */
@Composable
internal fun OpenIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(16.dp)) {
        val u = size.width / 16
        val stroke = 2.dp.toPx()
        // The square, open where the arrow leaves.
        val square = androidx.compose.ui.graphics.Path().apply {
            moveTo(u * 6.5f, u * 3)
            lineTo(u * 2, u * 3)
            lineTo(u * 2, u * 14)
            lineTo(u * 13, u * 14)
            lineTo(u * 13, u * 9.5f)
        }
        drawPath(square, color, style = Stroke(stroke, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        val tip = Offset(u * 14.5f, u * 1.5f)
        drawLine(color, Offset(u * 7.5f, u * 8.5f), tip, stroke, StrokeCap.Round)
        drawLine(color, tip, Offset(u * 10, u * 1.5f), stroke, StrokeCap.Round)
        drawLine(color, tip, Offset(u * 14.5f, u * 6), stroke, StrokeCap.Round)
    }
}

/** The Explorer's table of lines: a frame with a grid. On a grid of 16, same
 * size and color as [GearIcon], the lines inside thinner. */
@Composable
internal fun TableIcon(modifier: Modifier = Modifier) {
    val color = LocalContentColor.current
    Canvas(modifier.size(16.dp)) {
        val u = size.width / 16
        val thin = 1.4.dp.toPx()
        drawRoundRect(color, Offset(u, u * 2), Size(u * 14, u * 12), CornerRadius(u * 1.5f), style = Stroke(1.8.dp.toPx()))
        listOf(6f, 10f).forEach { drawLine(color, Offset(u, u * it), Offset(u * 15, u * it), thin) }
        listOf(5.7f, 10.3f).forEach { drawLine(color, Offset(u * it, u * 2), Offset(u * it, u * 14), thin) }
    }
}

/** The Explorer's list of moves: three rows, each a dot and a line. On a grid
 * of 16, same size, stroke and color as [GearIcon]. */
@Composable
internal fun ListIcon(modifier: Modifier = Modifier) {
    val color = LocalContentColor.current
    Canvas(modifier.size(16.dp)) {
        val u = size.width / 16
        val stroke = 2.dp.toPx()
        listOf(3f, 8f, 13f).forEach { y ->
            drawCircle(color, radius = stroke * 0.65f, center = Offset(u * 2, u * y))
            drawLine(color, Offset(u * 6, u * y), Offset(u * 14.5f, u * y), stroke, StrokeCap.Round)
        }
    }
}

/** The move sounds: a loudspeaker with two waves for [on], the same crossed
 * out for off, the bar set off by a gap. On a grid of 16, same size, stroke
 * and color as [PasteIcon]. */
@Composable
internal fun SoundIcon(on: Boolean) {
    val color = LocalContentColor.current
    Canvas(Modifier.size(16.dp)) {
        val u = size.width / 16
        fun shape(vararg points: Pair<Float, Float>) = androidx.compose.ui.graphics.Path().apply {
            points.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x * u, y * u) else lineTo(x * u, y * u) }
            close()
        }
        fun DrawScope.speaker() {
            drawPath(shape(0.8f to 5.6f, 3.8f to 5.6f, 7.8f to 2f, 7.8f to 14f, 3.8f to 10.4f, 0.8f to 10.4f), color)
            listOf(3f, 6.4f).forEach { r ->
                drawArc(
                    color, -50f, 100f, useCenter = false,
                    topLeft = Offset(u * (8 - r), u * (8 - r)),
                    size = Size(u * r * 2, u * r * 2),
                    style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }
        if (on) {
            speaker()
        } else {
            clipPath(shape(-1f to 2f, 2f to -1f, 17f to 14f, 14f to 17f), ClipOp.Difference) { speaker() }
            drawLine(color, Offset(u * 1.8f, u * 1.8f), Offset(u * 14.2f, u * 14.2f), 2.dp.toPx(), StrokeCap.Round)
        }
    }
}

/** "Clear analysis": an eraser, slanted, its rubbing end filled, and the
 * line it leaves; a bin was too violent (developer, 2026-12-25). On a grid
 * of 16, same size, stroke and color as [PasteIcon]. */
@Composable
internal fun EraserIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(16.dp)) {
        val u = size.width / 16
        val stroke = 2.dp.toPx()
        fun shape(vararg points: Pair<Float, Float>) = androidx.compose.ui.graphics.Path().apply {
            points.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x * u, y * u) else lineTo(x * u, y * u) }
            close()
        }
        val round = Stroke(stroke, join = androidx.compose.ui.graphics.StrokeJoin.Round)
        drawPath(shape(9.8f to 1.2f, 14f to 5.4f, 6.4f to 13f, 2.2f to 8.8f), color, style = round)
        // The rubbing end.
        drawPath(shape(5.4f to 5.6f, 9.6f to 9.8f, 6.4f to 13f, 2.2f to 8.8f), color)
        drawLine(color, Offset(u * 9.5f, u * 15), Offset(u * 15, u * 15), stroke, StrokeCap.Round)
    }
}

/** An account's removal: a bin with a lid and handle, drawn like [GearIcon]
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
