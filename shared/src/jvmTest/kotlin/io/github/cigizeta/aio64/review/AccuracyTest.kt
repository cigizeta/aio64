package io.github.cigizeta.aio64.review

import io.github.cigizeta.aio64.engine.Uci
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AccuracyTest {
    private fun assertNear(expected: Double, actual: Double?) = assertEquals(expected, actual!!, 0.0001)

    /** White's accuracy, 0 to 1, over [losses] (null: a forced move), Black's
     * moves in between all perfect. */
    private fun white(losses: List<Double?>): Double? {
        val text = losses.joinToString(" 0 ") { if (it == null) "-" else "${Math.round(it * 10_000)}" }
        return accuracies(text).first?.div(100)
    }

    private fun perfect(n: Int) = List(n) { 0.0 }

    @Test
    fun oneMove() {
        assertNear(1.0, accuracy(0.0))
        assertNear(0.6786, accuracy(0.05))
        assertNear(0.5, accuracy(0.1))
        assertNear(0.3077, accuracy(0.2))
        assertNear(0.1, accuracy(0.5))
        assertNear(0.0, accuracy(1.0))
    }

    @Test
    fun itFallsAsTheLossGrowsAndIsHalfAtHalfLoss() {
        assertTrue((0..100).map { accuracy(it / 100.0) }.zipWithNext().all { (a, b) -> b < a })
        for (half in listOf(0.1, 0.2, 0.25, 0.5)) assertNear(0.5, accuracy(half, half))
    }

    @Test
    fun aGameIsItsAverageMove() {
        assertNear(0.8125, white(perfect(19) + 0.5))
        assertNear(0.8125, white(perfect(10) + List(10) { 0.05 }))
        assertNear(0.6786, white(perfect(19) + 1.0))
        assertNear(0.9297, white(perfect(59) + 0.5))
    }

    @Test
    fun forcedMovesDoNotCount() {
        assertNear(0.8125, white(perfect(19) + 0.5 + List(10) { null }))
        assertNull(white(listOf(null, null)))
    }

    @Test
    fun eachSideHasItsOwn() {
        val (white, black) = accuracies("1000 0 1000 -")
        assertNear(50.0, white)
        assertNear(100.0, black)
        // Black to move first, from a custom position.
        val (white2, black2) = accuracies("1000 0", whiteFirst = false)
        assertNear(100.0, white2)
        assertNear(50.0, black2)
    }

    @Test
    fun noneWithoutLosses() {
        assertEquals(null to null, accuracies(null))
        assertEquals(null to null, accuracies(""))
    }

    @Test
    fun lossesComeFromTheReviewsNumbers() {
        // 0.70 before (+147), 0.45 for the opponent after (-35): 0.15 lost.
        fun input(best: Boolean, forced: Boolean = false, before: Int = 147, after: Int = -35) =
            ReviewInput(listOf(Worth(before), Worth(after)), listOf(best), listOf(forced), listOf(null), listOf(false))
        assertEquals(0.15, lossesOf(input(best = false)).toInt() / 10_000.0, 0.002)
        assertEquals("0", lossesOf(input(best = true)), "the engine's first choice")
        assertEquals("-", lossesOf(input(best = false, forced = true)))
        assertEquals("0", lossesOf(input(best = false, before = 0, after = -14)), "better than expected")
    }

    @Test
    fun theExpectedScoreIsSymmetric() {
        assertNear(0.5, Uci.expectedScore(0))
        for (cp in listOf(1, 35, 147, 1000)) assertEquals(1.0, Uci.expectedScore(cp) + Uci.expectedScore(-cp), 1e-9)
    }
}
