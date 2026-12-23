package io.github.cigizeta.aio64.review

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AccuracyTest {
    @Test
    fun eachSideCountsItsOwnMoves() {
        // White: best, good, mistake, excellent (3 of 4); Black: blunder, best, forced (1 of 2).
        val (white, black) = dummyAccuracy("bxgbm-e")
        assertEquals(75.0, white)
        assertEquals(50.0, black)
    }

    @Test
    fun forcedMovesDoNotCount() {
        val (white, black) = dummyAccuracy("b-b-")
        assertEquals(100.0, white)
        assertNull(black)
    }

    @Test
    fun blackFirstFromACustomPosition() {
        val (white, black) = dummyAccuracy("xb", whiteFirst = false)
        assertEquals(100.0, white)
        assertEquals(0.0, black)
    }
}
