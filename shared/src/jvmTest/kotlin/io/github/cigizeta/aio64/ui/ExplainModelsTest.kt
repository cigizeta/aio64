package io.github.cigizeta.aio64.ui

import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.Trees
import io.github.cigizeta.aio64.explain.ExplainException
import io.github.cigizeta.aio64.ui.ExplainModels.Status
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExplainModelsTest {
    private val saved = mutableListOf<Pair<String, String>>()

    /** A state whose coroutines run at once, in the test's own thread. */
    private fun state(url: String = HOME, model: String = "") = AnalysisState(Trees(GameTree())).apply {
        explainScope = CoroutineScope(Dispatchers.Unconfined)
        configureExplain(url, model)
        onExplainChanged = { u, m -> saved += u to m }
    }

    @Test
    fun theOnlyModelIsChosenByItself() {
        val state = state()
        state.loadModels = { listOf("one") }
        state.connectExplain()
        assertEquals(Status.Connected(listOf("one")), state.models.status)
        assertEquals("one", state.explainModel)
        assertEquals(listOf(HOME to "one"), saved)
    }

    @Test
    fun aChoiceIsNeverMadeForTheUserOtherwise() {
        val several = state()
        several.loadModels = { listOf("one", "two") }
        several.connectExplain()
        assertEquals("", several.explainModel)

        // A saved model the server does not have is kept, and noted.
        val chosen = state(model = "mine")
        chosen.loadModels = { listOf("one") }
        chosen.connectExplain()
        assertEquals("mine", chosen.explainModel)
        assertTrue(chosen.models.lacks("mine"))
        assertFalse(chosen.models.lacks("one"))
        assertEquals(emptyList(), saved)
    }

    @Test
    fun failuresAndServersWithoutAList() {
        val state = state(model = "mine")
        state.loadModels = { throw ExplainException("down") }
        state.connectExplain()
        assertEquals(Status.Failed("down"), state.models.status)
        // Already tried: only Retry tries again.
        state.loadModels = { null }
        state.connectExplain()
        assertEquals(Status.Failed("down"), state.models.status)
        state.connectExplain(again = true)
        assertEquals(Status.NoList, state.models.status)
        assertFalse(state.models.lacks("mine"), "unknown, not missing")
    }

    @Test
    fun aRefusedPermissionContactsNoOne() {
        val state = state()
        var asked = false
        state.loadModels = { asked = true; null }
        state.beforeExplain = { "not allowed" }
        state.connectExplain()
        assertEquals(Status.Failed("not allowed"), state.models.status)
        assertFalse(asked)
    }

    @Test
    fun aLateAnswerForAnOldAddressIsIgnored() {
        val state = state()
        val slow = CompletableDeferred<List<String>>()
        state.loadModels = { if (it == HOME) slow.await() else listOf("new", "newer") }
        state.connectExplain()
        assertEquals(Status.Connecting, state.models.status)
        state.setExplain("https://example.com/v1", "")
        state.connectExplain()
        slow.complete(listOf("old"))
        assertEquals(Status.Connected(listOf("new", "newer")), state.models.status)
        assertEquals("", state.explainModel)
    }

    @Test
    fun anAddressThatIsRefusedOrMissingIsNotTried() {
        for (url in listOf("", "http://", "https://example.com/v1?key=abc")) {
            val state = state(url)
            state.loadModels = { error("contacted $it") }
            state.connectExplain()
            assertEquals(Status.Idle, state.models.status, url)
        }
    }

    @Test
    fun noModelWithoutAnAddress() {
        val state = state(model = "mine")
        state.setExplain(" ", "mine")
        assertEquals("", state.explainModel)
        assertEquals(listOf("" to ""), saved)
        // Nor from settings saved before this rule.
        assertEquals("", state(url = "", model = "mine").explainModel)
    }

    @Test
    fun anotherBoardDropsTheAnswers() {
        // Without a model the answer only says so: enough here.
        val state = state()
        state.explain()
        assertNotNull(state.answerHere())
        state.open(GameTree())
        assertNull(state.answerHere())
        state.selectTree(0)
        assertNull(state.answerHere(), "dropped, not hidden")
    }

    @Test
    fun anotherMoveKeepsTheAnswer() {
        val state = state()
        state.explain()
        state.play(state.tree.current.position.legalMoves.first())
        assertNull(state.answerHere())
        state.back()
        assertNotNull(state.answerHere())
    }

    @Test
    fun anotherBoardStopsTheRunningRequest() {
        // Stalemate: no engine needed. The request waits for a permission.
        val state = state(model = "mine")
        state.open(GameTree("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1"))
        val asked = CompletableDeferred<String?>()
        state.beforeExplain = { asked.await() }
        state.explain()
        assertNotNull(state.running)
        state.open(GameTree())
        assertNull(state.running)
        assertTrue(state.canExplainHere())
    }

    @Test
    fun theRunningCounter() {
        val answer = ExplainAnswer("1. e4")
        assertEquals("Thinking... 3s", answer.progress(3))
        answer.tokens = 1
        assertEquals("Thinking... 5s · 1 token", answer.progress(5))
        answer.tokens = 999
        assertEquals("Thinking... 59s · 999 tokens", answer.progress(59))
        answer.text = "Good"
        answer.tokens = 1234
        assertEquals("Answering... 1m 6s · 1.2k tokens", answer.progress(66))
    }

    private companion object {
        const val HOME = "http://my-pc:11434/v1"
    }
}
