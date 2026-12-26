# The two pawns icon

Archived (2026-12-24): dropped from the app, kept here so that it can come
back. It was the playing board's symbol, in its title row, beside "vs
opponent (rating)". The title now says "Your turn" or "Waiting for your
opponent", and needs no symbol.

Two pawns, white (outlined) then black (filled): you against an opponent.
Not one pawn, nor a knight: those read as other sites' logos (developer).

It was in PortraitScreen.kt, as it stands below. Used as
`PortraitTitle(topBar, title, icon = { PlayingIcon() })`.

```kotlin
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

@Composable
private fun PlayingIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val w = size.width
        // Each pawn is 10 units wide on a 16-unit grid: a stocky shape, a
        // big head, readable at this size.
        val s = w * 0.044f
        val oy = w * 0.19f - 0.9f * s
        // White first, as in a game's heading. Its outline is drawn half
        // outside the shape, so the shape shrinks by the stroke: both pawns
        // then take the same room, standing on the same line.
        val stroke = w * 0.06f
        val ws = s - stroke / 10
        val wy = oy + 15 * s - stroke / 2 - 15 * ws
        val white = pawnPath(w * 0.04f + stroke / 2 - 3 * ws, wy, ws)
        drawPath(white, color, style = Stroke(stroke, join = StrokeJoin.Round))
        drawPath(pawnPath(w * 0.52f - 3 * s, oy, s), color)
    }
}

/** A stocky pawn on a 16-unit grid (x 3 to 13, y 0.9 to 15), scaled by [s]
 * from ([ox], [oy]): head, collar, curved body and base as one outline. */
private fun pawnPath(ox: Float, oy: Float, s: Float): Path {
    fun x(u: Float) = ox + u * s
    fun y(u: Float) = oy + u * s
    val head = Path().apply { addOval(Rect(Offset(x(8f), y(3.9f)), 3 * s)) }
    val collar = Path().apply {
        addRoundRect(RoundRect(x(5f), y(6.4f), x(11f), y(7.8f), CornerRadius(0.5f * s)))
    }
    val body = Path().apply {
        moveTo(x(6.3f), y(7f))
        lineTo(x(9.7f), y(7f))
        cubicTo(x(9.9f), y(9.8f), x(11f), y(11.3f), x(12.5f), y(12.8f))
        lineTo(x(3.5f), y(12.8f))
        cubicTo(x(5f), y(11.3f), x(6.1f), y(9.8f), x(6.3f), y(7f))
        close()
    }
    val base = Path().apply {
        addRoundRect(RoundRect(x(3f), y(12.5f), x(13f), y(15f), CornerRadius(0.6f * s)))
    }
    return listOf(collar, body, base).fold(head) { acc, p -> Path.combine(PathOperation.Union, acc, p) }
}
```
