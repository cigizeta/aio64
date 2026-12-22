package io.github.cigizeta.aio64.ui

import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.Trees
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PortraitPlaceTest {
    private fun state() = AnalysisState(Trees(GameTree()))

    @Test
    fun theAppOpensOnFinished() {
        val state = state()
        assertEquals(PortraitPlace(HomeTab.Finished, board = false), state.place)
        assertTrue(state.finishedShown)
        // On a bottom tab, Back is the system's.
        assertFalse(state.portraitBack())
    }

    @Test
    fun backFromTheBoardGoesToItsTab() {
        val state = state()
        state.restorePlace(PortraitPlace(HomeTab.Finished, board = true))
        assertFalse(state.finishedShown)
        assertTrue(state.portraitBack())
        assertEquals(PortraitPlace(HomeTab.Finished, board = false), state.place)
        assertFalse(state.portraitBack())
    }

    @Test
    fun switchingTabsKeepsTheirScroll() {
        val state = state()
        state.scrolled(HomeTab.Finished, ListScroll(25, 7))
        state.showTab(HomeTab.Ongoing)
        state.scrolled(HomeTab.Ongoing, ListScroll(2, 0))
        state.showTab(HomeTab.More)
        state.showTab(HomeTab.Finished)
        assertEquals(ListScroll(25, 7), state.place.finishedScroll)
        assertEquals(ListScroll(2, 0), state.place.ongoingScroll)
        assertEquals(HomeTab.Finished, state.place.tab)
    }

    @Test
    fun aRestoredPlaceIsShown() {
        val state = state()
        val saved = PortraitPlace(HomeTab.Ongoing, board = false, ongoingScroll = ListScroll(5, 3))
        state.restorePlace(saved)
        assertTrue(state.ongoingShown)
        assertEquals(saved, state.place)
    }
}
