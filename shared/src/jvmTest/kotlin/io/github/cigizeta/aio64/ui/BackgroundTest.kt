package io.github.cigizeta.aio64.ui

import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.Trees
import io.github.cigizeta.aio64.engine.Analyzer
import kotlin.test.Test
import kotlin.test.assertEquals

/** What the engine is told when the app leaves the screen and comes back. */
class BackgroundTest {
    /** Records every call; [canFreeze] says whether freezing works here. */
    private class FakeEngine(private val canFreeze: Boolean) : Analyzer {
        val calls = mutableListOf<String>()
        override val name = "Fake"
        override fun analyze(fen: String) { calls += "analyze" }
        override fun stop() { calls += "stop" }
        override fun close() { calls += "close" }
        override fun freeze(): Boolean {
            calls += "freeze"
            return canFreeze
        }
        override fun thaw() { calls += "thaw" }
    }

    private fun shownAndHidden(engine: FakeEngine): List<String> {
        val state = AnalysisState(Trees(GameTree()))
        state.attachEngine(engine)
        engine.calls.clear()
        state.appHidden(true)
        state.appHidden(false)
        return engine.calls
    }

    @Test
    fun hiddenFreezesAndShownContinues() {
        // No stop: the same position's analyze, once thawed, is a no-op.
        assertEquals(listOf("freeze", "thaw", "analyze"), shownAndHidden(FakeEngine(canFreeze = true)))
    }

    @Test
    fun withoutFreezingTheSearchStops() {
        assertEquals(listOf("freeze", "stop", "thaw", "analyze"), shownAndHidden(FakeEngine(canFreeze = false)))
    }
}
