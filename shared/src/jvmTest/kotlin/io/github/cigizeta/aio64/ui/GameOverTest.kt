package io.github.cigizeta.aio64.ui

import io.github.cigizeta.aio64.chess.Position
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What stands for the engine's line where there are no legal moves. */
class GameOverTest {
    private fun over(fen: String) = gameOver(Position.fromFen(fen)!!)

    @Test
    fun aMateIsTheWinners() {
        assertEquals(
            GameOver("#", 0f, "Checkmate: Black wins."),
            over("rnb1kbnr/pppp1ppp/4p3/8/5PPq/8/PPPPP2P/RNBQKBNR w KQkq - 1 3"),
        )
        assertEquals(GameOver("#", 1f, "Checkmate: White wins."), over("R5k1/5ppp/8/8/8/8/8/6K1 b - - 0 1"))
    }

    @Test
    fun aStalemateIsEven() {
        assertEquals(GameOver("0.00", 0.5f, "Stalemate: draw."), over("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1"))
    }

    @Test
    fun withLegalMovesItIsNotOver() {
        assertNull(gameOver(Position.start()))
        // In check only.
        assertNull(over("R5k1/5pp1/8/8/8/8/8/6K1 b - - 0 1"))
    }
}
