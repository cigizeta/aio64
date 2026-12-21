package io.github.cigizeta.aio64.games

import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.Site
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ExplorerTest {
    private fun record(id: String, white: String, black: String, result: String, endedAt: Long, vararg moves: String) = GameRecord(
        site = Site.Lichess, siteId = id, white = white, black = black, whiteRating = null, blackRating = null,
        result = result, termination = "resignation", timeControl = "180+2", rated = true, startedAt = null,
        endedAt = endedAt, initialFen = null, moves = moves.toList(),
    )

    private fun after(vararg uci: String): Position {
        var p = Position.start()
        for (u in uci) p = p.play(p.moveFromUci(u)!!)
        return p
    }

    @Test
    fun gamesReachingAPosition() {
        val file = Files.createTempDirectory("aio64-explorer-test").resolve(GamesDb.FILE_NAME)
        val me = Account(Site.Lichess, "me")
        GamesDb(file).use { db ->
            val mine = db.of(me)
            mine.storeGame(record("g1", "me", "a", "1-0", 1, "e2e4", "e7e5"))
            mine.storeGame(record("g2", "b", "me", "0-1", 2, "e2e4", "c7c5"))
            mine.storeGame(record("g3", "me", "c", "1/2-1/2", 3, "e2e4", "e7e5", "g1f3"))
            // Knights out and back: the start position occurs twice in this game.
            mine.storeGame(record("g4", "me", "d", "1-0", 4, "g1f3", "g8f6", "f3g1", "f6g8", "e2e4"))
            val accounts = listOf(me)

            // The start position occurs twice in g4, but g4 is listed once.
            assertEquals(listOf("g4", "g3", "g2", "g1"), db.gamesAt(Position.start().zobrist, accounts, 10).map { it.game.siteId })
            // The limit keeps the newest.
            assertEquals(listOf("g4", "g3"), db.gamesAt(Position.start().zobrist, accounts, 2).map { it.game.siteId })

            val afterE4 = after("e2e4").zobrist
            // Games reaching 1. e4, newest first, each once, at its first ply
            // there. g4 reaches it by transposition, at its last ply.
            val at = db.gamesAt(afterE4, accounts, 10)
            assertEquals(listOf("g4", "g3", "g2", "g1"), at.map { it.game.siteId })
            assertEquals(listOf(5, 1, 1, 1), at.map { it.ply })
        }
    }

    @Test
    fun aGameBetweenTwoFollowedAccountsIsListedOnce() {
        val file = Files.createTempDirectory("aio64-dedupe-test").resolve(GamesDb.FILE_NAME)
        val me = Account(Site.Lichess, "me")
        val friend = Account(Site.Lichess, "friend")
        GamesDb(file).use { db ->
            // Stored once per account, as each account's sync finds it.
            db.of(me).storeGame(record("g1", "me", "friend", "1-0", 1, "e2e4", "e7e5"))
            db.of(friend).storeGame(record("g1", "me", "friend", "1-0", 1, "e2e4", "e7e5"))
            db.of(friend).storeGame(record("g2", "friend", "x", "0-1", 2, "e2e4"))
            val accounts = listOf(me, friend)

            assertEquals(listOf("g2", "g1"), db.gamesAt(after("e2e4").zobrist, accounts, 10).map { it.game.siteId })
            assertEquals(listOf("g2", "g1"), db.games(GameFilter(), accounts, 0, 10).map { it.siteId })
            // One account alone still sees its copy.
            assertEquals(listOf("g1"), db.gamesAt(after("e2e4").zobrist, listOf(me), 10).map { it.game.siteId })
        }
    }

    @Test
    fun openingNamesFromTheBundledFiles() {
        val sicilian = assertNotNull(ResourceOpenings.name(after("e2e4", "c7c5").zobrist))
        assertEquals("B20", sicilian.first)
        assertTrue(sicilian.second.startsWith("Sicilian Defense"), sicilian.second)
    }

    /** What the Android build packs says the same as the original files. */
    @Test
    fun openingNamesAreWrittenAndReadBack() {
        val names = ResourceOpenings.replayAll()
        assertTrue(names.size > 3000, "names: ${names.size}")
        assertEquals(names, ResourceOpenings.read(ResourceOpenings.write(names)))
    }
}
