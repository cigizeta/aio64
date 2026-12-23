package io.github.cigizeta.aio64.review

import io.github.cigizeta.aio64.games.GameRecord
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.Site
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ReviewNoticeTest {
    private val record = GameRecord(
        site = Site.Lichess, siteId = "g1", white = "Alice", black = "Bob", whiteRating = 1500, blackRating = 1500,
        result = "1-0", termination = "resignation", timeControl = "3d", rated = true,
        startedAt = 0, endedAt = 1_000, initialFen = null, moves = listOf("e2e4"),
    )

    @Test
    fun theFollowedPlayerComesFirst() {
        val (title, text) = reviewReadyText(record, listOf(Account(Site.Lichess, "bob")))
        assertEquals("Review ready", title)
        assertTrue(text.startsWith("Bob vs Alice, "), text)
    }

    @Test
    fun whiteFirstWhenBothOrNeitherAreFollowed() {
        assertTrue(reviewReadyText(record, emptyList()).second.startsWith("Alice vs Bob, "))
        val both = listOf(Account(Site.Lichess, "Alice"), Account(Site.Lichess, "Bob"))
        assertTrue(reviewReadyText(record, both).second.startsWith("Alice vs Bob, "))
        // The same name on another site is someone else.
        assertTrue(reviewReadyText(record, listOf(Account(Site.ChessCom, "Bob"))).second.startsWith("Alice vs Bob, "))
    }
}
