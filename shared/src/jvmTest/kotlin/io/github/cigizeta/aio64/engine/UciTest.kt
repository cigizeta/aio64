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
    fun parsesWdlWhenSent() {
        val line = assertNotNull(
            Uci.parseInfo(
                "info depth 22 seldepth 30 multipv 1 score cp 41 wdl 87 905 8 nodes 1000000 nps 900000 hashfull 120 tbhits 0 time 1100 pv e2e4 e7e5",
            ),
        )
        assertEquals(Wdl(87, 905, 8), line.wdl)
        assertEquals(41, line.cp)
        assertEquals(listOf("e2e4", "e7e5"), line.pv)
        assertNull(assertNotNull(Uci.parseInfo("info depth 5 score cp 10 pv e2e4")).wdl)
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
    fun whiteExpectedOnEloScale() {
        val cp = InfoLine(1, 10, 0, null, listOf("e2e4"))
        assertEquals(0.5, Uci.whiteExpected(cp, Color.WHITE), 1e-9)
        // +400 cp: odds of 10 to 1, as a 400-point rating gap.
        assertEquals(10.0 / 11.0, Uci.whiteExpected(cp.copy(cp = 400), Color.WHITE), 1e-9)
        assertEquals(1.0 / 11.0, Uci.whiteExpected(cp.copy(cp = 400), Color.BLACK), 1e-9)
        assertEquals(0.640, Uci.whiteExpected(cp.copy(cp = 100), Color.WHITE), 1e-3)
        val mate = InfoLine(1, 10, null, 2, listOf("e2e4"))
        assertEquals(1.0, Uci.whiteExpected(mate, Color.WHITE))
        assertEquals(0.0, Uci.whiteExpected(mate, Color.BLACK))
        assertEquals(1.0, Uci.whiteExpected(mate.copy(mate = 0), Color.BLACK))
    }

    @Test
    fun whiteExpectedFromWdl() {
        val line = InfoLine(1, 10, 41, null, listOf("e2e4"), Wdl(87, 905, 8))
        // W + D/2 = 87 + 452.5 = 539.5 per mille, not Elo's 0.559 for 41 cp.
        assertEquals(0.5395, Uci.whiteExpected(line, Color.WHITE), 1e-9)
        // Black to move: the figures are Black's, so White gets L + D/2.
        assertEquals(0.4605, Uci.whiteExpected(line, Color.BLACK), 1e-9)
        val mate = InfoLine(1, 10, null, -2, listOf("e2e4"), Wdl(0, 0, 1000))
        assertEquals(1.0, Uci.whiteExpected(mate, Color.BLACK))
    }

    @Test
    fun whiteAheadDecidesBadgeColor() {
        val cp = InfoLine(1, 10, 42, null, listOf("e2e4"))
        assertEquals(true, Uci.whiteAhead(cp, Color.WHITE))
        assertEquals(false, Uci.whiteAhead(cp, Color.BLACK))
        assertEquals(true, Uci.whiteAhead(cp.copy(cp = 0), Color.WHITE))
        assertEquals(true, Uci.whiteAhead(cp.copy(cp = 0), Color.BLACK))
        assertEquals(false, Uci.whiteAhead(cp.copy(cp = -1), Color.WHITE))
        val mate = InfoLine(1, 10, null, 3, listOf("e2e4"))
        assertEquals(true, Uci.whiteAhead(mate, Color.WHITE))
        assertEquals(false, Uci.whiteAhead(mate, Color.BLACK))
        val mated = mate.copy(mate = 0)
        assertEquals(false, Uci.whiteAhead(mated, Color.WHITE))
        assertEquals(true, Uci.whiteAhead(mated, Color.BLACK))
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
