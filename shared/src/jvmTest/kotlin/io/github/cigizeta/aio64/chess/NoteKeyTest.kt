package io.github.cigizeta.aio64.chess

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/** A note's position: its key and FEN say what makes positions equal. */
class NoteKeyTest {
    private fun after(vararg uci: String): Position =
        uci.fold(Position.fromFen(START_FEN)!!) { p, m -> p.play(p.moveFromUci(m)!!) }

    @Test
    fun transpositionsAreOnePosition() {
        val a = after("g1f3", "g8f6", "b1c3", "b8c6")
        val b = after("b1c3", "b8c6", "g1f3", "g8f6")
        assertEquals(a.zobrist, b.zobrist)
        assertEquals(a.noteFen, b.noteFen)
    }

    @Test
    fun theClocksDoNotMatter() {
        val a = Position.fromFen("4k3/8/8/8/8/8/8/4K2R w K - 0 1")!!
        val b = Position.fromFen("4k3/8/8/8/8/8/8/4K2R w K - 37 80")!!
        assertEquals(a.noteFen, b.noteFen)
        assertEquals("4k3/8/8/8/8/8/8/4K2R w K -", a.noteFen)
    }

    @Test
    fun anEnPassantSquareNoPawnCanTakeIsDropped() {
        // 1. e4: nothing can take on e3.
        val e4 = after("e2e4")
        assertEquals("rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq -", e4.noteFen)
    }

    @Test
    fun anEnPassantSquareAPawnCanTakeIsKept() {
        val ready = after("e2e4", "a7a6", "e4e5", "d7d5")
        assertEquals("d6", ready.noteFen.split(' ')[3])
        // The same placement with no capture possible is another position.
        val other = Position.fromFen(ready.noteFen.replace(" d6", " -") + " 0 1")!!
        assertNotEquals(ready.zobrist, other.zobrist)
    }

    @Test
    fun aPinnedPawnCannotTake() {
        // After ...d5, the e5 pawn could take on d6 but is pinned to its king
        // by the rook on e8: no legal capture, so no en passant square.
        val pinned = Position.fromFen("4r1k1/3p4/8/4P3/8/8/8/4K3 b - - 0 1")!!
        val after = pinned.play(pinned.moveFromUci("d7d5")!!)
        assertEquals("-", after.noteFen.split(' ')[3])
    }
}
