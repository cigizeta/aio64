package io.github.cigizeta.aio64.prompt

import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.moveFromSan
import io.github.cigizeta.aio64.engine.EngineResult
import io.github.cigizeta.aio64.engine.InfoLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PromptTest {
    private fun GameTree.playSans(vararg sans: String) = apply {
        for (san in sans) play(assertNotNull(current.position.moveFromSan(san)))
    }

    private fun about(tree: GameTree, question: String = "", result: EngineResult? = null) =
        Prompt.about(question, tree.current, "Stockfish 19", result)

    @Test
    fun theDefaultQuestionAndTheFacts() {
        val result = EngineResult(
            21,
            listOf(
                InfoLine(2, 21, 30, null, listOf("e7e5", "g1f3")),
                InfoLine(1, 21, -25, null, listOf("c7c5", "g1f3")),
            ),
        )
        val expected = """
            Explain this position.

            FEN: rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1
            Stockfish 19, depth 21
            1) +0.25  1... c5 2. Nf3
            2) -0.30  1... e5 2. Nf3
        """.trimIndent()
        assertEquals(expected, about(GameTree().playSans("e4"), result = result))
    }

    @Test
    fun aTypedQuestionReplacesTheDefault() {
        val text = about(GameTree(), " Why not {c4}?\n")
        assertTrue(text.startsWith("Why not {c4}?\n\nFEN:"))
        assertFalse(Prompt.DEFAULT in text)
    }

    @Test
    fun neverTheMovesNorThePlayersNames() {
        val t = GameTree(headers = mapOf("White" to "Somebody", "Black" to "Another")).playSans("e4", "e5", "Nf3")
        val text = about(t)
        assertFalse("Somebody" in text || "Another" in text)
        assertFalse("Moves:" in text || "Nf3" in text)
    }

    @Test
    fun proofreadingSendsTheNoteAndItsPosition() {
        val expected = """
            List only the definite English mistakes in this chess note, not matters of style. If there are none, just say so. Do not repeat the note.

            Position (FEN): 4k3/8/8/8/8/8/8/4K3 w - - 0 1

            One line.

            - `Kd2`
        """.trimIndent()
        assertEquals(expected, Prompt.proofread("One line.\n\n- `Kd2`\n", "4k3/8/8/8/8/8/8/4K3 w - - 0 1"))
    }

    @Test
    fun aFinishedGameTellsItsEnd() {
        assertTrue(about(GameTree().playSans("f3", "e5", "g4", "Qh4#")).endsWith("\nCheckmate: Black wins."))
        assertTrue(about(GameTree("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")).endsWith("\nStalemate: draw."))
    }
}
