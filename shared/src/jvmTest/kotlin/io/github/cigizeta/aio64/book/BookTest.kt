package io.github.cigizeta.aio64.book

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.Move
import io.github.cigizeta.aio64.chess.PieceType
import io.github.cigizeta.aio64.chess.Position
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class BookTest {
    private val start = Position.start()
    private fun move(uci: String) = Move.parseUci(uci)!!

    private val entries = listOf(
        BookEntry(start.zobrist, move("e2e4"), BookEval.Cp(31), 20),
        BookEntry(start.zobrist, move("d2d4"), BookEval.Cp(24), 20),
        BookEntry(start.zobrist, move("f2f3"), BookEval.Cp(-85), 20),
        BookEntry(42L, move("e7e8q"), BookEval.Mate(3), 20),
        BookEntry(-7L, move("a2a4"), BookEval.Mate(-2), 20),
    )
    private val header = BookHeader(bookVersion = 1, depth = 20, stockfish = "Stockfish 19")

    @Test
    fun writtenBookReadsBack() {
        val (h, read) = BookFormat.read(BookFormat.write(header, entries))
        assertEquals(header, h)
        assertEquals(entries.sortedWith(compareBy<BookEntry> { it.key }.thenBy { BookFormat.encodeMove(it.move) }), read)
        assertEquals(PieceType.QUEEN, read.first { it.key == 42L }.move.promotion)
    }

    @Test
    fun evaluationsEncodeBothWays() {
        listOf(BookEval.Cp(0), BookEval.Cp(-30_000), BookEval.Cp(30_000), BookEval.Mate(1), BookEval.Mate(-1), BookEval.Mate(40))
            .forEach { assertEquals(it, BookFormat.decodeEval(BookFormat.encodeEval(it))) }
        // Beyond the centipawn range, clamped.
        assertEquals(BookEval.Cp(30_000), BookFormat.decodeEval(BookFormat.encodeEval(BookEval.Cp(99_999))))
        assertFailsWith<IllegalArgumentException> { BookFormat.encodeEval(BookEval.Mate(0)) }
    }

    @Test
    fun badFilesAreRefused() {
        assertFailsWith<BookFormatException> { BookFormat.read("NOPE and more bytes here".encodeToByteArray()) }
        val good = BookFormat.write(header, entries)
        // Another format version.
        val other = good.copyOf().also { it[4] = 9 }
        assertFailsWith<BookFormatException> { BookFormat.read(other) }
        // Truncated.
        assertFailsWith<BookFormatException> { BookFormat.read(good.copyOf(good.size - 1)) }
    }

    @Test
    fun lookupIsBestFirstForTheSideToMove() {
        val book = BytesBook(BookFormat.write(header, entries))
        assertTrue(book.available)
        assertEquals(listOf("e2e4", "d2d4", "f2f3"), book.moves(start.zobrist, Color.WHITE).map { it.move.uci })
        assertEquals(listOf("f2f3", "d2d4", "e2e4"), book.moves(start.zobrist, Color.BLACK).map { it.move.uci })
        assertEquals(emptyList(), book.moves(12345L, Color.WHITE))
        // Mates sort beyond every centipawn score.
        val mixed = listOf(
            BookMove(move("a2a3"), BookEval.Cp(500), 20),
            BookMove(move("b2b3"), BookEval.Mate(5), 20),
            BookMove(move("c2c3"), BookEval.Mate(2), 20),
            BookMove(move("d2d3"), BookEval.Mate(-1), 20),
        )
        assertEquals(listOf("c2c3", "b2b3", "a2a3", "d2d3"), mixed.bestFirst(Color.WHITE).map { it.move.uci })
    }

    @Test
    fun noBookHasNoMoves() {
        assertEquals(false, NoBook.available)
        assertEquals(emptyList(), NoBook.moves(start.zobrist, Color.WHITE))
    }

    @Test
    fun evaluationText() {
        assertEquals("+0.31", BookEval.Cp(31).text())
        assertEquals("-1.05", BookEval.Cp(-105).text())
        assertEquals("0.00", BookEval.Cp(0).text())
        assertEquals("#3", BookEval.Mate(3).text())
        assertEquals("#-2", BookEval.Mate(-2).text())
    }
}
