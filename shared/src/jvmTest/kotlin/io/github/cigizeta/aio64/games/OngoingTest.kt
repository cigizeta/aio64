package io.github.cigizeta.aio64.games

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.chess.START_FEN
import io.github.cigizeta.aio64.lichess.OngoingGame
import io.github.cigizeta.aio64.lichess.Player
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.Site
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class OngoingTest {
    private val me = Account(Site.Lichess, "Alice")

    private fun ongoing(id: String, myTurn: Boolean, seconds: Long?, opponent: String = "Bob") = OngoingGame(
        gameId = id,
        myColor = Color.WHITE,
        opponent = Player(opponent, 1900),
        isMyTurn = myTurn,
        secondsLeft = seconds,
        fen = START_FEN,
        lastMove = null,
        rated = true,
    )

    private fun db() = GamesDb(Files.createTempDirectory("aio64-ongoing-test").resolve(GamesDb.FILE_NAME))

    @Test
    fun ongoingGamesNeverReachAllGamesOrTheExplorer() {
        db().use { db ->
            db.of(me).saveOngoing(ongoing("g1", myTurn = true, seconds = 1000, opponent = "Bob"))
            assertEquals(1, db.of(me).ongoing().size)

            assertEquals(0, db.countGames(me))
            assertTrue(db.games(GameFilter(), listOf(me), 0, 100).isEmpty())
            assertTrue(db.opponents("Bob", listOf(me), 10).isEmpty())
            val start = Position.fromFen(START_FEN)!!.zobrist
            assertTrue(db.gamesAt(start, listOf(me), 10).isEmpty())
        }
    }

    @Test
    fun theReadTimeIsKeptWithTheListedMark() {
        db().use { db ->
            val mine = db.of(me)
            assertEquals(null, mine.ongoingReadAt)
            assertFalse(mine.listedOngoing)

            mine.ongoingReadAt = 1_766_500_000_000
            assertEquals(1_766_500_000_000, mine.ongoingReadAt)
            assertTrue(mine.listedOngoing)

            // Marked before read times were kept: listed, time unknown.
            mine.listedOngoing = true
            assertEquals(null, mine.ongoingReadAt)
            assertTrue(mine.listedOngoing)
        }
    }

    @Test
    fun myRatingIsKept() {
        db().use { db ->
            db.of(me).saveOngoing(ongoing("g1", myTurn = true, seconds = 1).copy(myRating = 2200))
            assertEquals(2200, db.of(me).ongoing().single().myRating)
        }
    }

    @Test
    fun anOlderFileGainsMyRatingAndKeepsItsGames() {
        val file = Files.createTempDirectory("aio64-ongoing-test").resolve(GamesDb.FILE_NAME)
        // The tables as they were before the column, with one game.
        val old = BundledSQLiteDriver().open(file.toString())
        old.execSQL(
            "CREATE TABLE accounts (id INTEGER PRIMARY KEY, site TEXT NOT NULL, username TEXT NOT NULL COLLATE NOCASE, " +
                "lichess_cursor INTEGER NOT NULL DEFAULT 0, UNIQUE (site, username))",
        )
        old.execSQL(
            "CREATE TABLE ongoing (account_id INTEGER NOT NULL REFERENCES accounts (id) ON DELETE CASCADE, " +
                "site_id TEXT NOT NULL, my_color TEXT NOT NULL, opponent TEXT NOT NULL, opponent_rating INTEGER, " +
                "rated INTEGER NOT NULL, is_my_turn INTEGER NOT NULL, seconds_left INTEGER, fen TEXT NOT NULL, " +
                "last_move TEXT, PRIMARY KEY (account_id, site_id)) WITHOUT ROWID",
        )
        old.execSQL("INSERT INTO accounts (id, site, username) VALUES (1, '${Site.Lichess.key}', 'Alice')")
        old.execSQL("INSERT INTO ongoing VALUES (1, 'g1', 'white', 'Bob', 1900, 1, 1, 1000, '$START_FEN', NULL)")
        old.close()

        GamesDb(file).use { db ->
            val mine = db.of(me)
            assertEquals(ongoing("g1", myTurn = true, seconds = 1000), mine.ongoing().single())
            mine.saveOngoing(ongoing("g1", myTurn = true, seconds = 1000).copy(myRating = 2200))
            assertEquals(2200, mine.ongoing().single().myRating)
        }
    }

    @Test
    fun myTurnFirstThenLeastTimeUnlimitedLast() {
        db().use { db ->
            val mine = db.of(me)
            mine.saveOngoing(ongoing("waiting", myTurn = false, seconds = 10))
            mine.saveOngoing(ongoing("unlimited", myTurn = true, seconds = null))
            mine.saveOngoing(ongoing("slow", myTurn = true, seconds = 90_000))
            mine.saveOngoing(ongoing("urgent", myTurn = true, seconds = 600))
            assertEquals(listOf("urgent", "slow", "unlimited", "waiting"), mine.ongoing().map { it.gameId })

            // Saved again with new data: updated, not duplicated.
            mine.saveOngoing(ongoing("waiting", myTurn = true, seconds = 5))
            assertEquals("waiting", mine.ongoing().first().gameId)
            assertEquals(4, mine.ongoing().size)
            mine.deleteOngoing("waiting")
            assertEquals(3, mine.ongoing().size)
        }
    }

    @Test
    fun finishMovesTheGameToAllGames() {
        db().use { db ->
            val mine = db.of(me)
            mine.saveOngoing(ongoing("g1", myTurn = false, seconds = 1000))
            mine.addPending("g1", 1)
            val record = GameRecord(
                site = Site.Lichess, siteId = "g1", white = "Alice", black = "Bob",
                whiteRating = 1800, blackRating = 1900, result = "1-0", termination = "resignation",
                timeControl = "3d", rated = true, startedAt = 1, endedAt = 2, initialFen = null,
                moves = listOf("e2e4", "e7e5"),
            )
            assertTrue(mine.finish(record))
            assertTrue(mine.ongoing().isEmpty())
            assertTrue(mine.pendingIds().isEmpty())
            assertNotNull(db.game(me, "g1"))
            assertEquals(1, db.games(GameFilter(), listOf(me), 0, 100).size)
            // Its positions are indexed now that it has ended.
            val start = Position.fromFen(START_FEN)!!.zobrist
            assertEquals(1, db.gamesAt(start, listOf(me), 10).size)
            // Finishing twice stores it once.
            assertFalse(mine.finish(record))
        }
    }

    @Test
    fun deletingTheAccountDeletesItsOngoingGames() {
        db().use { db ->
            db.of(me).saveOngoing(ongoing("g1", myTurn = true, seconds = 1))
            db.deleteAccount(me)
            assertTrue(db.of(me).ongoing().isEmpty())
        }
    }
}
