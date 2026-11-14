package io.github.cigizeta.mentes.ui.board

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import io.github.cigizeta.mentes.chess.Piece
import io.github.cigizeta.mentes.chess.PieceType
import io.github.cigizeta.mentes.chess.Color as Side

/*
 * The "cburnett" piece set by Colin M.L. Burnett, licensed GPLv2 or later,
 * as distributed by Lichess (lila, public/piece/cburnett). The SVG path data
 * is copied unchanged; only the styles inherited from SVG groups are written
 * out on each path. Circles are rewritten as two arcs.
 */

private val W = Color.White
private val B = Color.Black
private val G = Color(0xFFECECEC)

private class PiecePath(
    val d: String,
    val fill: Color?,
    val stroke: Color? = B,
    val cap: StrokeCap = StrokeCap.Round,
    val join: StrokeJoin = StrokeJoin.Round,
    val width: Float = 1.5f,
)

private fun vector(name: String, vararg paths: PiecePath): ImageVector =
    ImageVector.Builder(name, 45.dp, 45.dp, 45f, 45f).apply {
        for (p in paths) {
            addPath(
                pathData = addPathNodes(p.d),
                pathFillType = PathFillType.EvenOdd,
                fill = p.fill?.let { SolidColor(it) },
                stroke = p.stroke?.let { SolidColor(it) },
                strokeLineWidth = p.width,
                strokeLineCap = p.cap,
                strokeLineJoin = p.join,
            )
        }
    }.build()

private fun circle(cx: Float, cy: Float, r: Float) =
    "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"

private const val KING_CROSS_BODY =
    "M22.5 25s4.5-7.5 3-10.5c0 0-1-2.5-3-2.5s-3 2.5-3 2.5c-1.5 3 3 10.5 3 10.5"
private const val KING_BANDS = "M11.5 30c5.5-3 15.5-3 21 0m-21 3.5c5.5-3 15.5-3 21 0m-21 3.5c5.5-3 15.5-3 21 0"
private const val QUEEN_BASE =
    "M9 26c0 2 1.5 2 2.5 4 1 1.5 1 1 .5 3.5-1.5 1-1.5 2.5-1.5 2.5-1.5 1.5.5 2.5.5 2.5 6.5 1 16.5 1 23 0 0 0 1.5-1 0-2.5 0 0 .5-1.5-1-2.5-.5-2.5-.5-2 .5-3.5 1-2 2.5-2 2.5-4-8.5-1.5-18.5-1.5-27 0z"
private const val BISHOP_TOP = "M25 8a2.5 2.5 0 1 1-5 0 2.5 2.5 0 1 1 5 0z"
private const val BISHOP_CROSS = "M17.5 26h10M15 30h15m-7.5-14.5v5M20 18h5"
private const val KNIGHT_BODY = "M22 10c10.5 1 16.5 8 16 29H15c0-9 10-6.5 8-21"

private val whiteKing = vector(
    "wK",
    PiecePath("M22.5 11.63V6M20 8h5", null, join = StrokeJoin.Miter),
    PiecePath(KING_CROSS_BODY, W, cap = StrokeCap.Butt, join = StrokeJoin.Miter),
    PiecePath(
        "M11.5 37c5.5 3.5 15.5 3.5 21 0v-7s9-4.5 6-10.5c-4-6.5-13.5-3.5-16 4V27v-3.5c-3.5-7.5-13-10.5-16-4-3 6 5 10 5 10z",
        W,
    ),
    PiecePath(KING_BANDS, null),
)

private val whiteQueen = vector(
    "wQ",
    PiecePath(
        "M8 12a2 2 0 1 1-4 0 2 2 0 1 1 4 0m16.5-4.5a2 2 0 1 1-4 0 2 2 0 1 1 4 0M41 12a2 2 0 1 1-4 0 2 2 0 1 1 4 0M16 8.5a2 2 0 1 1-4 0 2 2 0 1 1 4 0M33 9a2 2 0 1 1-4 0 2 2 0 1 1 4 0",
        W,
    ),
    PiecePath(
        "M9 26c8.5-1.5 21-1.5 27 0l2-12-7 11V11l-5.5 13.5-3-15-3 15-5.5-14V25L7 14z",
        W,
        cap = StrokeCap.Butt,
    ),
    PiecePath(QUEEN_BASE, W, cap = StrokeCap.Butt),
    PiecePath("M11.5 30c3.5-1 18.5-1 22 0M12 33.5c6-1 15-1 21 0", null),
)

