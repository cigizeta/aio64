package io.github.cigizeta.aio64.games

import io.github.cigizeta.aio64.review.ReviewLevel
import io.github.cigizeta.aio64.review.StoredReview
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.Site
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReviewStoreTest {
    private val me = Account(Site.Lichess, "Alice")
    private val other = Account(Site.Lichess, "Bob")

    private fun db() = GamesDb(Files.createTempDirectory("aio64-review-test").resolve(GamesDb.FILE_NAME))

    private fun game(id: String, endedAt: Long = 1_000) = GameRecord(
        site = Site.Lichess,
        siteId = id,
        white = "Alice",
        black = "Bob",
        whiteRating = 1500,
        blackRating = 1500,
        result = "1-0",
        termination = "resignation",
        timeControl = "3d",
        rated = true,
        startedAt = 0,
        endedAt = endedAt,
        initialFen = null,
        moves = listOf("e2e4", "e7e5", "g1f3"),
    )

    @Test
    fun aReviewIsSavedReadAndReplaced() {
        db().use { db ->
            db.of(me).storeGame(game("g1"))
            assertNull(db.review(Site.Lichess, "g1"))

            val fast = StoredReview(ReviewLevel.FAST, 10, "bgi")
            assertTrue(db.saveReview(Site.Lichess, "g1", fast))
            assertEquals(fast, db.review(Site.Lichess, "g1"))

            val deep = StoredReview(ReviewLevel.DEEP, 20, "bbm")
            assertTrue(db.saveReview(Site.Lichess, "g1", deep))
            assertEquals(deep, db.review(Site.Lichess, "g1"))
        }
    }

    @Test
    fun noReviewForAGameNotStored() {
        db().use { db ->
            db.of(me).storeGame(game("g1"))
            assertFalse(db.saveReview(Site.Lichess, "nope", StoredReview(ReviewLevel.FAST, 1, "b")))
            assertFalse(db.saveReview(Site.ChessCom, "g1", StoredReview(ReviewLevel.FAST, 1, "b")))
            assertNull(db.review(Site.Lichess, "nope"))
        }
    }

    @Test
    fun bothCopiesOfAGameShareTheReview() {
        db().use { db ->
            db.of(me).storeGame(game("g1"))
            db.of(other).storeGame(game("g1"))
            val review = StoredReview(ReviewLevel.STANDARD, 5, "bbb")
            assertTrue(db.saveReview(Site.Lichess, "g1", review))

            // One account's copy gone: the other still has it.
            db.deleteAccount(me)
            assertEquals(review, db.review(Site.Lichess, "g1"))
        }
    }

    @Test
    fun aReviewGoesWithItsGame() {
        db().use { db ->
            db.of(me).storeGame(game("old", endedAt = 1))
            db.of(me).storeGame(game("new", endedAt = 2))
            db.saveReview(Site.Lichess, "old", StoredReview(ReviewLevel.STANDARD, 1, "bbb"))
            db.saveReview(Site.Lichess, "new", StoredReview(ReviewLevel.STANDARD, 1, "bbb"))

            assertEquals(1, db.keepMostRecent(me, 1))
            assertNull(db.review(Site.Lichess, "old"))

            db.deleteAccount(me)
            assertNull(db.review(Site.Lichess, "new"))
        }
    }
}
