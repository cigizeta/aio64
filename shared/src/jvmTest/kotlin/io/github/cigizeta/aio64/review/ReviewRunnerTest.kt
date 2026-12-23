package io.github.cigizeta.aio64.review

import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.engine.InfoLine
import io.github.cigizeta.aio64.engine.Wdl
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReviewRunnerTest {
    private data class Call(val fen: String, val nodes: Long, val searchmoves: List<String>?)

    /** Answers every search with [answer] (WDL and PV for a FEN), records
     * the calls, and returns null from the [cancelAt]-th call on. */
    private class FakeEngine(
        private val cancelAt: Int = Int.MAX_VALUE,
        private val answer: (fen: String, searchmoves: List<String>?) -> Pair<Wdl, List<String>>,
    ) : ReviewEngine {
        val calls = mutableListOf<Call>()
        override val name = "Fake"

        override fun search(fen: String, nodes: Long, searchmoves: List<String>?): InfoLine? {
            calls += Call(fen, nodes, searchmoves)
            if (calls.size >= cancelAt) return null
            val (wdl, pv) = answer(fen, searchmoves)
            return InfoLine(1, 20, 0, null, pv, wdl)
        }

        override fun cancel() {}
        override fun close() {}
    }

    private val even = Wdl(100, 800, 100)
    private val start = Position.start()

    /** The engine always prefers the move the game played next. */
    private fun followsTheGame(moves: List<String>): FakeEngine {
        val fens = mutableListOf(start)
        for (m in moves) fens += fens.last().play(fens.last().moveFromUci(m)!!)
        val next = fens.dropLast(1).mapIndexed { i, p -> p.fen to moves[i] }.toMap()
        return FakeEngine { fen, searchmoves ->
            val best = if (searchmoves == null) next[fen] else searchmoves.first()
            even to listOfNotNull(best)
        }
    }

    @Test
    fun theGamesOwnMovesAreBestAndTheirAlternativesAreSearched() {
        val moves = listOf("e2e4", "e7e5")
        val engine = followsTheGame(moves)
        assertEquals("bb", review(start, moves, ReviewLevel.FAST, engine))

        val pass1 = engine.calls.filter { it.nodes == ReviewLevel.FAST.n1 }
        assertEquals(3, pass1.size, "every position once in pass 1")
        val seconds = engine.calls.filter { it.searchmoves != null }
        assertEquals(2, seconds.size, "a second best for each best move")
        assertFalse(seconds[0].searchmoves!!.contains("e2e4"))
        assertTrue(seconds.all { it.nodes == ReviewLevel.FAST.n2 })
        // Best moves are at stake (great, brilliant): pass 2 looks again.
        assertTrue(engine.calls.count { it.nodes == ReviewLevel.FAST.n2 && it.searchmoves == null } > 0)
    }

    @Test
    fun aCancelledReviewReturnsNothing() {
        val moves = listOf("e2e4", "e7e5")
        val engine = FakeEngine(cancelAt = 2) { _, _ -> even to listOf("a2a3") }
        assertNull(review(start, moves, ReviewLevel.STANDARD, engine))
    }

    @Test
    fun aForcedMoveIsNeitherSearchedNorClassified() {
        // Black's king can only go to h7.
        val p = Position.fromFen("R6k/8/5K2/8/8/8/8/8 b - - 0 1")!!
        val engine = FakeEngine { _, _ -> even to listOf("a8a1") }
        assertEquals("-", review(p, listOf("h8h7"), ReviewLevel.FAST, engine))
        assertTrue(engine.calls.none { it.fen == p.fen })
    }

    @Test
    fun aMatedPositionIsNotSearched() {
        val p = Position.fromFen("6k1/5ppp/8/8/8/8/8/R5K1 w - - 0 1")!!
        val mated = p.play(p.moveFromUci("a1a8")!!)
        val engine = FakeEngine { _, searchmoves ->
            if (searchmoves == null) Wdl.WON to listOf("a1a8") else even to listOf(searchmoves.first())
        }
        val classes = review(p, listOf("a1a8"), ReviewLevel.FAST, engine)
        assertEquals("b", classes)
        assertTrue(engine.calls.none { it.fen == mated.fen })
    }

    @Test
    fun progressCountsUpToThePlan() {
        val moves = listOf("e2e4", "e7e5")
        val seen = mutableListOf<ReviewProgress>()
        review(start, moves, ReviewLevel.FAST, followsTheGame(moves)) { seen += it }
        assertEquals(1, seen.first().pass)
        // Every pass counts up to its own plan, and passes only go forward.
        for ((_, steps) in seen.groupBy { it.pass }) assertEquals(steps.last().planned, steps.last().done)
        assertTrue(seen.zipWithNext().all { (a, b) -> b.pass > a.pass || (b.pass == a.pass && b.done >= a.done) })
    }
}
