package io.github.cigizeta.aio64.lichess

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BotGamesTest {
    private class FakeBotApi : BotApi {
        var users: List<LichessUser> = emptyList()
        var playing: List<NowPlaying> = emptyList()
        /** Null to fail. */
        var players: Map<String, GamePlayers>? = emptyMap()
        var offline = false
        val statusCalls = mutableListOf<List<String>>()
        val playerCalls = mutableListOf<List<String>>()

        override fun user(username: String): LichessUser =
            users.firstOrNull { it.username.equals(username, ignoreCase = true) } ?: throw LichessException("No such player.")

        override fun nowPlaying(usernames: List<String>): List<NowPlaying> {
            statusCalls += usernames
            if (offline) throw LichessException("offline", offline = true)
            return playing.filter { it.username in usernames }
        }

        override fun gamePlayers(gameIds: List<String>): Map<String, GamePlayers> {
            playerCalls += gameIds
            return players?.filterKeys { it in gameIds } ?: throw LichessException("export unavailable")
        }

        override fun watchStream(gameId: String): LineStream = error("no stream here: see WatchedStreamTest")
    }

    private fun service(api: BotApi, vararg bots: String) =
        BotGames(api, Dispatchers.Unconfined, bots.toList(), gapMillis = 0)

    private val bot = Player("BotA", 2900, BOT_TITLE)
    private val otherBot = Player("BotB", 2800, BOT_TITLE)
    private val human = Player("Alice", 2000)

    private fun game(players: GamePlayers?) = BotGame("g", "BotA", "3+2", null, players)

    @Test
    fun aGameIsBetweenBotsOnlyWhenBothTitlesSaySo() {
        assertTrue(game(GamePlayers(bot, otherBot)).betweenBots)
        assertFalse(game(GamePlayers(bot, human)).betweenBots)
        assertFalse(game(GamePlayers(human, bot)).betweenBots)
        assertFalse(game(GamePlayers(bot, human.copy(title = "GM"))).betweenBots)
        assertFalse(game(null).betweenBots)
    }

    @Test
    fun onlyBotsAreAddedOnceAndSaved() = runBlocking {
        val api = FakeBotApi()
        api.users = listOf(LichessUser("BotB", BOT_TITLE), LichessUser("BotA", BOT_TITLE), LichessUser("Alice", null))
        val service = service(api)
        val saved = mutableListOf<List<String>>()
        service.onBots = { saved += it }

        assertNull(service.add(" botb "))
        assertNull(service.add("bota"))
        assertEquals(listOf("BotA", "BotB"), service.bots)
        assertEquals("Already in the list.", service.add("BOTA"))
        assertEquals("Only bot accounts can be watched.", service.add("Alice"))
        assertEquals("No such player.", service.add("nobody"))
        service.remove("BotA")
        assertEquals(listOf("BotB"), service.bots)
        assertEquals(listOf(listOf("BotB"), listOf("BotA", "BotB"), listOf("BotB")), saved)
    }

    @Test
    fun correspondenceIsLeftOutAndAVariantIsListed() = runBlocking {
        val api = FakeBotApi()
        api.playing = listOf(
            NowPlaying("BotA", "g1", "3+2", null),
            NowPlaying("BotB", "g2", null, null),
            NowPlaying("BotC", "g3", "1+0", "chess960"),
        )
        val service = service(api, "BotA", "BotB", "BotC")
        assertNull(service.games)
        service.read()
        assertEquals(listOf("g1" to null, "g3" to "chess960"), service.games?.map { it.gameId to it.variant })
    }

    @Test
    fun twoWatchedBotsInOneGameAreOneRow() = runBlocking {
        val api = FakeBotApi()
        api.playing = listOf(NowPlaying("BotA", "g1", "3+2", null), NowPlaying("BotB", "g1", "3+2", null))
        api.players = mapOf("g1" to GamePlayers(bot, otherBot))
        val service = service(api, "BotA", "BotB")
        service.read()
        assertEquals(1, service.games?.size)
    }

    @Test
    fun gamesAreSortedByBotWhateverLichessAnswers() = runBlocking {
        val api = FakeBotApi()
        api.playing = listOf(
            NowPlaying("Zeta", "g1", "3+2", null),
            NowPlaying("beta", "g2", "3+2", null),
            NowPlaying("Gamma", "g3", "3+2", null),
            // Playing Zeta: listed under the first of the two.
            NowPlaying("Alpha", "g1", "3+2", null),
        )
        val service = service(api, "Alpha", "beta", "Gamma", "Zeta")
        service.read()
        assertEquals(listOf("Alpha", "beta", "Gamma"), service.games?.map { it.bot })
    }

    @Test
    fun playersAreAskedOncePerGameAndAgainOnlyIfUnknown() = runBlocking {
        val api = FakeBotApi()
        api.playing = listOf(NowPlaying("BotA", "g1", "3+2", null))
        api.players = null
        val service = service(api, "BotA")
        service.read()
        // The game is listed all the same.
        assertNull(service.games?.single()?.players)
        assertNull(service.problem)

        api.players = mapOf("g1" to GamePlayers(bot, human))
        service.read()
        service.read()
        assertEquals(GamePlayers(bot, human), service.games?.single()?.players)
        assertEquals(listOf(listOf("g1"), listOf("g1")), api.playerCalls)
    }

    @Test
    fun atMost100BotsAllInOneRequest() = runBlocking {
        val api = FakeBotApi()
        api.users = listOf(LichessUser("BotA", BOT_TITLE))
        val service = service(api, *Array(100) { "bot$it" })
        service.read()
        assertEquals(listOf(100), api.statusCalls.map { it.size })
        assertEquals("100 bots: remove one to add another.", service.add("BotA"))
        service.remove("bot0")
        assertNull(service.add("BotA"))
        assertEquals(100, service.bots.size)
    }

    @Test
    fun noBotsAskNothing() = runBlocking {
        val api = FakeBotApi()
        val service = service(api)
        service.read()
        assertEquals(emptyList(), service.games)
        assertTrue(api.statusCalls.isEmpty())
    }

    @Test
    fun aFailedReadSaysSoUntilTheNextGoodOne() = runBlocking {
        val api = FakeBotApi()
        val service = service(api, "BotA")
        api.offline = true
        service.read()
        assertNull(service.games)
        assertEquals("offline", service.problem)
        api.offline = false
        service.read()
        assertEquals(emptyList(), service.games)
        assertNull(service.problem)
    }

    @Test
    fun readsLichessAnswers() {
        val status = """[
            {"name":"BotA","title":"BOT","id":"bota","online":true,"playing":{"id":"g1","clock":"3+2"}},
            {"name":"BotB","title":"BOT","id":"botb","playing":{"id":"g2","clock":"½+0","variant":"atomic"}},
            {"name":"BotC","title":"BOT","id":"botc","playing":{"id":"g3"}},
            {"name":"BotD","title":"BOT","id":"botd","playing":false},
            {"name":"BotE","title":"BOT","id":"bote"}
        ]"""
        assertEquals(
            listOf(
                NowPlaying("BotA", "g1", "3+2", null),
                NowPlaying("BotB", "g2", "½+0", "atomic"),
                NowPlaying("BotC", "g3", null, null),
            ),
            LichessPlay.nowPlaying(status),
        )
        assertNull(LichessPlay.nowPlaying("""{"error":"x"}"""))

        val export = """{"id":"g1","players":{"white":{"user":{"name":"BotA","title":"BOT","id":"bota"},"rating":2900},""" +
            """"black":{"user":{"name":"Alice","id":"alice"},"rating":2000}}}""" + "\n" +
            """{"id":"g2","players":{"white":{"aiLevel":3},"black":{}}}""" + "\n"
        assertEquals(
            mapOf(
                "g1" to GamePlayers(bot, human),
                "g2" to GamePlayers(Player("Stockfish level 3", null), Player("Anonymous", null)),
            ),
            LichessPlay.gamePlayers(export),
        )

        assertEquals(LichessUser("BotA", BOT_TITLE), LichessPlay.user("""{"id":"bota","username":"BotA","title":"BOT"}"""))
        assertEquals(LichessUser("Alice", null), LichessPlay.user("""{"id":"alice","username":"Alice"}"""))
    }
}
