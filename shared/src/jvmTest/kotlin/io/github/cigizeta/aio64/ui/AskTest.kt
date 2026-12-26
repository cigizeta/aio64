package io.github.cigizeta.aio64.ui

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.LiveGame
import io.github.cigizeta.aio64.chess.Trees
import io.github.cigizeta.aio64.engine.Analyzer
import io.github.cigizeta.aio64.engine.InfoLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** When the question may be sent. */
class AskTest {
    private fun AnalysisState.reach(depth: Int) =
        onEngineLines(tree.current.position.fen, listOf(InfoLine(1, depth, 30, null, listOf("e2e4"))))

    @Test
    fun onlyOnceTheEngineIsDeepEnough() {
        val state = AnalysisState(Trees(GameTree()))
        assertNull(state.questionHere())
        state.reach(19)
        assertNull(state.questionHere())
        assertNotNull(state.askRefusal(), "a tap says why not")
        state.reach(20)
        assertNull(state.askRefusal())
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
    fun aPausedEngineSearchesForTheQuestionAndStaysPaused() {
        val calls = mutableListOf<String>()
        val state = AnalysisState(Trees(GameTree()))
        state.attachEngine(object : Analyzer {
            override val name = "Fake"
            override fun analyze(fen: String) { calls += "analyze" }
            override fun stop() { calls += "stop" }
            override fun close() {}
        })
        state.toggleEnginePause()
        calls.clear()

        assertTrue(state.askWaitsForDepth())
        state.waitForDepth(true)
        assertTrue(state.enginePaused)
        state.reach(20)
        assertNotNull(state.questionHere())
        state.waitForDepth(false)
        assertTrue(state.enginePaused)
        assertEquals(listOf("analyze", "stop"), calls.toList())
    }

    @Test
    fun whatIsTypedIsAsked() {
        val state = AnalysisState(Trees(GameTree()))
        state.reach(20)
        state.question = "Why not c4?"
        assertTrue(assertNotNull(state.questionHere()).startsWith("Why not c4?\n\n"))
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

    @Test
    fun theChosenAppIsSaved() {
        val saved = mutableListOf<String>()
        val state = AnalysisState(Trees(GameTree()))
        state.onAiAppChosen = { saved += it }
        state.chooseAiApp("other")
        assertEquals("other", state.aiApp)
        assertEquals(listOf("other"), saved.toList())
    }
}
