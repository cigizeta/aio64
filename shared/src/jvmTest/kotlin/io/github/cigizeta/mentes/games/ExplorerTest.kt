package io.github.cigizeta.mentes.games

import io.github.cigizeta.mentes.chess.Position
import io.github.cigizeta.mentes.settings.Account
import io.github.cigizeta.mentes.settings.Site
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
    fun movesAndGamesFromAPosition() {
        val dir = Files.createTempDirectory("mentes-explorer-test")
        val me = Account(Site.Lichess, "me")
        AccountDb(me, dir).use { db ->
            db.storeGame(record("g1", "me", "a", "1-0", 1, "e2e4", "e7e5"))
            db.storeGame(record("g2", "b", "me", "0-1", 2, "e2e4", "c7c5"))
            db.storeGame(record("g3", "me", "c", "1/2-1/2", 3, "e2e4", "e7e5", "g1f3"))
            // Knights out and back: the start position occurs twice in this game.
            db.storeGame(record("g4", "me", "d", "1-0", 4, "g1f3", "g8f6", "f3g1", "f6g8", "e2e4"))

            val start = Position.start().zobrist
            val fromStart = db.moveStats(start).associateBy { it.uci }
            // g4 counts once for each move it played from the start (g1f3 and e2e4).
            assertEquals(MoveStat("e2e4", 2, 1, 1), fromStart["e2e4"])
            assertEquals(MoveStat("g1f3", 1, 0, 0), fromStart["g1f3"])

            val afterE4 = after("e2e4").zobrist
            val replies = db.moveStats(afterE4).associateBy { it.uci }
            assertEquals(MoveStat("e7e5", 1, 1, 0), replies["e7e5"])
            assertEquals(MoveStat("c7c5", 0, 0, 1), replies["c7c5"])

            // Games reaching 1. e4, newest first, each once, at its first ply
            // there. g4 reaches it by transposition, at its last ply.
            val at = db.gamesAt(afterE4, 10)
            assertEquals(listOf("g4", "g3", "g2", "g1"), at.map { it.game.siteId })
            assertEquals(listOf(5, 1, 1, 1), at.map { it.ply })
        }
    }

    @Test
    fun openingNamesFromTheBundledFiles() {
        val sicilian = assertNotNull(ResourceOpenings.name(after("e2e4", "c7c5").zobrist))
        assertEquals("B20", sicilian.first)
        assertTrue(sicilian.second.startsWith("Sicilian Defense"), sicilian.second)
    }
}