private val whiteRook = vector(
    "wR",
    PiecePath("M9 39h27v-3H9zm3-3v-4h21v4zm-1-22V9h4v2h5V9h5v2h5V9h4v5", W, cap = StrokeCap.Butt),
    PiecePath("m34 14-3 3H14l-3-3", W),
    PiecePath("M31 17v12.5H14V17", W, cap = StrokeCap.Butt, join = StrokeJoin.Miter),
    PiecePath("m31 29.5 1.5 2.5h-20l1.5-2.5", W),
    PiecePath("M11 14h23", null, join = StrokeJoin.Miter),
)

private val whiteBishop = vector(
    "wB",
    PiecePath(
        "M9 36c3.39-.97 10.11.43 13.5-2 3.39 2.43 10.11 1.03 13.5 2 0 0 1.65.54 3 2-.68.97-1.65.99-3 .5-3.39-.97-10.11.46-13.5-1-3.39 1.46-10.11.03-13.5 1-1.35.49-2.32.47-3-.5 1.35-1.94 3-2 3-2z",
        W,
        cap = StrokeCap.Butt,
    ),
    PiecePath(
        "M15 32c2.5 2.5 12.5 2.5 15 0 .5-1.5 0-2 0-2 0-2.5-2.5-4-2.5-4 5.5-1.5 6-11.5-5-15.5-11 4-10.5 14-5 15.5 0 0-2.5 1.5-2.5 4 0 0-.5.5 0 2z",
        W,
        cap = StrokeCap.Butt,
    ),
    PiecePath(BISHOP_TOP, W, cap = StrokeCap.Butt),
    PiecePath(BISHOP_CROSS, null, join = StrokeJoin.Miter),
)

private val whiteKnight = vector(
    "wN",
    PiecePath(KNIGHT_BODY, W),
    PiecePath(
        "M24 18c.38 2.91-5.55 7.37-8 9-3 2-2.82 4.34-5 4-1.042-.94 1.41-3.04 0-3-1 0 .19 1.23-1 2-1 0-4.003 1-4-4 0-2 6-12 6-12s1.89-1.9 2-3.5c-.73-.994-.5-2-.5-3 1-1 3 2.5 3 2.5h2s.78-1.992 2.5-3c1 0 1 3 1 3",
        W,
    ),
    PiecePath("M9.5 25.5a.5.5 0 1 1-1 0 .5.5 0 1 1 1 0m5.433-9.75a.5 1.5 30 1 1-.866-.5.5 1.5 30 1 1 .866.5", B),
)

private val whitePawn = vector(
    "wP",
    PiecePath(
        "M22.5 9c-2.21 0-4 1.79-4 4 0 .89.29 1.71.78 2.38C17.33 16.5 16 18.59 16 21c0 2.03.94 3.84 2.41 5.03-3 1.06-7.41 5.55-7.41 13.47h23c0-7.92-4.41-12.41-7.41-13.47 1.47-1.19 2.41-3 2.41-5.03 0-2.41-1.33-4.5-3.28-5.62.49-.67.78-1.49.78-2.38 0-2.21-1.79-4-4-4z",
        W,
        join = StrokeJoin.Miter,
    ),
)

private val blackKing = vector(
    "bK",
    PiecePath("M22.5 11.6V6", null, join = StrokeJoin.Miter),
    PiecePath(KING_CROSS_BODY, B, cap = StrokeCap.Butt, join = StrokeJoin.Miter),
    PiecePath(
        "M11.5 37a22.3 22.3 0 0 0 21 0v-7s9-4.5 6-10.5c-4-6.5-13.5-3.5-16 4V27v-3.5c-3.5-7.5-13-10.5-16-4-3 6 5 10 5 10z",
        B,
    ),
    PiecePath("M20 8h5", null, join = StrokeJoin.Miter),
    PiecePath(
        "M32 29.5s8.5-4 6-9.7C34.1 14 25 18 22.5 24.6v2.1-2.1C20 18 9.9 14 7 19.9c-2.5 5.6 4.8 9 4.8 9",
        null,
        stroke = G,
    ),
    PiecePath(KING_BANDS, null, stroke = G),
)

private val blackQueen = vector(
    "bQ",
    PiecePath(
        circle(6f, 12f, 2.75f) + circle(14f, 9f, 2.75f) + circle(22.5f, 8f, 2.75f) +
            circle(31f, 9f, 2.75f) + circle(39f, 12f, 2.75f),
        B,
        stroke = null,
    ),
    PiecePath(
        "M9 26c8.5-1.5 21-1.5 27 0l2.5-12.5L31 25l-.3-14.1-5.2 13.6-3-14.5-3 14.5-5.2-13.6L14 25 6.5 13.5z",
        B,
        cap = StrokeCap.Butt,
    ),
    PiecePath(QUEEN_BASE, B, cap = StrokeCap.Butt),
    PiecePath("M11 38.5a35 35 1 0 0 23 0", null, cap = StrokeCap.Butt),
    PiecePath(
        "M11 29a35 35 1 0 1 23 0m-21.5 2.5h20m-21 3a35 35 1 0 0 22 0m-23 3a35 35 1 0 0 24 0",
        null,
        stroke = G,
    ),
)

