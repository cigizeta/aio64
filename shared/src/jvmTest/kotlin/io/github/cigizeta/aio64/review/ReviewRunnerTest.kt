package io.github.cigizeta.aio64.review

import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.engine.InfoLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReviewRunnerTest {
    private data class Call(val fen: String, val depth: Int, val searchmoves: List<String>?)

    /** Answers every search with [answer] (centipawns and PV for a FEN),
     * records the calls, and returns null from the [cancelAt]-th call on. */
    private class FakeEngine(
        private val cancelAt: Int = Int.MAX_VALUE,
        private val answer: (fen: String, searchmoves: List<String>?) -> Pair<Int, List<String>>,
    ) : ReviewEngine {
        val calls = mutableListOf<Call>()
        override val name = "Fake"

        override fun search(fen: String, depth: Int, searchmoves: List<String>?): InfoLine? {
            calls += Call(fen, depth, searchmoves)
            if (calls.size >= cancelAt) return null
            val (cp, pv) = answer(fen, searchmoves)
            return InfoLine(1, 20, cp, null, pv)
        }

        override fun cancel() {}
        override fun close() {}
    }

    private val start = Position.start()

    private val moves = listOf("e2e4", "e7e5")

    /** The engine finds the game's positions worth [scores] (each for its
     * side to move), and prefers the played move at the plies in [best];
     * anything else is even. */
    private fun scripted(moves: List<String>, scores: List<Int>, best: Set<Int>, cancelAt: Int = Int.MAX_VALUE): FakeEngine {
        val fens = mutableListOf(start)
        for (m in moves) fens += fens.last().play(fens.last().moveFromUci(m)!!)
        val index = fens.mapIndexed { i, p -> p.fen to i }.toMap()
        return FakeEngine(cancelAt) { fen, searchmoves ->
            val i = index.getValue(fen)
            when {
                searchmoves != null -> 0 to listOf(searchmoves.first())
                i in best -> scores[i] to listOf(moves[i])
                else -> scores[i] to emptyList()
            }
        }
    }

    /** White blunders, and Black finds the only reply that wins. */
    private fun punished(cancelAt: Int = Int.MAX_VALUE) = scripted(moves, listOf(0, 300, -300), best = setOf(1), cancelAt)

    @Test
    fun goodMovesInAQuietGameAreSearchedOnce() {
        val engine = scripted(moves, listOf(0, 0, 0), best = setOf(0, 1))
        assertEquals(ReviewResult("bb", "0 0"), review(start, moves, engine))
        assertEquals(3, engine.calls.size)
        assertTrue(engine.calls.all { it.depth == ReviewDepths.PASS1 && it.searchmoves == null })
    }

    @Test
    fun aMoveNearASymbolsCutoffIsSearchedAgain() {
        // From 0 to -40: a loss of 5.7, near ?!'s cutoff.
        val engine = scripted(moves.take(1), listOf(0, 40), best = emptySet())
        assertEquals("i", review(start, moves.take(1), engine)?.classes)
        val pass2 = engine.calls.drop(2)
        assertEquals(2, pass2.size, "the positions before and after the move")
        assertTrue(pass2.all { it.depth == ReviewDepths.PASS2 && it.searchmoves == null })
    }

    @Test
    fun theReplyToAnErrorThatChangesNoOutcomeIsSearchedOnce() {
        // White drops from +6 to +3, a loss of 12, and is still winning:
        // Black's reply can be neither great nor a miss.
        val engine = scripted(moves, listOf(600, -300, 300), best = setOf(1))
        assertEquals("mb", review(start, moves, engine)?.classes)
        assertEquals(3, engine.calls.size)
    }

    @Test
    fun theReplyToABlunderIsSearchedAgainWithItsSecondBest() {
        val engine = punished()
        assertEquals(ReviewResult("xG", "3490 0"), review(start, moves, engine))
        assertEquals(3, engine.calls.count { it.depth == ReviewDepths.PASS1 }, "every position once in pass 1")
        // The reply's position, its second best right after, and the
        // position it leads to; not the one before the clear blunder.
        val pass2 = engine.calls.drop(3)
        assertTrue(pass2.all { it.depth == ReviewDepths.PASS2 })
        assertEquals(listOf(false, true, false), pass2.map { it.searchmoves != null })
        assertEquals(pass2[0].fen, pass2[1].fen)
        assertFalse(pass2[1].searchmoves!!.contains("e7e5"))
        assertTrue(pass2.none { it.fen == start.fen })
    }

    @Test
    fun aCancelledReviewReturnsNothing() {
        val engine = FakeEngine(cancelAt = 2) { _, _ -> 0 to listOf("a2a3") }
        assertNull(review(start, moves, engine))
    }

    @Test
    fun aReviewCancelledAtASecondBestReturnsNothing() {
        // Three searches in pass 1, one in pass 2, then the second best.
        val engine = punished(cancelAt = 5)
        assertNull(review(start, moves, engine))
        assertEquals(5, engine.calls.size)
        assertTrue(engine.calls.last().searchmoves != null)
    }

    @Test
    fun aForcedMoveIsNeitherSearchedNorClassified() {
        // Black's king can only go to h7.
        val p = Position.fromFen("R6k/8/5K2/8/8/8/8/8 b - - 0 1")!!
        val engine = FakeEngine { _, _ -> 0 to listOf("a8a1") }
        assertEquals(ReviewResult("-", "-"), review(p, listOf("h8h7"), engine))
        assertTrue(engine.calls.none { it.fen == p.fen })
    }

    @Test
    fun aMatedPositionIsNotSearched() {
        val p = Position.fromFen("6k1/5ppp/8/8/8/8/8/R5K1 w - - 0 1")!!
        val mated = p.play(p.moveFromUci("a1a8")!!)
        val engine = FakeEngine { _, searchmoves ->
            if (searchmoves == null) 5_000 to listOf("a1a8") else 0 to listOf(searchmoves.first())
        }
        assertEquals(ReviewResult("b", "0"), review(p, listOf("a1a8"), engine))
        assertTrue(engine.calls.none { it.fen == mated.fen })
        // Decisive: pass 2 has nothing to add.
        assertEquals(1, engine.calls.size)
    }

    /** The engine, not knowing of the repetition, sees +3 before and after,
     * and would play the very move that draws. */
    @Test
    fun aWinThrownAwayByADrawByRuleIsABlunder() {
        val one = moves.take(1)
        fun engine() = scripted(one, listOf(300, -300), best = setOf(0))
        assertEquals(ReviewResult("b", "0"), review(start, one, engine()))

        val engine = engine()
        assertEquals(ReviewResult("x", "3490"), review(start, one, engine, drawnByRule = true))
        assertTrue(engine.calls.all { it.fen == start.fen }, "the drawn position is not searched")
    }

    @Test
    fun aDrawByRuleInAnEvenGameLosesNothing() {
        val one = moves.take(1)
        val engine = scripted(one, listOf(0, 0), best = setOf(0))
        assertEquals(ReviewResult("e", "0"), review(start, one, engine, drawnByRule = true))
    }

    @Test
    fun eachPassIsHalfOfTheReview() {
        assertEquals(0, ReviewProgress(1, 0, 66).percent)
        assertEquals(25, ReviewProgress(1, 33, 66).percent)
        assertEquals(50, ReviewProgress(1, 66, 66).percent)
        assertEquals(50, ReviewProgress(2, 0, 19).percent)
        assertEquals(100, ReviewProgress(2, 19, 19).percent)
    }

    @Test
    fun progressCountsUpToThePlan() {
        val seen = mutableListOf<ReviewProgress>()
        review(start, moves, punished()) { seen += it }
        assertEquals(listOf(1, 2), seen.map { it.pass }.distinct())
        // Every pass counts up to its own plan, and passes only go forward.
        for ((_, steps) in seen.groupBy { it.pass }) assertEquals(steps.last().planned, steps.last().done)
        assertTrue(seen.zipWithNext().all { (a, b) -> b.pass > a.pass || (b.pass == a.pass && b.done >= a.done) })
    }
}
