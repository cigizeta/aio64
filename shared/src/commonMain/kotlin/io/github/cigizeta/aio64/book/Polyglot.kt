package io.github.cigizeta.aio64.book

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.Move
import io.github.cigizeta.aio64.chess.Piece
import io.github.cigizeta.aio64.chess.PieceType
import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.chess.Square
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The Polyglot opening book format, as its specification says
 * (http://hgm.nubati.net/book_format.html): the position's key, the move's
 * 16 bits, and the file's bytes.
 */
object Polyglot {
    const val ENTRY_SIZE = 16
    private const val MAX_WEIGHT = 0xFFFF

    /**
     * The position's key: one random number per piece on its square, one per
     * castling right, one for the en passant file, one when White is to move.
     *
     * The en passant file counts only when a pawn of the side to move stands
     * beside the pawn that just made the double step, pinned or not. Not
     * after every double step (a common mistake, whose books miss those
     * positions), and not only when the capture is legal, as
     * [Position.zobrist] does: that key cannot serve here.
     */
    fun key(position: Position): Long {
        var key = 0L
        for (square in 0..63) {
            val piece = position[square] ?: continue
            // Black pawn 0, white pawn 1, black knight 2, ... white king 11.
            val kind = 2 * piece.type.ordinal + if (piece.color == Color.WHITE) 1 else 0
            key = key xor POLYGLOT_RANDOM[64 * kind + square]
        }
        for (right in 0..3) {
            if (position.castling and (1 shl right) != 0) key = key xor POLYGLOT_RANDOM[768 + right]
        }
        enPassantFile(position)?.let { key = key xor POLYGLOT_RANDOM[772 + it] }
        if (position.sideToMove == Color.WHITE) key = key xor POLYGLOT_RANDOM[780]
        return key
    }

    private fun enPassantFile(position: Position): Int? {
        val passed = position.epSquare
        if (passed < 0) return null
        val pawn = Piece(position.sideToMove, PieceType.PAWN)
        val rank = Square.rank(passed) + if (position.sideToMove == Color.WHITE) -1 else 1
        val file = Square.file(passed)
        val beside = (file > 0 && position[Square.of(file - 1, rank)] == pawn) ||
            (file < 7 && position[Square.of(file + 1, rank)] == pawn)
        return file.takeIf { beside }
    }

    /**
     * A legal [move] of [position] in 16 bits: to (6), from (6), promotion
     * (3: 0 none, 1 knight, 2 bishop, 3 rook, 4 queen). Castling is the king
     * onto its own rook: e1h1, e1a1, e8h8, e8a8.
     */
    fun encodeMove(position: Position, move: Move): Int {
        val castles = position[move.from]?.type == PieceType.KING && abs(move.to - move.from) == 2
        val to = when {
            !castles -> move.to
            move.to > move.from -> move.from + 3
            else -> move.from - 4
        }
        // Knight to queen are 1 to 4 in the enum's order too.
        return to or (move.from shl 6) or ((move.promotion?.ordinal ?: 0) shl 12)
    }

    /** One position's [games] per move as weights: the counts themselves, or,
     * when the largest exceeds 16 bits, all scaled by one factor; never 0,
     * which readers take as "never play". */
    fun weights(games: List<Int>): List<Int> {
        val largest = games.maxOrNull() ?: return emptyList()
        if (largest <= MAX_WEIGHT) return games
        val factor = MAX_WEIGHT.toDouble() / largest
        return games.map { (it * factor).roundToInt().coerceAtLeast(1) }
    }

    /** The book's bytes, big-endian: key (8), move (2), weight (2), learn (4,
     * zero). [moves] must be in [BOOK_ORDER]. */
    fun write(moves: List<MoveCounts>): ByteArray {
        val out = ByteArray(bookSize(0, moves.size, ENTRY_SIZE))
        var pos = 0
        fun put(value: Long, bytes: Int) {
            for (i in bytes - 1 downTo 0) out[pos++] = (value shr (8 * i)).toByte()
        }
        var i = 0
        while (i < moves.size) {
            var end = i
            while (end < moves.size && moves[end].key == moves[i].key) end++
            val position = moves.subList(i, end)
            for ((move, weight) in position.zip(weights(position.map { it.games }))) {
                put(move.key, 8)
                put(move.move.toLong(), 2)
                put(weight.toLong(), 2)
                put(0, 4)
            }
            i = end
        }
        return out
    }
}