private val blackRook = vector(
    "bR",
    PiecePath("M9 39h27v-3H9zm3.5-7 1.5-2.5h17l1.5 2.5zm-.5 4v-4h21v4z", B, cap = StrokeCap.Butt),
    PiecePath("M14 29.5v-13h17v13z", B, cap = StrokeCap.Butt, join = StrokeJoin.Miter),
    PiecePath("M14 16.5 11 14h23l-3 2.5zM11 14V9h4v2h5V9h5v2h5V9h4v5z", B, cap = StrokeCap.Butt),
    PiecePath(
        "M12 35.5h21m-20-4h19m-18-2h17m-17-13h17M11 14h23",
        null,
        stroke = G,
        join = StrokeJoin.Miter,
        width = 1f,
    ),
)

private val blackBishop = vector(
    "bB",
    PiecePath(
        "M9 36c3.4-1 10.1.4 13.5-2 3.4 2.4 10.1 1 13.5 2 0 0 1.6.5 3 2-.7 1-1.6 1-3 .5-3.4-1-10.1.5-13.5-1-3.4 1.5-10.1 0-13.5 1-1.4.5-2.3.5-3-.5 1.4-2 3-2 3-2z",
        B,
        cap = StrokeCap.Butt,
    ),
    PiecePath(
        "M15 32c2.5 2.5 12.5 2.5 15 0 .5-1.5 0-2 0-2 0-2.5-2.5-4-2.5-4 5.5-1.5 6-11.5-5-15.5-11 4-10.5 14-5 15.5 0 0-2.5 1.5-2.5 4 0 0-.5.5 0 2z",
        B,
        cap = StrokeCap.Butt,
    ),
    PiecePath(BISHOP_TOP, B, cap = StrokeCap.Butt),
    PiecePath(BISHOP_CROSS, null, stroke = G, join = StrokeJoin.Miter),
)

private val blackKnight = vector(
    "bN",
    PiecePath(KNIGHT_BODY, B),
    PiecePath(
        "M24 18c.38 2.91-5.55 7.37-8 9-3 2-2.82 4.34-5 4-1.04-.94 1.41-3.04 0-3-1 0 .19 1.23-1 2-1 0-4 1-4-4 0-2 6-12 6-12s1.89-1.9 2-3.5c-.73-1-.5-2-.5-3 1-1 3 2.5 3 2.5h2s.78-2 2.5-3c1 0 1 3 1 3",
        B,
    ),
    PiecePath("M9.5 25.5a.5.5 0 1 1-1 0 .5.5 0 1 1 1 0m5.43-9.75a.5 1.5 30 1 1-.86-.5.5 1.5 30 1 1 .86.5", G, stroke = G),
    PiecePath(
        "m24.55 10.4-.45 1.45.5.15c3.15 1 5.65 2.49 7.9 6.75S35.75 29.06 35.25 39l-.05.5h2.25l.05-.5c.5-10.06-.88-16.85-3.25-21.34s-5.79-6.64-9.19-7.16z",
        G,
        stroke = null,
    ),
)

private val blackPawn = vector(
    "bP",
    PiecePath(
        "M22.5 9a4 4 0 0 0-3.22 6.38 6.48 6.48 0 0 0-.87 10.65c-3 1.06-7.41 5.55-7.41 13.47h23c0-7.92-4.41-12.41-7.41-13.47a6.46 6.46 0 0 0-.87-10.65A4.01 4.01 0 0 0 22.5 9z",
        B,
        join = StrokeJoin.Miter,
    ),
)

fun pieceIcon(piece: Piece): ImageVector {
    val white = piece.color == Side.WHITE
    return when (piece.type) {
        PieceType.KING -> if (white) whiteKing else blackKing
        PieceType.QUEEN -> if (white) whiteQueen else blackQueen
        PieceType.ROOK -> if (white) whiteRook else blackRook
        PieceType.BISHOP -> if (white) whiteBishop else blackBishop
        PieceType.KNIGHT -> if (white) whiteKnight else blackKnight
        PieceType.PAWN -> if (white) whitePawn else blackPawn
    }
}
