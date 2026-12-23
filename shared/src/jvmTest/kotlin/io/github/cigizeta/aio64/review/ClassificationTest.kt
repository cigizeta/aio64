package io.github.cigizeta.aio64.review

import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.engine.Wdl
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ClassificationTest {
    private val even = Wdl(100, 800, 100) // expected 50, balanced

    /** One game's numbers: positions from each side to move's view; per-ply
     * lists default to "not best, not forced, no second, no sacrifice". */
    private fun input(
        vararg positions: Wdl,
        best: Set<Int> = emptySet(),
        forced: Set<Int> = emptySet(),
        second: Map<Int, Wdl> = emptyMap(),
        sacrifice: Set<Int> = emptySet(),
    ): ReviewInput {
        val plies = positions.size - 1
        return ReviewInput(
            positions = positions.toList(),
            playedBest = List(plies) { it in best },
            forced = List(plies) { it in forced },
            second = List(plies) { second[it] },
            sacrifice = List(plies) { it in sacrifice },
        )
    }

    @Test
    fun wdlFlipsScoresAndBands() {
        val w = Wdl(600, 300, 100)
        assertEquals(Wdl(100, 300, 600), w.flip())
        assertEquals(75.0, w.expected)
        assertEquals(Band.WINNING, w.band)
        assertEquals(Band.LOSING, w.flip().band)
        assertEquals(Band.BALANCED, even.band)
        // D is no part of the band: a likely draw is balanced.
        assertEquals(Band.BALANCED, Wdl(450, 550, 0).band)
    }

    @Test
    fun lossClassesFollowTheCutoffs() {
        // After ply 0 the opponent (to move) has the second position; the
        // mover's expected score is 100 minus the opponent's.
        fun one(opponent: Wdl) = classify(input(even, opponent))
        assertEquals("e", one(Wdl(110, 800, 90))) // loss 1
        assertEquals("g", one(Wdl(130, 800, 70))) // loss 3
        assertEquals("i", one(Wdl(170, 800, 30))) // loss 7
        assertEquals("m", one(Wdl(240, 760, 0))) // loss 12
        assertEquals("x", one(Wdl(400, 600, 0))) // loss 20
    }

    @Test
    fun bestIsTheEnginesChoiceWhateverTheNumbers() {
        assertEquals("b", classify(input(even, Wdl(130, 800, 70), best = setOf(0))))
    }

    @Test
    fun aForcedMoveHasNoClass() {
        assertEquals("-", classify(input(even, Wdl(400, 600, 0), forced = setOf(0))))
    }

    @Test
    fun theOnlyPunishmentOfABlunderIsGreat() {
        // Ply 0 blunders (50 down to 10); ply 1 finds the only winning reply.
        val game = input(
            even,
            Wdl(800, 200, 0),
            Wdl(0, 200, 800),
            best = setOf(1),
            second = mapOf(1 to even),
        )
        assertEquals("xG", classify(game))
    }

    @Test
    fun aPunishmentWithAlternativesIsOnlyBest() {
        val game = input(
            even,
            Wdl(800, 200, 0),
            Wdl(0, 200, 800),
            best = setOf(1),
            second = mapOf(1 to Wdl(700, 300, 0)),
        )
        assertEquals("xb", classify(game))
    }

    @Test
    fun anEvenRecaptureIsNotGreat() {
        // The band never changed across the two plies.
        val game = input(even, even, even, best = setOf(0, 1), second = mapOf(1 to Wdl(0, 200, 800)))
        assertEquals("bb", classify(game))
    }

    @Test
    fun lettingTheBlunderGoIsAMissOverTheLossClass() {
        // The reply could win (90) but leaves the game balanced (50): a loss
        // of 40, shown as a miss.
        val game = input(even, Wdl(800, 200, 0), even)
        assertEquals("xs", classify(game))
    }

    @Test
    fun aSoundSacrificeThatWasNeededIsBrilliant() {
        val game = input(even, even, best = setOf(0), second = mapOf(0 to even), sacrifice = setOf(0))
        assertEquals("B", classify(game))
    }

    @Test
    fun noBrilliantWhenWinningAnywayOrLosingAfter() {
        val anyway = input(even, even, best = setOf(0), second = mapOf(0 to Wdl(700, 300, 0)), sacrifice = setOf(0))
        assertEquals("b", classify(anyway))
        val losing = input(
            Wdl(100, 300, 600),
            Wdl(600, 300, 100),
            best = setOf(0),
            second = mapOf(0 to Wdl(0, 300, 700)),
            sacrifice = setOf(0),
        )
        assertEquals("b", classify(losing))
    }

    @Test
    fun brilliantWinsOverGreat() {
        val game = input(
            even,
            Wdl(800, 200, 0),
            Wdl(0, 200, 800),
            best = setOf(1),
            second = mapOf(1 to even),
            sacrifice = setOf(1),
        )
        assertEquals("xB", classify(game))
    }

    @Test
    fun codesRoundTrip() {
        for (c in MoveClass.entries) assertEquals(c, MoveClass.of(c.code))
        assertEquals(null, MoveClass.of(MoveClass.FORCED))
    }

    @Test
    fun nearCutoffUsesTheMargin() {
        assertTrue(ReviewRules.nearCutoff(4.0))
        assertTrue(ReviewRules.nearCutoff(0.5))
        assertFalse(ReviewRules.nearCutoff(7.5))
        assertFalse(ReviewRules.nearCutoff(12.5))
        assertFalse(ReviewRules.nearCutoff(40.0))
    }

    @Test
    fun aQueenGivenForAPawnIsASacrifice() {
        // Qxe5+ dxe5: the queen is gone for a pawn.
        val p = Position.fromFen("4k3/8/3p4/4p3/8/8/8/4QK2 w - - 0 1")!!
        assertTrue(isSacrifice(p, "e1e5", listOf("d6e5")))
    }

    @Test
    fun aFreePawnIsNoSacrifice() {
        val p = Position.fromFen("4k3/8/8/4p3/8/8/8/4QK2 w - - 0 1")!!
        assertFalse(isSacrifice(p, "e1e5", listOf("e8d7")))
    }
}
