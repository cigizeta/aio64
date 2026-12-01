package io.github.cigizeta.aio64.ui.board

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import io.github.cigizeta.aio64.chess.Move
import io.github.cigizeta.aio64.chess.Piece
import io.github.cigizeta.aio64.chess.PieceType
import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.chess.Square
import kotlin.math.roundToInt

/** The board's square colors. */
data class BoardColors(val light: Color, val dark: Color) {
    companion object {
        /** Brown: every board where moves are tries (analysis trees, and a
         * live game's analysis mode). */
        val Analysis = BoardColors(Color(0xFFF0D9B5), Color(0xFFB58863))

        /** Blue: a live game's play mode, the only board whose moves are
         * real, so it never looks like any other. */
        val Play = BoardColors(Color(0xFFDEE3E6), Color(0xFF8CA2AD))
    }
}
private val HIGHLIGHT = Color(0x669BC700)
private val TARGET = Color(0x4D000000)

/**
 * A board showing [position]. One gesture serves both ways of moving, as
 * on Lichess and Chess.com: [onPress] when the pointer goes down on a
 * square, [onRelease] when it goes up (over a square, or null off the
 * board) with whether the piece was dragged. When [dragEnabled], a piece
 * of the side to move follows the pointer once it moves past the touch
 * slop. No material balance or captured pieces: the board shows the
 * position and nothing else.
 */
@Composable
fun Board(
    position: Position,
    flipped: Boolean,
    lastMove: Move?,
    selected: Int?,
    targets: Set<Int>,
    dragEnabled: Boolean,
    onPress: (Int) -> Unit,
    onRelease: (square: Int?, dragged: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    colors: BoardColors = BoardColors.Analysis,
) {
    BoxWithConstraints(modifier.aspectRatio(1f)) {
        val boardPx = constraints.maxWidth.toFloat()
        val squarePx = boardPx / 8
        val density = LocalDensity.current
        val squareDp = with(density) { squarePx.toDp() }

        // The gesture detectors outlive recompositions; read the latest callbacks.
        val press by rememberUpdatedState(onPress)
        val release by rememberUpdatedState(onRelease)
        val current by rememberUpdatedState(position)
        var dragFrom by remember { mutableStateOf<Int?>(null) }
        var dragAt by remember { mutableStateOf(Offset.Zero) }

        fun squareAt(offset: Offset): Int? {
            val col = (offset.x / squarePx).toInt()
            val row = (offset.y / squarePx).toInt()
            if (col !in 0..7 || row !in 0..7) return null
            return if (flipped) Square.of(7 - col, row) else Square.of(col, 7 - row)
        }

        val checkedKing = if (position.inCheck) {
            (0..63).firstOrNull { position[it] == Piece(position.sideToMove, PieceType.KING) }
        } else {
            null
        }

        // Press, move, release as one gesture: the press selects (so the
        // targets show at once), the release plays, keeps or deselects.
        val input = Modifier.pointerInput(flipped, squarePx, dragEnabled) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val start = squareAt(down.position) ?: return@awaitEachGesture
                val p = current
                val pickable = p[start]?.color == p.sideToMove
                press(start)
                var at = down.position
                var dragging = false
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        at = change.position
                        if (!dragging && dragEnabled && pickable &&
                            (at - down.position).getDistance() > viewConfiguration.touchSlop
                        ) {
                            dragging = true
                            dragFrom = start
                        }
                        if (dragging) {
                            change.consume()
                            dragAt = at
                        }
                    }
                    release(squareAt(at), dragging)
                } finally {
                    dragFrom = null
                }
            }
        }

        Column(Modifier.fillMaxSize().then(input)) {
            for (row in 0..7) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    for (col in 0..7) {
                        val square = if (flipped) Square.of(7 - col, row) else Square.of(col, 7 - row)
                        val light = (Square.file(square) + Square.rank(square)) % 2 == 1
                        val highlighted = square == selected || square == lastMove?.from || square == lastMove?.to
                        val piece = position[square]
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .background(if (light) colors.light else colors.dark)
                                .drawBehind {
                                    if (highlighted) drawRect(HIGHLIGHT)
                                    if (square == checkedKing) {
                                        drawRect(
                                            Brush.radialGradient(
                                                listOf(Color(0xFFFF0000), Color(0x00FF0000)),
                                                center = center,
                                                radius = size.minDimension * 0.6f,
                                            ),
                                        )
                                    }
                                },
                        ) {
                            if (piece != null && square != dragFrom) {
                                Image(
                                    rememberVectorPainter(pieceIcon(piece)),
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            if (square in targets) {
                                Box(
                                    Modifier.fillMaxSize().drawBehind {
                                        if (piece == null) {
                                            drawCircle(TARGET, radius = size.minDimension * 0.16f)
                                        } else {
                                            drawCircle(
                                                TARGET,
                                                radius = size.minDimension * 0.46f,
                                                style = Stroke(width = size.minDimension * 0.08f),
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        dragFrom?.let { from ->
            position[from]?.let { piece ->
                Image(
                    rememberVectorPainter(pieceIcon(piece)),
                    contentDescription = null,
                    modifier = Modifier
                        .size(squareDp)
                        .offset { IntOffset((dragAt.x - squarePx / 2).roundToInt(), (dragAt.y - squarePx / 2).roundToInt()) },
                )
            }
        }
    }
}
