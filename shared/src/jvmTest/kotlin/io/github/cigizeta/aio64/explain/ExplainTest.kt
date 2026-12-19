package io.github.cigizeta.aio64.explain

import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.moveFromSan
import io.github.cigizeta.aio64.engine.EngineResult
import io.github.cigizeta.aio64.engine.InfoLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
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
            Explain this position (after 1. e4).
            Moves: 1. e4
            FEN: rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1
            Stockfish 17.1, depth 21
            1) +0.25  1... c5 2. Nf3
            2) -0.30  1... e5 2. Nf3
        """.trimIndent()
        assertEquals(expected, Explain.message(t.current, "Stockfish 17.1", result))
    }

    @Test
    fun messageAfterBlackMoveAndAtStart() {
        val t = tree("e4", "c5")
        val head = Explain.message(t.current, "SF", null).lines().first()
        assertEquals("Explain this position (after 1... c5).", head)
        t.first()
        assertEquals("Explain this position (the starting position).", Explain.message(t.current, "SF", null).lines().first())
    }

    private fun history(tree: GameTree) =
        Explain.message(tree.current, "SF", null).lines().filter { it.startsWith("Start:") || it.startsWith("Moves:") }

    @Test
    fun theMovesThatLedToThePosition() {
        val t = tree("e4", "e5", "Nf3", "Nc6")
        assertEquals(listOf("Moves: 1. e4 e5 2. Nf3 Nc6"), history(t))
        // None after the board's move; a variation is told as it was played.
        t.back()
        t.back()
        assertEquals(listOf("Moves: 1. e4 e5"), history(t))
        t.play(assertNotNull(t.current.position.moveFromSan("f4")))
        assertEquals(listOf("Moves: 1. e4 e5 2. f4"), history(t))
        t.first()
        assertEquals(emptyList(), history(t))
    }

    @Test
    fun movesFromAnUnusualStart() {
        val fen = "4k3/8/8/8/8/8/4P3/4K3 b - - 0 30"
        val t = GameTree(fen)
        assertEquals(emptyList(), history(t))
        for (san in listOf("Kd7", "e4")) t.play(assertNotNull(t.current.position.moveFromSan(san)))
        assertEquals(listOf("Start: $fen", "Moves: 30... Kd7 31. e4"), history(t))
    }

    @Test
    fun theQuestionHasTheInstructionsAndNoNames() {
        val t = GameTree(headers = mapOf("White" to "Somebody", "Black" to "Another"))
        t.play(assertNotNull(t.current.position.moveFromSan("e4")))
        val question = Explain.question(t.current, "SF", null)
        assertEquals("${Explain.SYSTEM_PROMPT}\n\n${Explain.message(t.current, "SF", null)}", question)
        assertFalse("Somebody" in question || "Another" in question)
    }

    @Test
    fun messageAtMateAndStalemate() {
        val mate = tree("f3", "e5", "g4", "Qh4#")
        assertEquals("Checkmate: Black wins.", Explain.message(mate.current, "SF", null).lines().last())
        val stale = GameTree("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")
        assertEquals("Stalemate: draw.", Explain.message(stale.current, "SF", null).lines().last())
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
