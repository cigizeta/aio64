package io.github.cigizeta.aio64.book

import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.chess.START_FEN
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class PolyglotTest {
    private fun position(fen: String) = Position.fromFen(fen)!!
    private fun key(fen: String) = Polyglot.key(position(fen))

    /** The positions the specification publishes with their keys. */
    private val published = listOf(
        START_FEN to 0x463b96181691fc9cuL,
        "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1" to 0x823c9b50fd114196uL,
        "rnbqkbnr/ppp1pppp/8/3p4/4P3/8/PPPP1PPP/RNBQKBNR w KQkq d6 0 2" to 0x0756b94461c50fb0uL,
        "rnbqkbnr/ppp1pppp/8/3pP3/8/8/PPPP1PPP/RNBQKBNR b KQkq - 0 2" to 0x662fafb965db29d4uL,
        "rnbqkbnr/ppp1p1pp/8/3pPp2/8/8/PPPP1PPP/RNBQKBNR w KQkq f6 0 3" to 0x22a48b5a8e47ff78uL,
        "rnbqkbnr/ppp1p1pp/8/3pPp2/8/8/PPPPKPPP/RNBQ1BNR b kq - 0 3" to 0x652a607ca3f242c1uL,
        "rnbq1bnr/ppp1pkpp/8/3pPp2/8/8/PPPPKPPP/RNBQ1BNR w - - 0 4" to 0x00fdd303c946bdd9uL,
        "rnbqkbnr/p1pppppp/8/8/PpP4P/8/1P1PPPP1/RNBQKBNR b KQkq c3 0 3" to 0x3c8123ea7b067637uL,
        "rnbqkbnr/p1pppppp/8/8/P6P/R1p5/1P1PPPP1/1NBQKBNR b Kkq - 0 4" to 0x5c3f9b829b279560uL,
    )

    @Test
    fun theSpecificationsPositionsHaveTheirPublishedKeys() {
        assertEquals(781, POLYGLOT_RANDOM.size)
        for ((fen, key) in published) assertEquals(key, key(fen).toULong(), fen)
    }

    /** The same keys reached by playing, not from a FEN. */
    @Test
    fun playedMovesGiveTheSameKeys() {
        var p = Position.start()
        for (uci in listOf("e2e4", "d7d5", "e4e5", "f7f5", "e1e2", "e8f7")) p = p.play(p.moveFromUci(uci)!!)
        assertEquals(0x00fdd303c946bdd9uL, Polyglot.key(p).toULong())
    }

    @Test
    fun enPassantCountsOnlyWhenAPawnStandsBesideThePushedOne() {
        // Nothing beside e4: the square in the FEN does not matter.
        assertEquals(
            key("rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1"),
            key("rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1"),
        )
        // Two files away is not beside.
        assertEquals(key("4k3/8/8/3p1P2/8/8/8/4K3 w - - 0 2"), key("4k3/8/8/3p1P2/8/8/8/4K3 w - d6 0 2"))
        // h4 is the square before a5 by number, but not beside it.
        assertEquals(key("4k3/8/8/p7/7P/8/8/4K3 w - - 0 2"), key("4k3/8/8/p7/7P/8/8/4K3 w - a6 0 2"))
        // Beside, but pinned along the rank: it counts all the same.
        assertNotEquals(key("4k3/8/8/r2pP2K/8/8/8/8 w - - 0 2"), key("4k3/8/8/r2pP2K/8/8/8/8 w - d6 0 2"))
    }

    @Test
    fun movesAreEncodedAsTheSpecificationSays() {
        fun encoded(fen: String, uci: String): String {
            val p = position(fen)
            val bits = Polyglot.encodeMove(p, p.moveFromUci(uci)!!)
            fun name(square: Int) = "${'a' + square % 8}${square / 8 + 1}"
            return name((bits shr 6) and 63) + name(bits and 63) + (bits shr 12)
        }
        val castling = "r3k2r/8/8/8/8/8/8/R3K2R"
        assertEquals("e2e40", encoded(START_FEN, "e2e4"))
        assertEquals("e1h10", encoded("$castling w KQkq - 0 1", "e1g1"))
        assertEquals("e1a10", encoded("$castling w KQkq - 0 1", "e1c1"))
        assertEquals("e8h80", encoded("$castling b KQkq - 0 1", "e8g8"))
        assertEquals("e8a80", encoded("$castling b KQkq - 0 1", "e8c8"))
        // A king's ordinary step is not castling.
        assertEquals("e1f10", encoded("$castling w KQkq - 0 1", "e1f1"))
        val promotion = "4k3/P7/8/8/8/8/8/4K3 w - - 0 1"
        assertEquals(listOf("a7a81", "a7a82", "a7a83", "a7a84"), listOf("n", "b", "r", "q").map { encoded(promotion, "a7a8$it") })
    }

    @Test
    fun largeCountsAreScaledTogetherAndNeverReachZero() {
        assertEquals(listOf(65535, 3, 1), Polyglot.weights(listOf(65535, 3, 1)))
        assertEquals(listOf(65535, 32768, 1), Polyglot.weights(listOf(262140, 131070, 1)))
    }

    @Test
    fun entriesAre16BytesBigEndianSortedByUnsignedKey() {
        fun counts(key: Long, move: Int, games: Int) = MoveCounts(key, move, games, 0, 0, 0, 0, 0)
        val moves = listOf(counts(-1, 1, 9), counts(2, 7, 3), counts(2, 5, 300)).sortedWith(BOOK_ORDER)
        assertContentEquals(
            byteArrayOf(
                0, 0, 0, 0, 0, 0, 0, 2, 0, 5, 1, 44, 0, 0, 0, 0,
                0, 0, 0, 0, 0, 0, 0, 2, 0, 7, 0, 3, 0, 0, 0, 0,
                -1, -1, -1, -1, -1, -1, -1, -1, 0, 1, 0, 9, 0, 0, 0, 0,
            ),
            Polyglot.write(moves),
        )
    }
}
