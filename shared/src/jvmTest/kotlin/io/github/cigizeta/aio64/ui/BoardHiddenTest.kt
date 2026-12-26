package io.github.cigizeta.aio64.ui

import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.Trees
import io.github.cigizeta.aio64.engine.Analyzer
import kotlin.test.Test
import kotlin.test.assertEquals

/** The phone's engine runs only while a board is shown. */
class BoardHiddenTest {
    private class FakeEngine : Analyzer {
        val calls = mutableListOf<String>()
        override val name = "Fake"
        override fun analyze(fen: String) { calls += "analyze" }
        override fun stop() { calls += "stop" }
        override fun close() { calls += "close" }
    }

    /** The phone, on the analysis board, its engine attached. */
    private fun onTheBoard(): Pair<AnalysisState, FakeEngine> {
        val state = AnalysisState(Trees(GameTree()))
        state.useOneBoard()
        state.restorePlace(PortraitPlace(HomeTab.Finished, board = true))
        val engine = FakeEngine()
        state.attachEngine(engine)
        return state to engine
    }

    @Test
    fun aListStopsTheEngineAndTheBoardStartsItAgain() {
        val (state, engine) = onTheBoard()
        assertEquals(listOf("analyze"), engine.calls)
        engine.calls.clear()
        state.portraitBack()
        state.showTab(HomeTab.More)
        assertEquals("stop", engine.calls.last())
        assertEquals(false, "analyze" in engine.calls)
        state.open(GameTree())
        assertEquals("analyze", engine.calls.last())
    }

    @Test
    fun settingsAboutSeeksTvAndNotesStopItToo() {
        val (state, engine) = onTheBoard()
        state.settingsOpen = true
        assertEquals("stop", engine.calls.last())
        state.settingsOpen = false
        assertEquals("analyze", engine.calls.last())
        state.aboutOpen = true
        assertEquals("stop", engine.calls.last())
        state.aboutOpen = false
        assertEquals("analyze", engine.calls.last())
        state.seeksOpen = true
        assertEquals("stop", engine.calls.last())
        state.seeksOpen = false
        assertEquals("analyze", engine.calls.last())
        state.tvOpen = true
        assertEquals("stop", engine.calls.last())
        state.tvOpen = false
        assertEquals("analyze", engine.calls.last())
        state.notesOpen = true
        assertEquals("stop", engine.calls.last())
        state.notesOpen = false
        assertEquals("analyze", engine.calls.last())
    }

    @Test
    fun theDesktopKeepsAnalyzing() {
        val state = AnalysisState(Trees(GameTree()))
        val engine = FakeEngine()
        state.attachEngine(engine)
        engine.calls.clear()
        state.settingsOpen = true
        assertEquals(listOf("analyze"), engine.calls)
    }
}
