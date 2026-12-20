package io.github.cigizeta.aio64.ui

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.LiveGame
import io.github.cigizeta.aio64.chess.Trees
import io.github.cigizeta.aio64.engine.InfoLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** No address and no model in any of these: none is needed. */
class ShareQuestionTest {
    private fun AnalysisState.reach(depth: Int) =
        onEngineLines(tree.current.position.fen, listOf(InfoLine(1, depth, 30, null, listOf("e2e4"))))

    @Test
    fun onlyOnceTheEngineIsDeepEnough() {
        val state = AnalysisState(Trees(GameTree()))
        assertNull(state.questionHere())
        state.reach(19)
        assertNull(state.questionHere())
        assertNotNull(state.shareRefusal(), "a tap says why not")
        state.reach(20)
        assertNull(state.shareRefusal())
        assertTrue("depth 20" in assertNotNull(state.questionHere()))
    }

    @Test
    fun aNewSearchReplacesADeeperOldOne() {
        val state = AnalysisState(Trees(GameTree()))
        val fen = state.tree.current.position.fen
        state.reach(22)
        // Back on the position: its search starts again.
        state.reach(5)
        assertEquals(5, state.resultFor(fen)?.depth)
        assertNull(state.questionHere())
        state.reach(20)
        assertTrue("depth 20" in assertNotNull(state.questionHere()))
    }

    @Test
    fun aFinishedGameNeedsNoEngine() {
        val state = AnalysisState(Trees(GameTree("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")))
        assertTrue("Stalemate" in assertNotNull(state.questionHere()))
    }

    @Test
    fun neverInALiveGame() {
        val state = AnalysisState(Trees(GameTree(live = LiveGame("abcdefgh", Color.WHITE))))
        state.reach(30)
        assertNull(state.questionHere())
    }
}
