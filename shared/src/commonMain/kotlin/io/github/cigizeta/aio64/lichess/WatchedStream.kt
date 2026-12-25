package io.github.cigizeta.aio64.lichess

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.Move
import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.chess.START_FEN

/** Both clocks in seconds, as they were after a move; null when unknown. */
data class GameClocks(val white: Int?, val black: Int?) {
    /** With [side]'s clock run down by [seconds], to zero at most. */
    fun runDown(side: Color, seconds: Int): GameClocks {
        fun Int?.less() = this?.let { (it - seconds).coerceAtLeast(0) }
        return if (side == Color.WHITE) copy(white = white.less()) else copy(black = black.less())
    }
}

/** How a game ended: Lichess's [status] ("mate", "resign", "draw"...), and
 * no [winner] in a draw. */
data class GameEnding(val status: String, val winner: Color?)

/** One line of a watched game's stream (`/api/stream/game/{id}`). */
sealed interface WatchedLine {
    /** The game described: the first line, and the last one, which alone
     * has an [ending]. [event] is the PGN header: "Rated blitz game". */
    data class Game(val players: GamePlayers, val event: String, val ending: GameEnding?) : WatchedLine

    /** A position reached: the start, without [lastMove], or after a move. */
    data class Step(val fen: String, val lastMove: String?, val clocks: GameClocks) : WatchedLine
}

/** A watched game as far as its stream has told it. */
data class WatchedState(
    val gameId: String,
    val players: GamePlayers? = null,
    val event: String? = null,
    /** In UCI, from the standard start. */
    val moves: List<String> = emptyList(),
    /** At the start, then after each of [moves]. */
    val clocks: List<GameClocks> = emptyList(),
    /** Null while the game runs. */
    val ending: GameEnding? = null,
) {
    /** Both players are known to be bots ([TvGame.betweenBots]). */
    val betweenBots: Boolean get() = players != null && players.betweenBots
}

/** Puts one stream's lines together. A stream starts with the whole game so
 * far, so each one opened gets a reader of its own. */
internal class WatchedReader(gameId: String) {
    var state = WatchedState(gameId)
        private set

    private var position = checkNotNull(Position.fromFen(START_FEN))

    /** Takes [line]; false when it tells nothing new. A move that does not
     * fit the game (the server may drop some for a slow reader) is a
     * [LichessException]: only a new stream has them all. */
    fun read(line: String): Boolean {
        when (val told = LichessPlay.watchedLine(line)) {
            null -> return false
            is WatchedLine.Game -> state = state.copy(
                players = told.players,
                event = told.event,
                // In the first description it would end the game without its
                // moves. In a later one it holds even without a position: a
                // game aborted before any move may never have one.
                ending = told.ending.takeIf { state.players != null || state.clocks.isNotEmpty() },
            )
            is WatchedLine.Step -> return step(told)
        }
        return true
    }

    private fun step(told: WatchedLine.Step): Boolean {
        if (told.lastMove == null) {
            // The start: nothing to learn from it once moves are known.
            if (state.moves.isNotEmpty()) return false
            state = state.copy(clocks = listOf(told.clocks))
            return true
        }
        // The same move again: played just as the stream was opened.
        if (state.moves.isNotEmpty() && sameBoard(position, told.fen)) return false
        val move = move(told.lastMove, told.fen) ?: throw LichessException("The game's moves are out of step.")
        position = position.play(move)
        state = state.copy(
            moves = state.moves + move.uci,
            clocks = state.clocks.ifEmpty { listOf(told.clocks) } + told.clocks,
        )
        return true
    }

    /** The legal move written [uci] that leads to [fen]. A promotion written
     * without its piece is told by the position. */
    private fun move(uci: String, fen: String): Move? {
        val promotions = if (uci.length == 4) position.legalMoves.filter { it.promotion != null && it.uci.startsWith(uci) } else emptyList()
        return (listOfNotNull(position.moveFromUci(uci)) + promotions).firstOrNull { sameBoard(position.play(it), fen) }
    }

    /** The same pieces on the same squares, the same side to move. */
    private fun sameBoard(position: Position, fen: String) =
        position.fen.split(' ').take(2) == fen.split(' ').take(2)
}
