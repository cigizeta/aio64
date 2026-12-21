package io.github.cigizeta.aio64.games

import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.chess.START_FEN
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.Site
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
        val file = Files.createTempDirectory("aio64-allgames-test").resolve(GamesDb.FILE_NAME)
        val me = Account(Site.Lichess, "me")
        GamesDb(file).use { db ->
            val mine = db.of(me)
            mine.storeGame(record("g1", "me", "Bob", "1-0", 1000))
            mine.storeGame(record("g2", "Carol", "me", "1-0", 2000))
            mine.storeGame(record("g3", "me", "Bobby", "1/2-1/2", 3000, tc = "600+0"))
            fun ids(filter: GameFilter) = db.games(filter, listOf(me), 0, 10).map { it.siteId }

            assertEquals(listOf("g3", "g2", "g1"), ids(GameFilter()))
            assertEquals(listOf("g1"), ids(GameFilter(outcomes = setOf(Outcome.Won))))
            assertEquals(listOf("g2"), ids(GameFilter(outcomes = setOf(Outcome.Lost))))
            assertEquals(listOf("g3", "g1"), ids(GameFilter(outcomes = setOf(Outcome.Won, Outcome.Drawn))))
            assertEquals(listOf("g2"), ids(GameFilter(playedWhite = setOf(false))))
            // Both colors: no restriction.
            assertEquals(listOf("g3", "g2", "g1"), ids(GameFilter(playedWhite = setOf(true, false))))
            assertEquals(listOf("g3", "g1"), ids(GameFilter(opponent = "bob")))
            assertEquals(listOf("g3"), ids(GameFilter(speeds = setOf(Speed.Rapid))))
            assertEquals(listOf("g3", "g2", "g1"), ids(GameFilter(speeds = setOf(Speed.Rapid, Speed.Blitz))))
            assertEquals(listOf("g2"), ids(GameFilter(from = 1500, to = 2500)))

            val loaded = assertNotNull(db.game(me, "g2"))
            assertEquals(listOf("e2e4", "e7e5"), loaded.moves)
        }
    }

    @Test
    fun opponentSuggestionsAndExactPick() {
        val file = Files.createTempDirectory("aio64-opponents-test").resolve(GamesDb.FILE_NAME)
        val me = Account(Site.Lichess, "me")
        val alsoMe = Account(Site.Lichess, "Bobcat")
        val onChessCom = Account(Site.ChessCom, "carl")
        GamesDb(file).use { db ->
            db.of(me).storeGame(record("g1", "me", "Bob", "1-0", 1))
            db.of(me).storeGame(record("g2", "BOB", "me", "0-1", 2))
            db.of(me).storeGame(record("g3", "me", "Bobby", "1-0", 3))
            // Your other Lichess account, as an opponent: never suggested.
            db.of(alsoMe)
            db.of(me).storeGame(record("g4", "me", "Bobcat", "1-0", 4))
            // The same name on Chess.com: another person, another suggestion.
            db.of(onChessCom).storeGame(record("c1", "carl", "bob", "1-0", 5).copy(site = Site.ChessCom))
            val accounts = listOf(me, alsoMe, onChessCom)

            val found = db.opponents("bo", accounts, 10)
            assertEquals(
                listOf(Site.Lichess to 2, Site.ChessCom to 1, Site.Lichess to 1),
                found.map { it.site to it.games },
            )
            assertEquals(listOf("bob", "bob", "bobby"), found.map { it.name.lowercase() })
            assertEquals(1, db.opponents("bo", accounts, 1).size)

            // Picked: exactly Bob on Lichess (any case), not Bobby, not Chess.com's bob.
            val exact = GameFilter(opponent = "bob", opponentSite = Site.Lichess)
            assertEquals(listOf("g2", "g1"), db.games(exact, accounts, 0, 10).map { it.siteId })
            // Typed: "contains", both sites (and any name, Bobcat included).
            assertEquals(listOf("c1", "g4", "g3", "g2", "g1"), db.games(GameFilter(opponent = "bob"), accounts, 0, 10).map { it.siteId })
        }
    }

    @Test
    fun keepsTheMostRecentGames() {
        val file = Files.createTempDirectory("aio64-keep-test").resolve(GamesDb.FILE_NAME)
        val me = Account(Site.Lichess, "me")
        val other = Account(Site.Lichess, "other")
        GamesDb(file).use { db ->
            (1..5).forEach { db.of(me).storeGame(record("g$it", "me", "Bob", "1-0", it * 1000L)) }
            db.of(other).storeGame(record("o1", "other", "Bob", "1-0", 1))
            assertEquals(2, db.keepMostRecent(me, 3))
            assertEquals(listOf("g5", "g4", "g3"), db.games(GameFilter(), listOf(me), 0, 10).map { it.siteId })
            // The removed games' positions go too; the other account is untouched.
            assertEquals(listOf("g5", "g4", "g3"), db.gamesAt(Position.start().zobrist, listOf(me), 10).map { it.game.siteId })
            assertEquals(1, db.countGames(other))
            assertEquals(0, db.keepMostRecent(me, 3))
        }
    }

    @Test
    fun accountsInOneFile() {
        val file = Files.createTempDirectory("aio64-accounts-test").resolve(GamesDb.FILE_NAME)
        val me = Account(Site.Lichess, "me")
        val alt = Account(Site.Lichess, "alt")
        GamesDb(file).use { db ->
            db.of(me).storeGame(record("g1", "me", "Bob", "1-0", 1000))
            db.of(alt).storeGame(record("g2", "alt", "Carol", "0-1", 2000))
            db.of(me).storeGame(record("g3", "Dan", "me", "0-1", 3000))
            // A game between the two accounts: stored once per account,
            // listed once.
            db.of(me).storeGame(record("g4", "me", "alt", "1-0", 4000))
            db.of(alt).storeGame(record("g4", "me", "alt", "1-0", 4000))
            val both = listOf(me, alt)
            fun ids(filter: GameFilter, offset: Int = 0, limit: Int = 10) =
                db.games(filter, both, offset, limit).map { it.siteId }

            // Newest first across accounts, with exact paging.
            assertEquals(listOf("g4", "g3", "g2", "g1"), ids(GameFilter()))
            assertEquals(listOf("g2", "g1"), ids(GameFilter(), offset = 2, limit = 2))
            // The account filter, and each account's own side.
            assertEquals(listOf("g4", "g2"), ids(GameFilter(accounts = setOf(alt))))
            assertEquals(listOf("g4", "g3", "g1"), ids(GameFilter(accounts = setOf(me), outcomes = setOf(Outcome.Won))))
            assertEquals(listOf("g4", "g2"), ids(GameFilter(accounts = setOf(alt), outcomes = setOf(Outcome.Lost))))
            // Only the accounts in Settings are listed.
            assertEquals(listOf("g4", "g3", "g1"), db.games(GameFilter(), listOf(me), 0, 10).map { it.siteId })
            assertEquals(emptyList(), db.games(GameFilter(), emptyList(), 0, 10))

            // Deleting one account keeps the other's games, the shared one included.
            db.deleteAccount(me)
            assertEquals(listOf("g4", "g2"), ids(GameFilter()))
            assertEquals(0, db.countGames(me))
            assertEquals(emptyList(), db.gamesAt(Position.start().zobrist, listOf(me), 10))
            assertEquals(listOf("g4", "g2"), db.gamesAt(Position.start().zobrist, both, 10).map { it.game.siteId })
        }
    }
}
