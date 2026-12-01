package io.github.cigizeta.aio64.lichess

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.START_FEN
import io.github.cigizeta.aio64.games.GameRecord
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.Site
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CorrespondenceTest {
    private val me = Account(Site.Lichess, "Alice")

    /** The `ongoing` table, in memory. */
    private class MemoryStore : OngoingStore {
        val ongoing = mutableMapOf<String, OngoingGame>()
        val finished = mutableListOf<GameRecord>()
        override suspend fun ongoing(owner: Account) = ongoing.values.toList()
        override suspend fun saveOngoing(owner: Account, games: List<OngoingGame>) = games.forEach { ongoing[it.gameId] = it }
        override suspend fun deleteOngoing(owner: Account, gameId: String) { ongoing.remove(gameId) }
        override suspend fun finish(owner: Account, record: GameRecord) {
            ongoing.remove(record.siteId)
            finished += record
        }
    }

    private fun game(id: String, myTurn: Boolean = true, seconds: Long? = 1000) = OngoingGame(
        gameId = id, myColor = Color.WHITE, opponent = Player("Bob", 1900), isMyTurn = myTurn,
        secondsLeft = seconds, fen = START_FEN, lastMove = null, rated = true,
    )

    private fun export(id: String, status: String) =
        """{"id":"$id","rated":true,"variant":"standard","speed":"correspondence","createdAt":1,"lastMoveAt":2,""" +
            """"status":"$status","winner":"white","daysPerTurn":3,""" +
            """"players":{"white":{"user":{"name":"Alice"}},"black":{"user":{"name":"Bob"}}},"moves":"e4 e5"}"""

    private fun service(api: FakeLichessApi, store: MemoryStore, owner: Account? = me, finished: MutableList<GameRecord> = mutableListOf()) =
        Correspondence(
            api = api,
            store = store,
            owner = { owner },
            scope = CoroutineScope(Dispatchers.Unconfined),
            io = Dispatchers.Unconfined,
            onFinished = { finished += it },
        )

    @Test
    fun aGameNoLongerListedHasEndedAndMovesToTheFinishedGames() = runBlocking {
        val api = FakeLichessApi()
        val store = MemoryStore()
        val notified = mutableListOf<GameRecord>()
        val service = service(api, store, finished = notified)

        api.ongoingGames = listOf(game("g1"), game("g2", myTurn = false))
        service.readAll()
        assertEquals(setOf("g1", "g2"), store.ongoing.keys)
        assertEquals(listOf("g1", "g2"), service.games.map { it.gameId })

        // g1 ended, for instance while Aio64 was closed: it is no longer listed.
        api.ongoingGames = listOf(game("g2", myTurn = false))
        api.exports = mapOf("g1" to export("g1", "resign"))
        service.readAll()
        assertEquals(setOf("g2"), store.ongoing.keys)
        assertEquals("g1", store.finished.single().siteId)
        assertEquals("1-0", store.finished.single().result)
        assertEquals(listOf("g1"), notified.map { it.siteId })
        assertEquals(listOf("g2"), service.games.map { it.gameId })
    }

    @Test
    fun anAbortedGameIsForgottenAndAStillRunningOneKept() = runBlocking {
        val api = FakeLichessApi()
        val store = MemoryStore()
        val service = service(api, store)
        api.ongoingGames = listOf(game("aborted"), game("lagging"))
        service.readAll()

        api.ongoingGames = emptyList()
        api.exports = mapOf(
            "aborted" to export("aborted", "aborted"),
            // The list may lag behind: the game is still in progress.
            "lagging" to export("lagging", "started"),
        )
        service.readAll()
        assertEquals(setOf("lagging"), store.ongoing.keys)
        assertTrue(store.finished.isEmpty())
    }

    @Test
    fun aFailedDownloadKeepsTheGameForTheNextRead() = runBlocking {
        val api = FakeLichessApi()
        val store = MemoryStore()
        val service = service(api, store)
        api.ongoingGames = listOf(game("g1"))
        service.readAll()

        api.ongoingGames = emptyList()
        service.readAll()
        assertEquals(setOf("g1"), store.ongoing.keys)
        assertNotNull(service.problem)

        api.exports = mapOf("g1" to export("g1", "mate"))
        service.readAll()
        assertTrue(store.ongoing.isEmpty())
        assertNull(service.problem)
    }

    @Test
    fun onlyMySeeksAndNoneWhenTheyCannotBeRead() = runBlocking {
        val api = FakeLichessApi()
        val service = service(api, MemoryStore())
        api.seeks = listOf(
            Seek("s1", "alice", 1700, 3, rated = true, color = null),
            Seek("s2", "Bob", 1500, 7, rated = false, color = "white"),
        )
        service.readAll()
        assertEquals(listOf("s1"), service.seeks!!.map { it.id })

        api.seeksFail = true
        service.readAll()
        assertNull(service.seeks)
        assertNull(service.problem, "an unreadable seek list is not a problem to report")
    }

    @Test
    fun nothingWithoutAToken() = runBlocking {
        val api = FakeLichessApi()
        val service = service(api, MemoryStore(), owner = null)
        service.readAll()
        assertTrue(api.calls.isEmpty())
    }

    @Test
    fun sortedYourTurnFirstLeastTimeUnlimitedLast() {
        val sorted = Correspondence.sorted(
            listOf(game("wait", myTurn = false, seconds = 1), game("unl", seconds = null), game("slow", seconds = 9000), game("urgent", seconds = 60)),
        )
        assertEquals(listOf("urgent", "slow", "unl", "wait"), sorted.map { it.gameId })
    }
}
