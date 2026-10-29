package io.github.cigizeta.mentes.ui.board

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import io.github.cigizeta.mentes.chess.Move
import io.github.cigizeta.mentes.chess.Piece
import io.github.cigizeta.mentes.chess.PieceType
import io.github.cigizeta.mentes.chess.Position
import io.github.cigizeta.mentes.chess.Square
import kotlin.math.roundToInt

private val LIGHT = Color(0xFFF0D9B5)
private val DARK = Color(0xFFB58863)
private val HIGHLIGHT = Color(0x669BC700)
private val TARGET = Color(0x4D000000)

/**
 * A board showing [position]. Squares are reported through [onTap] and,
 * when [dragEnabled], [onDrag]. No material balance or captured pieces:
 * the board shows the position and nothing else.
 */
@Composable
fun Board(
    position: Position,
    flipped: Boolean,
    lastMove: Move?,
    selected: Int?,
    targets: Set<Int>,
    dragEnabled: Boolean,
    onTap: (Int) -> Unit,
    onDrag: (from: Int, to: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.aspectRatio(1f)) {
        val boardPx = constraints.maxWidth.toFloat()
        val squarePx = boardPx / 8
        val density = LocalDensity.current
        val squareDp = with(density) { squarePx.toDp() }

        // The gesture detectors outlive recompositions; read the latest callbacks.
        val tap by rememberUpdatedState(onTap)
        val drag by rememberUpdatedState(onDrag)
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

        var input = Modifier.pointerInput(flipped, squarePx) {
            detectTapGestures { offset -> squareAt(offset)?.let(tap) }
        }
        if (dragEnabled) {
            input = input.pointerInput(flipped, squarePx, position) {
                detectDragGestures(
                    onDragStart = { offset ->
                        val from = squareAt(offset)
                        if (from != null && position[from]?.color == position.sideToMove) {
                            dragFrom = from
                            dragAt = offset
                        }
                    },
                    onDrag = { change, amount ->
                        if (dragFrom != null) {
                            change.consume()
                            dragAt += amount
                        }
                    },
                    onDragEnd = {
                        val from = dragFrom
                        val to = squareAt(dragAt)
                        dragFrom = null
                        if (from != null && to != null && to != from) drag(from, to)
                    },
                    onDragCancel = { dragFrom = null },
                )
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
                                .background(if (light) LIGHT else DARK)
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
