package io.github.cigizeta.aio64.games

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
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

            val again = StoredReview(20, "bbm", losses = "0 0 1234")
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
            db.saveReview(Site.Lichess, "new", StoredReview(1, "bgi", losses = "0 300 700"))
            val page = db.games(GameFilter(), listOf(me, other), 0, 10)
            assertEquals(listOf("new", "old"), page.map { it.siteId })
            assertEquals("bgi", page[0].reviewClasses)
            assertEquals("0 300 700", page[0].reviewLosses)
            assertNull(page[1].reviewClasses)
            assertNull(page[1].reviewLosses)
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
            val eval = Eval(cp = -35, mate = null, pv = listOf("a1a2", "h1h2"))
            db.saveEval(key, 20, "", eval)
            assertEquals(eval, db.eval(key, 16, ""))
            assertEquals(eval, db.eval(key, 20, ""))
            assertNull(db.eval(key, 24, ""))
            // The restricted moves are part of the key.
            assertNull(db.eval(key, 16, "a1a2"))
            val mate = Eval(cp = null, mate = 3, pv = listOf("a1b1"))
            db.saveEval(key, 20, "a1b1 a1b2", mate)
            assertEquals(mate, db.eval(key, 20, "a1b1 a1b2"))
        }
    }

    /** Results kept by node budget have no known depth: dropped, their table
     * made again. The saved reviews stay. */
    @Test
    fun oldEvalsAreDroppedAndReviewsKept() {
        val file = Files.createTempDirectory("aio64-review-test").resolve(GamesDb.FILE_NAME)
        val key = "8/8/8/8/8/8/8/K6k w - - 0"
        val conn = BundledSQLiteDriver().open(file.toString())
        conn.execSQL(
            "CREATE TABLE evals (fen TEXT NOT NULL, moves TEXT NOT NULL, nodes INTEGER NOT NULL, cp INTEGER, " +
                "mate INTEGER, pv TEXT NOT NULL, PRIMARY KEY (fen, moves, nodes)) WITHOUT ROWID",
        )
        conn.execSQL("INSERT INTO evals VALUES ('$key', '', 4000000, 35, NULL, 'a1a2')")
        conn.execSQL("CREATE TABLE reviews (game_id INTEGER PRIMARY KEY, reviewed_at INTEGER NOT NULL, classes TEXT NOT NULL)")
        conn.execSQL("INSERT INTO reviews VALUES (1, 10, 'bgi')")
        conn.close()
        GamesDb(file).use { db ->
            assertNull(db.eval(key, 16, ""))
            val eval = Eval(cp = 0, mate = null, pv = listOf("a1a2"))
            db.saveEval(key, 16, "", eval)
            assertEquals(eval, db.eval(key, 16, ""))
            // The first game stored gets ID 1: the old review is its own.
            db.of(me).storeGame(game("g1"))
            // Saved before the rules had versions.
            assertEquals(StoredReview(10, "bgi", rules = 0), db.review(Site.Lichess, "g1"))
            val again = StoredReview(20, "bbb", rules = 7)
            db.saveReview(Site.Lichess, "g1", again)
            assertEquals(again, db.review(Site.Lichess, "g1"))
        }
    }

    @Test
    fun aGameNeedsAMoveByEachSide() {
        db().use { db ->
            db.of(me).storeGame(game("none", endedAt = 3).copy(moves = emptyList()))
            db.of(me).storeGame(game("one", endedAt = 2).copy(moves = listOf("e2e4")))
            db.of(me).storeGame(game("two", endedAt = 1).copy(moves = listOf("e2e4", "e7e5")))
            assertFalse(db.enqueue(Site.Lichess, "none", 1))
            assertFalse(db.enqueue(Site.Lichess, "one", 2))
            assertTrue(db.enqueue(Site.Lichess, "two", 3))
            assertEquals(listOf(false, false, true), db.games(GameFilter(), listOf(me), 0, 10).map { it.reviewable })
        }
    }
}
