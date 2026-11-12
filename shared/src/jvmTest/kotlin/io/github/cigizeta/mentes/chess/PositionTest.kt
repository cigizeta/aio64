package io.github.cigizeta.mentes.chess

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class PositionTest {
    private fun perft(position: Position, depth: Int): Long =
        if (depth == 0) 1 else position.legalMoves.sumOf { perft(position.play(it), depth - 1) }

    private fun assertPerft(fen: String, vararg expected: Long) {
        val position = assertNotNull(Position.fromFen(fen))
        expected.forEachIndexed { i, nodes -> assertEquals(nodes, perft(position, i + 1), "$fen depth ${i + 1}") }
    }

    // Published reference counts (Chess Programming Wiki, "Perft Results").

    @Test
    fun perftStart() = assertPerft(START_FEN, 20, 400, 8902, 197281)

    @Test
    fun perftKiwipete() =
        assertPerft("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1", 48, 2039, 97862)

    @Test
    fun perftPosition3() = assertPerft("8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1", 14, 191, 2812, 43238)

    @Test
    fun perftPosition4() =
        assertPerft("r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1", 6, 264, 9467)

    @Test
    fun perftPosition5() = assertPerft("rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8", 44, 1486, 62379)

    @Test
    fun fenRoundTrips() {
        listOf(
            START_FEN,
            "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1",
            "rnbqkbnr/ppp1p1pp/8/3pPp2/8/8/PPPP1PPP/RNBQKBNR w KQkq f6 0 3",
            "8/8/8/8/8/8/8/K6k b - - 42 77",
        ).forEach { assertEquals(it, Position.fromFen(it)!!.fen) }
    }

    private fun sanOf(fen: String, uci: String): String {
        val position = Position.fromFen(fen)!!
        return position.san(assertNotNull(position.moveFromUci(uci), uci))
    }

    @Test
    fun sanBasics() {
        assertEquals("e4", sanOf(START_FEN, "e2e4"))
        assertEquals("Nf3", sanOf(START_FEN, "g1f3"))
        // Castling, also written as king takes rook.
        val castle = "r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"
        assertEquals("O-O", sanOf(castle, "e1g1"))
        assertEquals("O-O-O", sanOf(castle, "e1c1"))
        assertEquals("O-O", sanOf(castle, "e1h1"))
    }

    @Test
    fun sanCapturesAndPromotion() {
        assertEquals("exd5", sanOf("rnbqkbnr/ppp1pppp/8/3p4/4P3/8/PPPP1PPP/RNBQKBNR w KQkq d6 0 2", "e4d5"))
        assertEquals("exf6", sanOf("rnbqkbnr/ppp1p1pp/8/3pPp2/8/8/PPPP1PPP/RNBQKBNR w KQkq f6 0 3", "e5f6"))
        assertEquals("b8=Q+", sanOf("4k3/1P6/8/8/8/8/8/4K3 w - - 0 1", "b7b8q"))
        assertEquals("b8=N", sanOf("4k3/1P6/8/8/8/8/8/4K3 w - - 0 1", "b7b8n"))
        assertEquals("axb8=R+", sanOf("1n2k3/P7/8/8/8/8/8/4K3 w - - 0 1", "a7b8r"))
    }

    @Test
    fun sanDisambiguation() {
        // Knights on b1 and f1 can both reach d2: file decides.
        assertEquals("Nbd2", sanOf("4k3/8/8/8/8/8/8/1N2KN2 w - - 0 1", "b1d2"))
        // Rooks on a1 and a5 can both reach a3: rank decides.
        assertEquals("R1a3", sanOf("4k3/8/8/R7/8/8/8/R3K3 w - - 0 1", "a1a3"))
        // Queens on a1, a3 and c1 all reach b2: a1 needs file and rank.
        assertEquals("Qa1b2", sanOf("4k3/8/8/8/8/Q7/8/Q1Q1K3 w - - 0 1", "a1b2"))
    }

    @Test
    fun sanMateAndStatus() {
        // Fool's mate.
        val tree = assertNotNull(GameTree.fromUci(null, listOf("f2f3", "e7e5", "g2g4", "d8h4")))
        assertEquals(listOf("f3", "e5", "g4", "Qh4#"), tree.end.path().map { it.san })
        assertEquals(Status.CHECKMATE, tree.end.position.status)
        assertEquals(Status.STALEMATE, Position.fromFen("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")!!.status)
        assertEquals(Status.INSUFFICIENT_MATERIAL, Position.fromFen("8/8/8/4k3/8/8/2B5/4K3 w - - 0 1")!!.status)
    }

    @Test
    fun illegalMovesAreRefused() {
        assertEquals(null, Position.start().moveFromUci("e2e5"))
        // Castling through an attacked square.
        assertEquals(null, Position.fromFen("4kr2/8/8/8/8/8/8/4K2R w K - 0 1")!!.moveFromUci("e1g1"))
        assertEquals(null, GameTree.fromUci(null, listOf("e2e4", "e2e4")))
    }
}
