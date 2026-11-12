package io.github.cigizeta.mentes.games

import io.github.cigizeta.mentes.settings.Account
import io.github.cigizeta.mentes.settings.Site
import kotlin.test.Test
import kotlin.test.assertEquals

class GameLineTest {
    @Test
    fun pgnDatesAsFarAsKnown() {
        assertEquals("2024-05-12", pgnDate("2024.05.12"))
        assertEquals("2024-05", pgnDate("2024.05.??"))
        assertEquals("2024", pgnDate("2024.??.??"))
        assertEquals("", pgnDate("????.??.??"))
        assertEquals("", pgnDate(null))
    }

    private fun game(white: String, black: String, result: String) = GameSummary(
        account = Account(Site.Lichess, "Me"),
        siteId = "x", white = white, black = black, whiteRating = 1800, blackRating = 1900,
        result = result, termination = "resignation", speed = Speed.entries.first(), rated = true,
        endedAt = 0L, thematic = false,
    )

    @Test
    fun yourResultFromYourSide() {
        assertEquals(Outcome.Won, game("me", "bob", "1-0").toLine().mine)
        assertEquals(Outcome.Lost, game("bob", "me", "1-0").toLine().mine)
        assertEquals(Outcome.Won, game("bob", "me", "0-1").toLine().mine)
        assertEquals(Outcome.Drawn, game("bob", "me", "1/2-1/2").toLine().mine)
        val line = game("bob", "me", "1-0").toLine()
        assertEquals(false, line.whiteIsYou)
        assertEquals(true, line.blackIsYou)
    }

    @Test
    fun masterGamesAreNotYours() {
        val line = MasterGame("00", "A", "B", 2700, null, "1-0", "2024.??.??", "Event", 0).toLine()
        assertEquals(null, line.mine)
        assertEquals("2024", line.date)
        assertEquals("Event", line.where)
    }
}
