package io.github.cigizeta.aio64.review

import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.engine.InfoLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ClassificationTest {
    private val even = Worth.EVEN

    /** One game's numbers: positions from each side to move's view; per-ply
     * lists default to "not best, not forced, no second, no sacrifice". */
    private fun input(
        vararg positions: Worth,
        best: Set<Int> = emptySet(),
        forced: Set<Int> = emptySet(),
        second: Map<Int, Worth> = emptyMap(),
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
    fun worthFlipsScoresAndBands() {
        val w = Worth(400)
        assertEquals(Worth(-400), w.flip())
        // Elo's 400 points: odds of 10 to 1.
        assertEquals(1000.0 / 11.0, w.expected, 1e-9)
        assertEquals(50.0, even.expected, 1e-9)
        assertEquals(Band.WINNING, w.band)
        assertEquals(Band.LOSING, w.flip().band)
        assertEquals(Band.BALANCED, even.band)
        // The band begins at a whole pawn.
        assertEquals(Band.WINNING, Worth(100).band)
        assertEquals(Band.BALANCED, Worth(99).band)
        assertEquals(Band.LOSING, Worth(-100).band)
    }

    @Test
    fun aMateIsWorthMoreThanAnyScore() {
        fun mate(n: Int) = Worth.of(InfoLine(1, 20, null, n, listOf("e2e4")))
        assertEquals(Worth.WON, mate(3))
        assertEquals(Worth.LOST, mate(-3))
        assertEquals(Worth.LOST, mate(0))
        assertEquals(Worth.LOST, mate(3).flip())
        assertEquals(100.0, mate(3).expected)
        assertEquals(0.0, mate(-3).expected)
        assertEquals(Worth(-35), Worth.of(InfoLine(1, 20, -35, null, listOf("e2e4"))))
    }

    @Test
    fun aPositionIsDecisiveFromAboutEightPawns() {
        assertFalse(ReviewRules.isDecisive(Worth(750)))
        assertTrue(ReviewRules.isDecisive(Worth(850)))
        assertTrue(ReviewRules.isDecisive(Worth(-850)))
        assertTrue(ReviewRules.isDecisive(Worth.LOST))
    }

    @Test
    fun lossClassesFollowTheCutoffs() {
        // After ply 0 the opponent (to move) has the second position; the
        // mover's expected score is 100 minus the opponent's.
        fun one(opponent: Int) = classify(input(even, Worth(opponent)))
        assertEquals("e", one(5)) // loss 0.7
        assertEquals("g", one(20)) // loss 2.9
        assertEquals("i", one(50)) // loss 7.1
        assertEquals("m", one(90)) // loss 12.7
        assertEquals("x", one(150)) // loss 20.3
    }

    @Test
    fun anErrorCountsLessTheMoreIsWon() {
        // Three pawns given away: from +6 a mistake, from +12 nothing.
        assertEquals("m", classify(input(Worth(600), Worth(-300))))
        assertEquals("e", classify(input(Worth(1200), Worth(-900))))
    }

    @Test
    fun bestIsTheEnginesChoiceWhateverTheNumbers() {
        assertEquals("b", classify(input(even, Worth(20), best = setOf(0))))
    }

    @Test
    fun aForcedMoveHasNoClass() {
        assertEquals("-", classify(input(even, Worth(150), forced = setOf(0))))
    }

    @Test
    fun theOnlyPunishmentOfABlunderIsGreat() {
        // Ply 0 blunders (50 down to 15); ply 1 finds the only winning reply.
        val game = input(
            even,
            Worth(300),
            Worth(-300),
            best = setOf(1),
            second = mapOf(1 to even),
        )
        assertEquals("xG", classify(game))
    }

    @Test
    fun aPunishmentWithAlternativesIsOnlyBest() {
        val game = input(
            even,
            Worth(300),
            Worth(-300),
            best = setOf(1),
            second = mapOf(1 to Worth(200)),
        )
        assertEquals("xb", classify(game))
    }

    @Test
    fun anEvenRecaptureIsNotGreat() {
        // The band never changed across the two plies.
        val game = input(even, even, even, best = setOf(0, 1), second = mapOf(1 to Worth(-300)))
        assertEquals("bb", classify(game))
    }

    @Test
    fun lettingTheBlunderGoIsAMissOverTheLossClass() {
        // The reply could win (85) but leaves the game balanced (50): a loss
        // of 35, shown as a miss.
        val game = input(even, Worth(300), even)
        assertEquals("xs", classify(game))
    }

    @Test
    fun aSoundSacrificeThatWasNeededIsBrilliant() {
        val game = input(even, even, best = setOf(0), second = mapOf(0 to even), sacrifice = setOf(0))
        assertEquals("B", classify(game))
    }

    @Test
    fun noBrilliantWhenWinningAnywayOrLosingAfter() {
        val anyway = input(even, even, best = setOf(0), second = mapOf(0 to Worth(200)), sacrifice = setOf(0))
        assertEquals("b", classify(anyway))
        val losing = input(
            Worth(-200),
            Worth(200),
            best = setOf(0),
            second = mapOf(0 to Worth(-300)),
            sacrifice = setOf(0),
        )
        assertEquals("b", classify(losing))
    }

    @Test
    fun brilliantWinsOverGreat() {
        val game = input(
            even,
            Worth(300),
            Worth(-300),
            best = setOf(1),
            second = mapOf(1 to even),
            sacrifice = setOf(1),
        )
        assertEquals("xB", classify(game))
    }

    /** Fails when a rule changes: raise [ReviewRules.VERSION], so that the
     * reviews made before can be made again, then write the new values here.
     * A change in the logic alone is not seen. */
    @Test
    fun theRulesOfThisVersion() {
        assertEquals(2, ReviewRules.VERSION)
        assertEquals(
            listOf(2.0, 5.0, 10.0, 15.0, 1.0, 99.0, 1.0),
            with(ReviewRules) { listOf(EXCELLENT, GOOD, INACCURACY, MISTAKE, MARGIN, DECISIVE_HIGH, DECISIVE_LOW) },
        )
        assertEquals(listOf(100, 6, 3), with(ReviewRules) { listOf(BAND_CP, SACRIFICE_PLIES, SACRIFICE_PAWNS) })
        assertEquals(listOf(16, 20), listOf(ReviewDepths.PASS1, ReviewDepths.PASS2))
    }

    @Test
    fun codesRoundTrip() {
        for (c in MoveClass.entries) assertEquals(c, MoveClass.of(c.code))
        assertEquals(null, MoveClass.of(MoveClass.FORCED))
    }

    @Test
    fun nearCutoffUsesTheMargin() {
        assertTrue(ReviewRules.nearCutoff(4.0))
        assertTrue(ReviewRules.nearCutoff(15.5))
        assertFalse(ReviewRules.nearCutoff(3.5))
        assertFalse(ReviewRules.nearCutoff(16.5))
        // Between excellent and good, no symbol is at stake.
        assertFalse(ReviewRules.nearCutoff(0.0))
        assertFalse(ReviewRules.nearCutoff(2.5))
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
