package io.github.cigizeta.mentes.explain

import io.github.cigizeta.mentes.chess.GameTree
import io.github.cigizeta.mentes.chess.moveFromSan
import io.github.cigizeta.mentes.engine.EngineResult
import io.github.cigizeta.mentes.engine.InfoLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ExplainTest {
    private fun tree(vararg sans: String): GameTree {
        val tree = GameTree()
        for (san in sans) tree.play(assertNotNull(tree.current.position.moveFromSan(san)))
        return tree
    }

    @Test
    fun messageAfterWhiteMove() {
        val t = tree("e4")
        val result = EngineResult(
            21,
            listOf(
                InfoLine(2, 21, 30, null, listOf("e7e5", "g1f3")),
                InfoLine(1, 21, -25, null, listOf("c7c5", "g1f3")),
            ),
        )
        val expected = """
            Explain this position (Analysis 1, after 1. e4).
            FEN: rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1
            Stockfish 17.1, depth 21
            1) +0.25  1... c5 2. Nf3
            2) -0.30  1... e5 2. Nf3
        """.trimIndent()
        assertEquals(expected, Explain.message("Analysis 1", t.current, "Stockfish 17.1", result))
    }

    @Test
    fun messageAfterBlackMoveAndAtStart() {
        val t = tree("e4", "c5")
        val head = Explain.message(null, t.current, "SF", null).lines().first()
        assertEquals("Explain this position (after 1... c5).", head)
        t.first()
        assertEquals("Explain this position (the starting position).", Explain.message(null, t.current, "SF", null).lines().first())
    }

    @Test
    fun messageAtMateAndStalemate() {
        val mate = tree("f3", "e5", "g4", "Qh4#")
        assertEquals("Checkmate: Black wins.", Explain.message(null, mate.current, "SF", null).lines().last())
        val stale = GameTree("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")
        assertEquals("Stalemate: draw.", Explain.message(null, stale.current, "SF", null).lines().last())
    }

    @Test
    fun sseParsing() {
        assertEquals(SseEvent.Done, Sse.parse("data: [DONE]"))
        assertEquals(
            SseEvent.Delta("Hello", null),
            Sse.parse("""data: {"choices":[{"index":0,"delta":{"content":"Hello"},"finish_reason":null}]}"""),
        )
        assertEquals(
            SseEvent.Delta(null, "length"),
            Sse.parse("""data: {"choices":[{"index":0,"delta":{},"finish_reason":"length"}]}"""),
        )
        // Reasoning comes apart from the answer, in either field name.
        assertEquals(
            SseEvent.Delta(null, null, "hmm"),
            Sse.parse("""data: {"choices":[{"delta":{"reasoning_content":"hmm"}}]}"""),
        )
        assertEquals(
            SseEvent.Delta("", null, "hmm"),
            Sse.parse("""data: {"choices":[{"delta":{"content":"","reasoning":"hmm"}}]}"""),
        )
        assertNull(Sse.parse(": keep-alive"))
        assertNull(Sse.parse(""))
        assertFailsWith<ExplainException> { Sse.parse("""data: {"error":{"message":"overloaded"}}""") }
    }

    @Test
    fun thinkStripping() {
        assertEquals("", Explain.stripThink("<think>pondering"))
        assertEquals("Answer", Explain.stripThink("  <think>pondering</think>\n\nAnswer"))
        assertEquals("Plain", Explain.stripThink("Plain"))
        assertEquals("pondering" to "", Explain.splitThink("<think>pondering"))
        assertEquals("pondering" to "Answer", Explain.splitThink("<think> pondering </think>Answer"))
    }

    @Test
    fun serverMessage() {
        assertEquals("bad model", Sse.serverMessage("""{"error":{"message":"bad model"}}"""))
        assertEquals("plain text", Sse.serverMessage("plain text"))
    }
}
