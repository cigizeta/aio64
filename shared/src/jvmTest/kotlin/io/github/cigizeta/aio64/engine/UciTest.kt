package io.github.cigizeta.aio64.engine

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.Position
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class UciTest {
    @Test
    fun parsesCpLine() {
        val line = assertNotNull(
            Uci.parseInfo(
                "info depth 20 seldepth 28 multipv 2 score cp -35 nodes 123456 nps 1000000 hashfull 50 tbhits 0 time 120 pv e7e5 g1f3 b8c6",
            ),
        )
        assertEquals(InfoLine(2, 20, -35, null, listOf("e7e5", "g1f3", "b8c6")), line)
    }

    @Test
    fun parsesMateAndDefaultsMultipv() {
        val line = assertNotNull(Uci.parseInfo("info depth 5 score mate -2 pv h7h8"))
        assertEquals(1, line.multipv)
        assertEquals(-2, line.mate)
    }

    @Test
    fun skipsBoundsStringsAndPvLess() {
        assertNull(Uci.parseInfo("info depth 18 multipv 1 score cp 20 lowerbound nodes 1 pv e2e4"))
        assertNull(Uci.parseInfo("info depth 18 multipv 1 score cp 20 upperbound pv e2e4"))
        assertNull(Uci.parseInfo("info string NNUE evaluation using nn.nnue"))
        assertNull(Uci.parseInfo("info depth 3 currmove e2e4 currmovenumber 1"))
        assertNull(Uci.parseInfo("bestmove e2e4"))
    }

    @Test
    fun scoresFromWhitesSide() {
        val cp = InfoLine(1, 10, 42, null, listOf("e2e4"))
        assertEquals("+0.42", Uci.whiteScore(cp, Color.WHITE))
        assertEquals("-0.42", Uci.whiteScore(cp, Color.BLACK))
        assertEquals("0.00", Uci.whiteScore(cp.copy(cp = 0), Color.BLACK))
        assertEquals("-1.05", Uci.whiteScore(cp.copy(cp = -105), Color.WHITE))
        val mate = InfoLine(1, 10, null, 3, listOf("e2e4"))
        assertEquals("#3", Uci.whiteScore(mate, Color.WHITE))
        assertEquals("#-3", Uci.whiteScore(mate, Color.BLACK))
    }

    @Test
    fun goCommand() {
        assertEquals("go depth 30", Uci.goCommand(30))
        assertEquals("go infinite", Uci.goCommand(null))
    }

    @Test
    fun pvToNumberedSan() {
        val start = Position.start()
        assertEquals("1. e4 e5 2. Nf3", Uci.pvSan(start, listOf("e2e4", "e7e5", "g1f3")))
        val black = start.play(start.moveFromUci("e2e4")!!)
        assertEquals("1... c5 2. Nf3", Uci.pvSan(black, listOf("c7c5", "g1f3")))
        assertEquals("1... c5", Uci.pvSan(black, listOf("c7c5", "g1f3"), maxPlies = 1))
        // Stops at an illegal move.
        assertEquals("1. e4", Uci.pvSan(start, listOf("e2e4", "e2e4")))
    }
}
