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

    private fun results(white: Int, draws: Int, black: Int, rated: Int = 0, rating: Int = 0) =
        MoveCounts(0, 0, white + draws + black, white, draws, black, rated, rating)

    @Test
    fun percentsAlwaysAddUpTo100() {
        assertEquals(listOf(34, 33, 33), results(1, 1, 1).percents())
        assertEquals(listOf(17, 17, 66), results(1, 1, 4).percents())
        assertEquals(listOf(0, 0, 100), results(0, 0, 7).percents())
        assertEquals(emptyList(), results(0, 0, 0).percents())
        for (w in 0..12) for (d in 0..12) for (b in 1..12) assertEquals(100, results(w, d, b).percents().sum(), "$w $d $b")
    }

    @Test
    fun theTotalWeighsRatingsByTheirGames() {
        val total = listOf(results(3, 2, 1, rated = 3, rating = 2500), results(1, 0, 0, rated = 1, rating = 2300), results(0, 1, 0)).total()
        assertEquals(results(4, 3, 1, rated = 4, rating = 2450), total)
        assertEquals(0, emptyList<MoveCounts>().total().games)
    }

    @Test
    fun thousandsAreGrouped() {
        assertEquals(listOf("0", "999", "1,000", "863,790", "1,234,567"), listOf(0, 999, 1000, 863_790, 1_234_567).map(::grouped))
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
