package io.github.cigizeta.aio64.chess

import io.github.cigizeta.aio64.ui.AnalysisState
import io.github.cigizeta.aio64.ui.HomeTab
import io.github.cigizeta.aio64.ui.PortraitPlace
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class OneBoardTest {
    private fun played(id: String) = GameTree.fromUci(null, listOf("e2e4", "e7e5"), emptyMap(), GameRef("lichess", id))!!
    private fun live(id: String) = GameTree.fromUci(null, emptyList(), emptyMap(), GameRef("lichess", id), LiveGame(id, Color.WHITE))!!

    @Test
    fun openAloneReplacesEveryAnalysisAndKeepsTheLiveGame() {
        val live = live("l")
        val trees = Trees.of(listOf(GameTree(), played("a"), live), current = 0)
        val b = played("b")
        trees.openAlone(b)
        assertEquals(2, trees.list.size)
        assertSame(b, trees.current)
        assertTrue(trees.list.contains(live))
    }

    @Test
    fun theSameGameOpensFreshNotAsItWasLeft() {
        val a = played("a")
        a.first()
        val trees = Trees(a)
        val again = played("a")
        trees.openAlone(again)
        assertSame(again, trees.current)
        assertEquals(1, trees.list.size)
    }

    @Test
    fun keepAloneKeepsTheCurrentBoardAndTheLiveGame() {
        val current = played("b")
        val live = live("l")
        val trees = Trees.of(listOf(GameTree(), current, played("c"), live), current = 0)
        trees.select(trees.list.indexOf(current))
        trees.keepAlone()
        assertEquals(setOf(current, live), trees.list.toSet())
        assertSame(current, trees.current)
    }

    @Test
    fun keepAloneWithTheLiveGameCurrent() {
        val first = GameTree()
        val live = live("l")
        val trees = Trees.of(listOf(first, played("b"), live), current = 0)
        trees.select(trees.list.indexOf(live))
        trees.keepAlone()
        assertEquals(setOf(first, live), trees.list.toSet())
        assertSame(live, trees.current)
    }

    @Test
    fun onThePhonePastingReplacesTheBoardAndShowsIt() {
        val state = AnalysisState(Trees.of(listOf(GameTree(), played("a"), played("b")), current = 1))
        state.useOneBoard()
        assertEquals(1, state.trees.list.size)
        state.restorePlace(PortraitPlace(HomeTab.Finished, board = false))
        assertTrue(state.canPaste())
        assertEquals(null, state.paste("8/8/8/4k3/8/8/8/4K3 w - - 0 1"))
        assertEquals(1, state.trees.list.size)
        assertEquals(GameTree.Origin.FEN, state.tree.origin)
        assertTrue(state.boardShown)
        assertFalse(state.finishedShown)
    }
}
