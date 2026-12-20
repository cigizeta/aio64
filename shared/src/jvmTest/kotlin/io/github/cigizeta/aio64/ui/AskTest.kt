package io.github.cigizeta.aio64.ui

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.LiveGame
import io.github.cigizeta.aio64.chess.Trees
import io.github.cigizeta.aio64.engine.InfoLine
import io.github.cigizeta.aio64.prompt.Prompt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** When the prompt may be sent, and how it is kept. */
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
    fun aTypedQuestionReplacesTheDefaultAndGetsTheFacts() {
        val state = AnalysisState(Trees(GameTree()))
        state.reach(20)
        state.question = " Why not c4? "
        val text = assertNotNull(state.questionHere())
        assertTrue(text.startsWith("Why not c4?\n\nMoves: none\nFEN: "))
        assertTrue("depth 20" in text)
        assertFalse("Explain this position" in text)
    }

    @Test
    fun withoutItsAnalysisTheEngineIsNotWaitedFor() {
        val state = AnalysisState(Trees(GameTree()))
        state.editDefaultPrompt("What is the plan in {fen}?")
        assertEquals("What is the plan in ${state.tree.current.position.fen}?", state.questionHere())
    }

    @Test
    fun aFinishedGameNeedsNoEngine() {
        val state = AnalysisState(Trees(GameTree("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")))
        assertTrue("Stalemate" in assertNotNull(state.questionHere()))
    }

    @Test
    fun aBrokenPlaceholderIsNamedNotSent() {
        val state = AnalysisState(Trees(GameTree()))
        state.question = "Look at {fenn}"
        assertTrue("{fenn}" in assertNotNull(state.askRefusal()))
        assertNull(state.questionHere())
    }

    @Test
    fun neverInALiveGame() {
        val state = AnalysisState(Trees(GameTree(live = LiveGame("abcdefgh", Color.WHITE))))
        state.reach(30)
        state.question = "{fen}"
        assertNull(state.questionHere())
    }

    @Test
    fun withNothingToSendItSaysSo() {
        val state = AnalysisState(Trees(GameTree()))
        state.editDefaultPrompt(" ")
        assertNotNull(state.askRefusal())
        assertNull(state.questionHere())
    }

    @Test
    fun onlyChangesAreSaved() {
        val saved = mutableListOf<Pair<String?, String?>>()
        val state = AnalysisState(Trees(GameTree()))
        state.onPromptsChanged = { default, app -> saved += default to app }
        state.configurePrompts("Mine", "app")
        state.savePrompts()
        assertEquals(0, saved.size)
        state.chooseAiApp("other")
        state.savePrompts()
        state.savePrompts()
        assertEquals(1, saved.size)
        assertEquals<Pair<String?, String?>>("Mine" to "other", saved.last())
        // The original is not stored: a later version may improve it.
        state.editDefaultPrompt(Prompt.ORIGINAL)
        state.savePrompts()
        assertEquals<Pair<String?, String?>>(null to "other", saved.last())
    }
}
