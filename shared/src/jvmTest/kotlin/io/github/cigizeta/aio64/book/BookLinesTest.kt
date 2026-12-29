package io.github.cigizeta.aio64.book

import io.github.cigizeta.aio64.chess.Position
import kotlin.test.Test
import kotlin.test.assertEquals

class BookLinesTest {
    private val start = Position.start()

    /** A book of these games: the moves in UCI, and how many played them. */
    private fun bookOf(vararg games: Pair<String, Int>): GameBook {
        val counts = mutableMapOf<Pair<Long, Int>, Int>()
        for ((moves, times) in games) {
            var position = start
            for (uci in moves.split(' ')) {
                val move = position.moveFromUci(uci)!!
                val at = Polyglot.key(position) to Polyglot.encodeMove(position, move)
                counts[at] = (counts[at] ?: 0) + times
                position = position.play(move)
            }
        }
        val entries = counts.map { (at, n) -> MoveCounts(at.first, at.second, n, n, 0, 0) }
        return GameBook(GameBook.write(1, 1, entries.sortedWith(BOOK_ORDER)))
    }

    private val book = bookOf(
        "e2e4 e7e5 g1f3" to 100,
        "e2e4 c7c5 g1f3" to 80,
        "e2e4 c7c5 b1c3" to 30,
        "d2d4 d7d5" to 50,
        "a2a3" to 5,
    )

    private fun line(moves: String, shared: Int) = BookLine(moves.split(' '), shared)

    @Test
    fun theMostPlayedAlternativesOpenTheRows() {
        assertEquals(listOf(line("e4 c5 Nf3", 0)), bookLines(start, 1, 6, book::moves))
        assertEquals(
            listOf(line("e4 c5 Nf3", 0), line("e4 e5 Nf3", 1)),
            bookLines(start, 2, 6, book::moves),
        )
        // Beside each other when they begin alike, whenever they were added.
        assertEquals(
            listOf(line("e4 c5 Nf3", 0), line("e4 c5 Nc3", 2), line("e4 e5 Nf3", 1), line("d4 d5", 0)),
            bookLines(start, 4, 6, book::moves),
        )
    }

    @Test
    fun fewerRowsWhenTheBookHasNoMore() {
        assertEquals(5, bookLines(start, 10, 6, book::moves).size)
        assertEquals(emptyList(), bookLines(start.play(start.moveFromUci("h2h4")!!), 10, 6, book::moves))
    }

    @Test
    fun aLineEndsWithTheLastColumn() {
        assertEquals(
            listOf(line("e4 c5", 0), line("e4 e5", 1), line("d4 d5", 0), line("a3", 0)),
            bookLines(start, 10, 1, book::moves),
        )
        // Black to move: only Black's move is in the first column.
        val afterE4 = start.play(start.moveFromUci("e2e4")!!)
        assertEquals(listOf(line("c5", 0), line("e5", 0)), bookLines(afterE4, 10, 1, book::moves))
    }

    @Test
    fun anotherOrderOfTheSameMovesIsNoRow() {
        // 1. Nf3 d5 2. d4 is the position of 1. d4 d5 2. Nf3.
        val pooled = bookOf(
            "d2d4 d7d5 g1f3 g8f6" to 100,
            "d2d4 d7d5 g1f3 e7e6" to 60,
            "d2d4 g8f6" to 20,
            "g1f3 d7d5 d2d4 g8f6" to 30,
            "g1f3 g8f6" to 10,
            "a2a3" to 5,
        )
        // 1. Nf3 is still there, with the reply that leads elsewhere.
        assertEquals(
            listOf(
                line("d4 d5 Nf3 Nf6", 0), line("d4 d5 Nf3 e6", 3), line("d4 Nf6", 1),
                line("Nf3 Nf6", 0), line("a3", 0),
            ),
            bookLines(start, 10, 6, pooled::moves),
        )
        // The next most played takes the place of the one left out.
        assertEquals(3, bookLines(start, 3, 6, pooled::moves).size)
    }
}
