package io.github.cigizeta.aio64.book

import io.github.cigizeta.aio64.chess.Position
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class GameBookTest {
    private val start = Position.start()
    private val afterE4 = start.play(start.moveFromUci("e2e4")!!)

    private fun counts(position: Position, uci: String, games: Int) = MoveCounts(
        key = Polyglot.key(position),
        move = Polyglot.encodeMove(position, position.moveFromUci(uci)!!),
        games = games, white = games / 2, draws = 3, black = 2, rated = games - 1, rating = 2478,
    )

    private val d4 = counts(start, "d2d4", 400)
    private val e4 = counts(start, "e2e4", 100_000)
    private val c5 = counts(afterE4, "c7c5", 70)
    private val bytes = GameBook.write(10, 123_456, listOf(d4, e4, c5).sortedWith(BOOK_ORDER))

    @Test
    fun writtenMovesAreReadBackTheMostPlayedFirst() {
        val book = GameBook(bytes)
        assertEquals(10, book.minGames)
        assertEquals(123_456, book.games)
        assertEquals(listOf(e4, d4), book.moves(start).map { it.second })
        assertEquals(listOf("e2e4", "d2d4"), book.moves(start).map { it.first.uci })
        assertEquals(listOf(c5), book.moves(afterE4).map { it.second })
        val absent = start.play(start.moveFromUci("a2a3")!!)
        assertEquals(emptyList(), book.moves(absent))
        assertEquals(emptyList(), GameBook(GameBook.write(10, 0, emptyList())).moves(start))
    }

    @Test
    fun damagedAndForeignFilesAreRefused() {
        assertFailsWith<BookFormatException> { GameBook("no".encodeToByteArray()) }
        assertFailsWith<BookFormatException> { GameBook("NOPE and more bytes than a header".encodeToByteArray()) }
        assertFailsWith<BookFormatException> { GameBook(bytes.copyOf(bytes.size - 1)) }
        // The engine book's version.
        assertFailsWith<BookFormatException> { GameBook(bytes.copyOf().also { it[4] = 1 }) }
    }
}
