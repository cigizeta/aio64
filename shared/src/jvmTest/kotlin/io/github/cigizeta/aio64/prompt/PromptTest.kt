package io.github.cigizeta.aio64.prompt

import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.moveFromSan
import io.github.cigizeta.aio64.engine.EngineResult
import io.github.cigizeta.aio64.engine.InfoLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PromptTest {
    private fun GameTree.playSans(vararg sans: String) = apply {
        for (san in sans) play(assertNotNull(current.position.moveFromSan(san)))
    }

    private fun filled(prompt: String, tree: GameTree, result: EngineResult? = null) =
        Prompt.fill(prompt, tree.current, "Stockfish 19", result)

    @Test
    fun theOriginalPromptIsFilledIn() {
        val result = EngineResult(
            21,
            listOf(
                InfoLine(2, 21, 30, null, listOf("e7e5", "g1f3")),
                InfoLine(1, 21, -25, null, listOf("c7c5", "g1f3")),
            ),
        )
        val expected = """
            Moves: 1. e4
            FEN: rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1
            Stockfish 19, depth 21
            1) +0.25  1... c5 2. Nf3
            2) -0.30  1... e5 2. Nf3
        """.trimIndent()
        val text = filled(Prompt.ORIGINAL, GameTree().playSans("e4"), result)
        assertTrue(text.startsWith("Explain this position."))
        assertEquals(expected, text.substringAfter("\n\n"))
    }

    @Test
    fun theMovesThatLedToThePosition() {
        val t = GameTree().playSans("e4", "e5", "Nf3", "Nc6")
        assertEquals("1. e4 e5 2. Nf3 Nc6", filled("{pgn}", t))
        // None after the board's move; a variation is told as it was played.
        t.back()
        t.back()
        assertEquals("1. e4 e5", filled("{pgn}", t))
        assertEquals("1. e4 e5 2. f4", filled("{pgn}", t.playSans("f4")))
        t.first()
        assertEquals("none", filled("{pgn}", t))
    }

    @Test
    fun movesFromAnUnusualStart() {
        val fen = "4k3/8/8/8/8/8/4P3/4K3 b - - 0 30"
        val t = GameTree(fen).playSans("Kd7", "e4")
        assertEquals("[SetUp \"1\"]\n[FEN \"$fen\"]\n\n30... Kd7 31. e4", filled("{pgn}", t))
    }

    @Test
    fun neverThePlayersNames() {
        val t = GameTree(headers = mapOf("White" to "Somebody", "Black" to "Another")).playSans("e4")
        val text = filled(Prompt.ORIGINAL, t)
        assertFalse("Somebody" in text || "Another" in text)
    }

    @Test
    fun aFinishedGameTellsItsEnd() {
        assertEquals("Checkmate: Black wins.", filled("{stockfish}", GameTree().playSans("f3", "e5", "g4", "Qh4#")))
        assertEquals("Stalemate: draw.", filled("{stockfish}", GameTree("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")))
    }

    @Test
    fun onlyPlaceholdersAreFilledIn() {
        val t = GameTree().playSans("e4")
        assertEquals("{a b} { } {} 1. e4 {1. e4}", filled("{a b} { } {} {PGN} {{pgn}}", t))
        assertEquals(listOf("{fenn}", "{x}"), Prompt.unknown("{fen} {fenn} {x} {fenn} {a b}"))
        assertTrue(Prompt.needsEngine("a {stockfish}"))
        assertFalse(Prompt.needsEngine("stockfish {fen}"))
    }

    @Test
    fun aQuestionGetsOnlyTheFactsItLacks() {
        assertEquals("Why?\n\nMoves: {pgn}\nFEN: {fen}\n{stockfish}", Prompt.about("Why?\n"))
        assertEquals("In {fen}, why?\n\nMoves: {pgn}\n{stockfish}", Prompt.about("In {fen}, why?"))
        assertEquals("{pgn} {fen} {stockfish}", Prompt.about("{pgn} {fen} {stockfish}"))
    }

    @Test
    fun insertingKeepsWordsApart() {
        assertEquals(Edited("{fen}", 5), Prompt.insert("", 0, 0, Placeholder.Fen))
        assertEquals(Edited("{fen} Why?", 5), Prompt.insert("Why?", 0, 0, Placeholder.Fen))
        assertEquals(Edited("Why {fen}?", 9), Prompt.insert("Why?", 3, 3, Placeholder.Fen))
        assertEquals(Edited("In {fen} now", 8), Prompt.insert("In  now", 3, 3, Placeholder.Fen))
        assertEquals(Edited("Why? {fen}", 10), Prompt.insert("Why?", 4, 4, Placeholder.Fen))
        assertEquals(Edited("In {fen}", 8), Prompt.insert("In this", 3, 7, Placeholder.Fen), "over a selection")
    }

    @Test
    fun backspaceDeletesAWholePlaceholder() {
        assertEquals(Edited("In !", 3), Prompt.backspace("In {fen}!", 8, "In {fen!"))
        assertNull(Prompt.backspace("In {fen}!", 9, "In {fen}"), "after something else")
        assertNull(Prompt.backspace("In {fen}!", 8, "In {fen}!!"), "typing")
        assertNull(Prompt.backspace("In {fenn}!", 9, "In {fenn!"), "not a placeholder")
    }
}
