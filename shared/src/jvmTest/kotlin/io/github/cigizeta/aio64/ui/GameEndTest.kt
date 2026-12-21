package io.github.cigizeta.aio64.ui

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.GameRef
import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.LiveGame
import io.github.cigizeta.aio64.chess.Pgn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GameEndTest {
    private fun played(result: String, termination: String) = gameEnd(
        GameTree(headers = mapOf("Result" to result, "Termination" to termination), ref = GameRef("lichess", "a")),
    )

    private fun pasted(pgn: String) = gameEnd(Pgn.read(pgn).single().tree)

    @Test
    fun aPlayedGameSaysHowItEnded() {
        assertEquals("1-0 · Black resigned", played("1-0", "resignation"))
        assertEquals("0-1 · White ran out of time", played("0-1", "time"))
        assertEquals("½-½ · Draw agreed", played("1/2-1/2", "agreement"))
        assertEquals("1-0", played("1-0", "other"))
    }

    @Test
    fun aPastedPgnIsShownAsWritten() {
        assertEquals("1-0 · alice won by resignation", pasted("[Result \"1-0\"]\n[Termination \"alice won by resignation\"]\n\n1. e4 1-0"))
        assertEquals("1-0 · Normal", pasted("[Result \"1-0\"]\n[Termination \"Normal\"]\n\n1. e4 1-0"))
        // Mate on the board, but the PGN does not say so.
        assertEquals("0-1", pasted("[Result \"0-1\"]\n\n1. f3 e5 2. g4 Qh4# 0-1"))
        assertNull(pasted("[Result \"*\"]\n\n1. f3 e5 2. g4 Qh4# *"))
    }

    @Test
    fun noResultOnNewBoardsAndLiveGames() {
        assertNull(gameEnd(GameTree()))
        assertNull(gameEnd(GameTree(headers = mapOf("Result" to "1-0"), live = LiveGame("abcdefgh", Color.WHITE))))
    }
}
