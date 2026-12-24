package io.github.cigizeta.aio64.games

import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.Site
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
    fun daysPerMoveInEachSitesOwnWord() {
        val lichess = game("me", "bob", "1-0").copy(speed = Speed.Daily)
        assertEquals("Lichess · Correspondence", lichess.toLine().where)
        assertEquals("Chess.com · Daily", lichess.copy(account = Account(Site.ChessCom, "Me")).toLine().where)
        assertEquals("Lichess · Blitz", lichess.copy(speed = Speed.Blitz).toLine().where)
    }

    @Test
    fun followedAccountsAreBoldAndOnlyASingleOneGetsTheSquare() {
        val followed = listOf(Account(Site.Lichess, "Me"), Account(Site.Lichess, "Friend"), Account(Site.ChessCom, "bob"))
        val both = game("me", "friend", "1-0").toLine(followed)
        assertEquals(true, both.whiteIsYou)
        assertEquals(true, both.blackIsYou)
        assertEquals(null, both.mine)
        // bob is followed on Chess.com only: on Lichess a stranger.
        val one = game("bob", "friend", "1-0").toLine(followed)
        assertEquals(false, one.whiteIsYou)
        assertEquals(true, one.blackIsYou)
        assertEquals(Outcome.Lost, one.mine)
    }
}
