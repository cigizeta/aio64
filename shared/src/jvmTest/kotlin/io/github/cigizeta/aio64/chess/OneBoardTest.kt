package io.github.cigizeta.aio64.chess

import io.github.cigizeta.aio64.ui.AnalysisState
import io.github.cigizeta.aio64.ui.HomeTab
import io.github.cigizeta.aio64.ui.PortraitPlace
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The phone's boards: one of each kind, the live game, a finished game,
 * the Analysis tab's. */
class OneBoardTest {
    private fun played(id: String) = GameTree.fromUci(null, listOf("e2e4", "e7e5"), emptyMap(), GameRef("lichess", id))!!
    private fun live(id: String) = GameTree.fromUci(null, emptyList(), emptyMap(), GameRef("lichess", id), LiveGame(id, Color.WHITE))!!

    @Test
    fun aFinishedGameReplacesTheGameOnlyNotTheAnalysis() {
        val analysis = GameTree()
        val live = live("l")
        val trees = Trees.of(listOf(analysis, played("a"), live), current = 0)
        val b = played("b")
        trees.openAlone(b)
        assertEquals(setOf(analysis, b, live), trees.list.toSet())
        assertSame(b, trees.current)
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
    fun keepAloneKeepsOneOfEachKind() {
        val analysis = GameTree()
        val current = played("b")
        val live = live("l")
        val trees = Trees.of(listOf(analysis, GameTree(), played("a"), current, live), current = 0)
        trees.select(trees.list.indexOf(current))
        trees.keepAlone()
        assertEquals(setOf(analysis, current, live), trees.list.toSet())
        assertSame(current, trees.current)
    }

    @Test
    fun theAnalysisTabOpensItsBoardAsLeft() {
        val state = AnalysisState(Trees(played("a")))
        state.useOneBoard()
        state.restorePlace(PortraitPlace(HomeTab.Finished, board = false))
        state.showAnalysis()
        assertTrue(state.boardShown)
        assertEquals(Trees.Kind.ANALYSIS, state.trees.kind(state.tree))
        val analysis = state.tree
        analysis.play(analysis.current.position.moveFromUci("d2d4")!!)
        // A finished game opened meanwhile leaves it alone...
        state.portraitBack()
        state.open(played("b"))
        state.portraitBack()
        assertEquals(HomeTab.Finished, state.homeTab, "back returns to the tab it was tapped from")
        state.showAnalysis()
        // ...and the tab shows it again, its move kept.
        assertSame(analysis, state.tree)
        assertEquals("d4", analysis.current.san)
    }

    @Test
    fun pasteAndClearAnalysisAreTheAnalysisBoardsAlone() {
        val state = AnalysisState(Trees(played("a")))
        state.useOneBoard()
        assertFalse(state.canPaste(), "never on a finished game's board")
        state.showAnalysis()
        assertTrue(state.canPaste())
        assertEquals(null, state.paste("8/8/8/4k3/8/8/8/4K3 w - - 0 1"))
        assertEquals(GameTree.Origin.FEN, state.tree.origin)
        assertEquals(2, state.trees.list.size, "the finished game stays")
        state.clearAnalysis()
        assertEquals(GameTree.Origin.NEW, state.tree.origin)
        assertEquals(2, state.trees.list.size)
    }
}
