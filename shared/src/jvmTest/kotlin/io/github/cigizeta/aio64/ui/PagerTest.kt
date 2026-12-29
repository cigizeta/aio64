package io.github.cigizeta.aio64.ui

import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.Trees
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.Site
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PagerTest {
    /** As shown: pages from 1. */
    private fun shown(page: Int, pages: Int) = pagerSlots(page, pages).joinToString(" ") { "${it + 1}" }

    @Test
    fun aPageMoreOnlyWhenTheLastIsFull() {
        assertEquals(listOf(1, 1, 1, 2, 2, 3), listOf(0, 1, 20, 21, 40, 41).map(::pageCount))
    }

    @Test
    fun fewPagesAreAllShown() {
        assertEquals("1", shown(0, 1))
        assertEquals("1 2", shown(1, 2))
    }

    @Test
    fun threePagesAroundTheCurrentOneOnly() {
        assertEquals("1 2 3", shown(0, 234))
        assertEquals("1 2 3", shown(1, 234))
        assertEquals("2 3 4", shown(2, 234))
        assertEquals("49 50 51", shown(49, 234))
        assertEquals("232 233 234", shown(233, 234))
    }

    @Test
    fun choosingAnAccountGoesToPageOne() {
        val state = AnalysisState(Trees(GameTree()))
        state.finishedPage = 5
        state.finishedAnchor = "Lichess/abc"
        val alice = Account(Site.Lichess, "Alice")
        state.filterFinished(alice)
        assertEquals(alice, state.finishedAccount)
        assertEquals(0, state.finishedPage)
        assertNull(state.finishedAnchor)
        // The same account again changes nothing.
        state.finishedPage = 2
        state.filterFinished(alice)
        assertEquals(2, state.finishedPage)
        state.filterFinished(null)
        assertNull(state.finishedAccount)
        assertEquals(0, state.finishedPage)
    }
}
