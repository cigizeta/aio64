package io.github.cigizeta.mentes.games

import io.github.cigizeta.mentes.chess.Position
import io.github.cigizeta.mentes.chess.START_FEN
import io.github.cigizeta.mentes.settings.Account
import io.github.cigizeta.mentes.settings.Site
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull

class AllGamesTest {
    private fun play(vararg uci: String): Position {
        var p = Position.start()
        for (u in uci) p = p.play(p.moveFromUci(u)!!)
        return p
    }

    @Test
    fun zobristTranspositionsAndDifferences() {
        // 1. Nf3 Nf6 2. Nc3 vs 1. Nc3 Nf6 2. Nf3: same position.
        assertEquals(play("g1f3", "g8f6", "b1c3").zobrist, play("b1c3", "g8f6", "g1f3").zobrist)
        // Side to move matters.
        assertNotEquals(Position.start().zobrist, Position.fromFen(START_FEN.replace(" w ", " b "))!!.zobrist)
        // An en passant square no pawn can use is ignored: 1. e4 equals the
        // same placement given without the square.
        val afterE4 = play("e2e4")
        val noEp = Position.fromFen("rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1")!!
        assertEquals(afterE4.zobrist, noEp.zobrist)
        // A usable one counts.
        val usable = Position.fromFen("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 2")!!
        val unusable = Position.fromFen("4k3/8/8/3pP3/8/8/8/4K3 w - - 0 2")!!
        assertNotEquals(usable.zobrist, unusable.zobrist)
    }

    @Test
    fun speeds() {
        assertEquals(Speed.Bullet, speedOf("60+0"))
        assertEquals(Speed.Bullet, speedOf("120+1"))
        assertEquals(Speed.Blitz, speedOf("180+2"))
        assertEquals(Speed.Rapid, speedOf("600+0"))
        assertEquals(Speed.Classical, speedOf("1800+20"))
        assertEquals(Speed.Daily, speedOf("3d"))
        assertEquals(Speed.Daily, speedOf("-"))
    }

    @Test
    fun dates() {
        assertEquals("1970-01-01", isoDate(0))
        assertEquals("2000-02-29", isoDate(951_782_400_000L))
        assertEquals(951_782_400_000L, parseIsoDate("2000-02-29"))
        assertEquals(null, parseIsoDate("29/02/2000"))
    }

    private fun record(id: String, white: String, black: String, result: String, endedAt: Long, tc: String = "180+2") = GameRecord(
        site = Site.Lichess, siteId = id, white = white, black = black, whiteRating = 1500, blackRating = 1500,
        result = result, termination = "resignation", timeControl = tc, rated = true, startedAt = endedAt - 1,
        endedAt = endedAt, initialFen = null, moves = listOf("e2e4", "e7e5"),
    )

    @Test
    fun filtersFromTheAccountsSide() {
        val dir = Files.createTempDirectory("mentes-allgames-test")
        val me = Account(Site.Lichess, "me")
        AccountDb(me, dir).use { db ->
            db.storeGame(record("g1", "me", "Bob", "1-0", 1000))
            db.storeGame(record("g2", "Carol", "me", "1-0", 2000))
            db.storeGame(record("g3", "me", "Bobby", "1/2-1/2", 3000, tc = "600+0"))

            assertEquals(listOf("g3", "g2", "g1"), db.games(GameFilter(), 10).map { it.siteId })
            assertEquals(listOf("g1"), db.games(GameFilter(outcome = Outcome.Won), 10).map { it.siteId })
            assertEquals(listOf("g2"), db.games(GameFilter(outcome = Outcome.Lost), 10).map { it.siteId })
            assertEquals(listOf("g2"), db.games(GameFilter(playedWhite = false), 10).map { it.siteId })
            assertEquals(listOf("g3", "g1"), db.games(GameFilter(opponent = "bob"), 10).map { it.siteId })
            assertEquals(listOf("g3"), db.games(GameFilter(speed = Speed.Rapid), 10).map { it.siteId })
            assertEquals(listOf("g2"), db.games(GameFilter(from = 1500, to = 2500), 10).map { it.siteId })

            val loaded = assertNotNull(db.game("g2"))
            assertEquals(listOf("e2e4", "e7e5"), loaded.moves)
        }
    }
}
