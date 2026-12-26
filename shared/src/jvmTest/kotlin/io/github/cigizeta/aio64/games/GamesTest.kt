package io.github.cigizeta.aio64.games

import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.Site
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GamesTest {
    private val lichessGame = """
        {"id":"abcd1234","rated":true,"variant":"standard","speed":"blitz","perf":"blitz",
         "createdAt":1700000000000,"lastMoveAt":1700000300000,"status":"mate","winner":"black",
         "players":{"white":{"user":{"name":"Alice"},"rating":1850},"black":{"user":{"name":"Bob"},"rating":1987}},
         "moves":"f3 e5 g4 Qh4#","clock":{"initial":180,"increment":2,"totalTime":260}}
    """.trimIndent().replace("\n", "")

    @Test
    fun manyFirstOpensAtOnce() {
        // A fresh install's first launch: several connections opening a new
        // file together met "database is locked".
        val file = Files.createTempDirectory("aio64-first-open-test").resolve(GamesDb.FILE_NAME)
        val failures = java.util.concurrent.ConcurrentLinkedQueue<Throwable>()
        val start = java.util.concurrent.CountDownLatch(1)
        val threads = List(8) {
            Thread {
                start.await()
                runCatching { GamesDb(file).use { it.setMeta("k", "v") } }.onFailure { failures += it }
            }.apply { start() }
        }
        start.countDown()
        threads.forEach { it.join() }
        assertTrue(failures.isEmpty(), failures.joinToString { it.toString() })
        GamesDb(file).use { assertEquals("v", it.meta("k")) }
    }

    @Test
    fun lichessFinishedGame() {
        val g = assertIs<Parsed.Game>(Lichess.parse(lichessGame)).record
        assertEquals("abcd1234", g.siteId)
        assertEquals("Alice", g.white)
        assertEquals(1987, g.blackRating)
        assertEquals("0-1", g.result)
        assertEquals("checkmate", g.termination)
        assertEquals("180+2", g.timeControl)
        assertTrue(g.rated)
        assertEquals(listOf("f2f3", "e7e5", "g2g4", "d8h4"), g.moves)
        assertNull(g.initialFen)
    }

    @Test
    fun lichessOngoingUnplayedVariantAndBroken() {
        assertEquals(
            Parsed.Ongoing("x1", 5L),
            Lichess.parse("""{"id":"x1","status":"started","createdAt":5}"""),
        )
        assertEquals(Parsed.Skipped("x2", aborted = true), Lichess.parse("""{"id":"x2","status":"aborted","createdAt":5}"""))
        assertEquals(
            Parsed.Skipped("x3", aborted = false),
            Lichess.parse("""{"id":"x3","status":"mate","variant":"chess960","createdAt":5,"lastMoveAt":6}"""),
        )
        assertIs<Parsed.Rejected>(Lichess.parse("not json"))
        assertIs<Parsed.Rejected>(
            Lichess.parse("""{"id":"x4","status":"resign","createdAt":5,"lastMoveAt":6,"moves":"e4 e4"}"""),
        )
    }

    @Test
    fun lichessDrawsAreClassified() {
        fun draw(moves: String) = assertIs<Parsed.Game>(
            Lichess.parse("""{"id":"d","status":"draw","createdAt":1,"lastMoveAt":2,"moves":"$moves"}"""),
        ).record.termination
        assertEquals("repetition", draw("Nf3 Nf6 Ng1 Ng8 Nf3 Nf6 Ng1 Ng8"))
        assertEquals("agreement", draw("e4 e5"))
    }

    @Test
    fun chessComGame() {
        val pgn = "[Event \"Live Chess\"]\n[UTCDate \"2026.11.01\"]\n[UTCTime \"10:20:30\"]\n[Result \"1-0\"]\n\n" +
            "1. e4 {[%clk 0:02:59.9]} 1... e5 {[%clk 0:02:58]} 2. Qh5 Nc6 3. Bc4 Nf6 4. Qxf7# 1-0"
        val json = """
            {"url":"https://www.chess.com/game/live/123456","pgn":${kotlinx.serialization.json.JsonPrimitive(pgn)},
             "time_control":"180+2","end_time":1761992500,"rated":true,"rules":"chess",
             "white":{"username":"Carol","rating":1500,"result":"win"},
             "black":{"username":"Dave","rating":1490,"result":"checkmated"}}
        """.trimIndent()
        val g = assertIs<Parsed.Game>(ChessCom.parse(json)).record
        assertEquals("live/123456", g.siteId)
        assertEquals("1-0", g.result)
        assertEquals("checkmate", g.termination)
        assertEquals("180+2", g.timeControl)
        assertEquals(1761992500_000L, g.endedAt)
        assertEquals(epochMillisUtc(2026, 11, 1, 10, 20, 30), g.startedAt)
        assertEquals(7, g.moves.size)
    }

    @Test
    fun chessComTimeControlsAndVariants() {
        assertEquals("3d", ChessCom.timeControl("1/259200"))
        assertEquals("600+0", ChessCom.timeControl("600"))
        assertEquals("-", ChessCom.timeControl(null))
        assertIs<Parsed.Skipped>(ChessCom.parse("""{"url":"https://www.chess.com/game/daily/9","rules":"chess960"}"""))
    }

    @Test
    fun chessComAbortedGamesAreSkipped() {
        val json = """
            {"url":"https://www.chess.com/game/live/155620601753","pgn":"[Result \"*\"]\n\n1. e4 *",
             "time_control":"180","end_time":1761992500,"rated":true,"rules":"chess",
             "white":{"username":"Carol","rating":1500,"result":"aborted"},
             "black":{"username":"Dave","rating":1490,"result":"aborted"}}
        """.trimIndent()
        assertEquals(Parsed.Skipped("live/155620601753", aborted = true), ChessCom.parse(json))
    }

    @Test
    fun epochMillis() {
        assertEquals(0L, epochMillisUtc(1970, 1, 1, 0, 0, 0))
        assertEquals(951_782_400_000L, epochMillisUtc(2000, 2, 29, 0, 0, 0))
    }

    @Test
    fun storesOnceKeepsSyncStateAndDeletes() {
        val file = Files.createTempDirectory("aio64-games-test").resolve(GamesDb.FILE_NAME)
        val account = Account(Site.Lichess, "Alice")
        val record = assertIs<Parsed.Game>(Lichess.parse(lichessGame)).record
        GamesDb(file).use { db ->
            val mine = db.of(account)
            assertTrue(mine.storeGame(record))
            assertFalse(mine.storeGame(record))
            assertEquals(1, db.countGames(account))
            mine.addPending("p1", 1)
            assertEquals(listOf("p1"), mine.pendingIds())
            mine.deletePending("p1")
            assertEquals(emptyList(), mine.pendingIds())
            mine.lichessCursor = 42
        }
        GamesDb(file).use { db ->
            // Usernames match ignoring case, as on the sites.
            val again = Account(Site.Lichess, "alice")
            assertEquals(42, db.of(again).lichessCursor)
            assertEquals(1, db.countGames(again))
            db.deleteAccount(account)
            assertEquals(0, db.countGames(account))
            assertNull(db.game(account, record.siteId))
        }
    }
}
