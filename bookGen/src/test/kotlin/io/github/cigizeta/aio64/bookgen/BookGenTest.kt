package io.github.cigizeta.aio64.bookgen

import io.github.cigizeta.aio64.book.BookEval
import io.github.cigizeta.aio64.chess.Position
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BookGenTest {
    @Test
    fun linesBecomeBookMovesWithTranspositionsMerged() {
        val tree = OpeningTree.of(
            listOf(
                "1. e4 e5",
                "1. e4 e5 2. Nf3", // shares 1. e4 e5
                "1. Nf3 Nf6 2. Nc3",
                "1. Nc3 Nf6 2. Nf3", // the same position by another order
                "1. d4 d5 2. Nf3 Nf6 3. Ng1 Ng8 4. Nf3", // a repeated position
            ),
        )
        assertEquals(5, tree.lines)
        // From the start: e4, Nf3, Nc3, d4.
        val start = Position.start().zobrist
        assertEquals(
            setOf("e2e4", "g1f3", "b1c3", "d2d4"),
            tree.edges.filter { it.parent == start }.map { it.move.uci }.toSet(),
        )
        // No duplicate book move (4. Nf3 repeats 2. Nf3 of the same line).
        assertEquals(tree.edges.size, tree.edges.distinctBy { it.parent to it.move }.size)
        // 1. Nf3 Nf6 2. Nc3 and 1. Nc3 Nf6 2. Nf3 reach the same position, once.
        fun after(vararg uci: String) = uci.fold(Position.start()) { p, m -> p.play(p.moveFromUci(m)!!) }.zobrist
        val viaNf3 = tree.edges.single { it.parent == after("g1f3", "g8f6") && it.move.uci == "b1c3" }.child
        val viaNc3 = tree.edges.single { it.parent == after("b1c3", "g8f6") && it.move.uci == "g1f3" }.child
        assertEquals(viaNf3, viaNc3)
        assertEquals(tree.children.size, tree.edges.map { it.child }.toSet().size)
    }

    @Test
    fun theOpeningsFilesLoad() {
        val tree = OpeningTree.fromResources()
        assertTrue(tree.lines > 3000, "lines: ${tree.lines}")
        assertTrue(tree.edges.size > tree.lines, "book moves: ${tree.edges.size}")
    }

    /** A real, shallow search with the fetched Stockfish (Windows only). */
    @Test
    fun evaluatesFromWhitesSide() {
        if (!System.getProperty("os.name").startsWith("Windows")) return
        val exe = File(System.getProperty("aio64.stockfish").orEmpty())
        assertTrue(exe.isFile, "Stockfish not found; run through Gradle")
        UciEngine(exe).use { engine ->
            assertTrue(engine.name.startsWith("Stockfish 19"), engine.name)
            // White is a queen up, Black to move: clearly good for White either way.
            val p = Position.fromFen("4k3/8/8/8/8/8/8/3QK3 b - - 0 1")!!
            val line = engine.search(p.fen, 8)
            val sign = -1 // Black to move
            val white = line.mate?.let { BookEval.Mate(it * sign) } ?: BookEval.Cp((line.cp ?: 0) * sign)
            assertTrue(white is BookEval.Mate && white.moves > 0 || white is BookEval.Cp && white.cp > 300, "$white")
        }
        // Mated positions need no engine.
        val mated = Position.fromFen("rnb1kbnr/pppp1ppp/8/4p3/6Pq/5P2/PPPPP2P/RNBQKBNR w KQkq - 1 3")!!
        assertEquals(BookEval.Mate(-1), evaluate(UciEngine(exe).also { it.close() }, mated))
    }
}
