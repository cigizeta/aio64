package io.github.cigizeta.aio64.games

import io.github.cigizeta.aio64.engine.Wdl
import io.github.cigizeta.aio64.review.Eval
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

            val first = StoredReview(10, "bgi")
            assertTrue(db.saveReview(Site.Lichess, "g1", first))
            assertEquals(first, db.review(Site.Lichess, "g1"))

            val again = StoredReview(20, "bbm")
            assertTrue(db.saveReview(Site.Lichess, "g1", again))
            assertEquals(again, db.review(Site.Lichess, "g1"))
        }
    }

    @Test
    fun noReviewForAGameNotStored() {
        db().use { db ->
            db.of(me).storeGame(game("g1"))
            assertFalse(db.saveReview(Site.Lichess, "nope", StoredReview(1, "b")))
            assertFalse(db.saveReview(Site.ChessCom, "g1", StoredReview(1, "b")))
            assertNull(db.review(Site.Lichess, "nope"))
        }
    }

    @Test
    fun bothCopiesOfAGameShareTheReview() {
        db().use { db ->
            db.of(me).storeGame(game("g1"))
            db.of(other).storeGame(game("g1"))
            val review = StoredReview(5, "bbb")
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
            db.saveReview(Site.Lichess, "old", StoredReview(1, "bbb"))
            db.saveReview(Site.Lichess, "new", StoredReview(1, "bbb"))

            assertEquals(1, db.keepMostRecent(me, 1))
            assertNull(db.review(Site.Lichess, "old"))

            db.deleteAccount(me)
            assertNull(db.review(Site.Lichess, "new"))
        }
    }

    @Test
    fun aPagesSummariesCarryTheirReview() {
        db().use { db ->
            db.of(me).storeGame(game("old", endedAt = 1))
            db.of(me).storeGame(game("new", endedAt = 2))
            // Both players followed: two copies, still one row with the review.
            db.of(other).storeGame(game("new", endedAt = 2))
            db.saveReview(Site.Lichess, "new", StoredReview(1, "bgi"))
            val page = db.games(GameFilter(), listOf(me, other), 0, 10)
            assertEquals(listOf("new", "old"), page.map { it.siteId })
            assertEquals("bgi", page[0].reviewClasses)
            assertNull(page[1].reviewClasses)
        }
    }

    @Test
    fun theQueueIsFirstInFirstOut() {
        db().use { db ->
            db.of(me).storeGame(game("a"))
            db.of(me).storeGame(game("b"))
            assertTrue(db.enqueue(Site.Lichess, "b", 1))
            assertTrue(db.enqueue(Site.Lichess, "a", 2))
            // Queued once only, and only stored games.
            assertFalse(db.enqueue(Site.Lichess, "b", 3))
            assertFalse(db.enqueue(Site.Lichess, "nope", 4))
            assertEquals(listOf(Site.Lichess to "b", Site.Lichess to "a"), db.queue())

            db.dequeue(Site.Lichess, "b")
            assertEquals(listOf(Site.Lichess to "a"), db.queue())
        }
    }

    @Test
    fun aDeeperEvalAnswersAShallowerRequest() {
        db().use { db ->
            val key = "8/8/8/8/8/8/8/K6k w - - 0"
            val eval = Eval(Wdl(100, 800, 100), listOf("a1a2", "h1h2"))
            db.saveEval(key, 4_000_000, "", eval)
            assertEquals(eval, db.eval(key, 2_000_000, ""))
            assertEquals(eval, db.eval(key, 4_000_000, ""))
            assertNull(db.eval(key, 8_000_000, ""))
            // The restricted moves are part of the key.
            assertNull(db.eval(key, 2_000_000, "a1a2"))
            db.saveEval(key, 4_000_000, "a1b1 a1b2", eval)
            assertEquals(eval, db.eval(key, 4_000_000, "a1b1 a1b2"))
        }
    }
}
