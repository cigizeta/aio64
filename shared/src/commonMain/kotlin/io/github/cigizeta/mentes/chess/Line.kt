package io.github.cigizeta.mentes.chess

/**
 * A game line: a starting position and the moves played from it, as the
 * Lichess stream sends them (UCI). positions[0] is the start; positions[i]
 * is after move i.
 */
class Line(val positions: List<Position>, val moves: List<Move>, val sans: List<String>) {
    val last: Position get() = positions.last()

    fun play(move: Move): Line {
        val position = last
        return Line(positions + position.play(move), moves + move, sans + position.san(move))
    }

    companion object {
        /** Null when the FEN is malformed or a move is illegal. */
        fun fromUci(initialFen: String?, uciMoves: List<String>): Line? {
            var line = Line(listOf(Position.fromFen(initialFen ?: START_FEN) ?: return null), emptyList(), emptyList())
            for (uci in uciMoves) {
                val move = line.last.moveFromUci(uci) ?: return null
                line = line.play(move)
            }
            return line
        }
    }
}
