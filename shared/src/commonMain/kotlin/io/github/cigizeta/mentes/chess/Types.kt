package io.github.cigizeta.mentes.chess

enum class Color {
    WHITE, BLACK;

    val opposite: Color get() = if (this == WHITE) BLACK else WHITE
}

enum class PieceType(val letter: Char) {
    PAWN('p'), KNIGHT('n'), BISHOP('b'), ROOK('r'), QUEEN('q'), KING('k');

    companion object {
        fun fromLetter(c: Char): PieceType? = entries.firstOrNull { it.letter == c.lowercaseChar() }
    }
}

data class Piece(val color: Color, val type: PieceType) {
    /** FEN letter: uppercase for white. */
    val fenChar: Char get() = if (color == Color.WHITE) type.letter.uppercaseChar() else type.letter
}

/** Squares are 0..63, a1 = 0, b1 = 1, ..., h8 = 63. */
object Square {
    fun of(file: Int, rank: Int): Int = rank * 8 + file
    fun file(square: Int): Int = square % 8
    fun rank(square: Int): Int = square / 8
    fun name(square: Int): String = "${'a' + file(square)}${rank(square) + 1}"

    fun parse(name: String): Int? {
        if (name.length != 2) return null
        val file = name[0] - 'a'
        val rank = name[1] - '1'
        return if (file in 0..7 && rank in 0..7) of(file, rank) else null
    }
}

data class Move(val from: Int, val to: Int, val promotion: PieceType? = null) {
    val uci: String get() = Square.name(from) + Square.name(to) + (promotion?.letter ?: "")

    companion object {
        fun parseUci(uci: String): Move? {
            if (uci.length !in 4..5) return null
            val from = Square.parse(uci.substring(0, 2)) ?: return null
            val to = Square.parse(uci.substring(2, 4)) ?: return null
            val promotion = if (uci.length == 5) PieceType.fromLetter(uci[4]) ?: return null else null
            return Move(from, to, promotion)
        }
    }
}

enum class Status { PLAYING, CHECK, CHECKMATE, STALEMATE, FIFTY_MOVES, INSUFFICIENT_MATERIAL }
