package io.github.cigizeta.aio64.ui

import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.Trees
import kotlin.test.Test
import kotlin.test.assertEquals

/** The analysis board has no Engine tab: its lines are above the board. */
class AnalysisTabTest {
    @Test
    fun theEngineTabFallsBackToMoves() {
        val state = AnalysisState(Trees(GameTree()))
        state.analysisTab = PortraitTab.Notes
        assertEquals(PortraitTab.Notes, state.analysisTab)
        state.analysisTab = PortraitTab.Engine
        assertEquals(PortraitTab.Moves, state.analysisTab)
    }
}
