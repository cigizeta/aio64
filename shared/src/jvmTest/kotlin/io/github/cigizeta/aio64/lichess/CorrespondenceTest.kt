package io.github.cigizeta.aio64.lichess

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.START_FEN
import io.github.cigizeta.aio64.games.GameRecord
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.Site
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
        var listed = false
        override suspend fun saveOngoing(owner: Account, games: List<OngoingGame>) {
            games.forEach { ongoing[it.gameId] = it }
            listed = true
        }
        override suspend fun listedBefore(owner: Account) = listed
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
    fun anEmptyListIsNoGamesOnlyOnceRead() = runBlocking {
        val service = service(FakeLichessApi(), MemoryStore())
        assertTrue(!service.listRead, "not read yet: the tab says Reading...")
        service.readAll()
        assertTrue(service.listRead)
        assertTrue(service.games.isEmpty())
    }

    @Test
    fun myRatingComesFromTheExportAndIsKeptWhenItFails() = runBlocking {
        val api = FakeLichessApi()
        val service = service(api, MemoryStore())
        api.ongoingGames = listOf(game("w"), game("b").copy(myColor = Color.BLACK))
        api.infos = mapOf("w" to ExportInfo(null, 2200, 1900), "b" to ExportInfo(null, 1900, 2210))
        service.readAll()
        val ratings = mapOf<String, Int?>("w" to 2200, "b" to 2210)
        assertEquals(ratings, service.games.associate { it.gameId to it.myRating })

        api.infos = null
        service.readAll()
        assertEquals(ratings, service.games.associate { it.gameId to it.myRating })
    }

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
    fun aGameLichessHasDeletedIsForgotten() = runBlocking {
        val api = FakeLichessApi()
        val store = MemoryStore()
        val service = service(api, store)
        api.ongoingGames = listOf(game("g1"))
        service.readAll()

        api.ongoingGames = emptyList()
        api.deleted = setOf("g1")
        service.readAll()
        assertTrue(store.ongoing.isEmpty())
        assertTrue(store.finished.isEmpty())
        assertNull(service.problem)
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
        api.seeks = listOf(Seek("s1", "alice", 3, rated = true), Seek("s2", "Bob", 7, rated = false))
        service.readSeeks()
        assertEquals(listOf("s1"), service.seeks!!.map { it.id })
        assertNull(service.seeksProblem)

        api.seeksFail = true
        service.readSeeks()
        assertNull(service.seeks, "unreadable is not none")
        assertNotNull(service.seeksProblem)
        assertNull(service.problem, "not the Ongoing tab's business")
    }

    @Test
    fun readingTheGamesAsksForNoSeeks() = runBlocking {
        val api = FakeLichessApi()
        service(api, MemoryStore()).readAll()
        assertEquals(listOf("ongoing"), api.calls.toList())
    }

    @Test
    fun aPostedSeekIsFollowedByAReadARefusedOneIsNot() = runBlocking {
        val api = FakeLichessApi()
        val service = service(api, MemoryStore())
        api.seeks = listOf(Seek("s1", "Alice", 3, rated = true))
        assertNull(service.postSeek(SeekRequest(3, rated = true, ratings = null)))
        assertEquals(listOf("postSeek 3", "seeks"), api.calls.toList())
        assertEquals(listOf("s1"), service.seeks!!.map { it.id })

        api.calls.clear()
        api.postRefused = "refused"
        assertEquals("refused", service.postSeek(SeekRequest(5, rated = true, ratings = null)))
        assertEquals(listOf("postSeek 5"), api.calls.toList())
    }

    @Test
    fun anotherAccountsSeeksAndRatingAreForgotten() = runBlocking {
        val api = FakeLichessApi()
        var owner = me
        val service = Correspondence(
            api = api, store = MemoryStore(), owner = { owner },
            scope = CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined,
        )
        api.rating = MyRating(1900, provisional = false)
        service.readMyRating()
        assertEquals(1900, service.myRating?.rating)

        owner = Account(Site.Lichess, "Carol")
        service.readSeeks()
        assertNull(service.myRating)

        api.rating = null
        service.readMyRating()
        assertNull(service.myRating)
        assertTrue(service.myRatingProblem != null)
    }

    @Test
    fun theTimeLeftCountsDownOnMyTurnOnly() = runBlocking {
        var clock = 0L
        val api = FakeLichessApi()
        val service = Correspondence(
            api = api, store = MemoryStore(), owner = { me }, scope = CoroutineScope(Dispatchers.Unconfined),
            io = Dispatchers.Unconfined, now = { clock },
        )
        api.ongoingGames = listOf(game("mine", seconds = 600), game("theirs", myTurn = false, seconds = 600), game("unl", seconds = null))
        service.readAll()
        clock = 240_500 // 4 minutes and a half later, no new read
        val byId = service.games.associateBy { it.gameId }
        assertEquals(360, service.secondsLeft(byId.getValue("mine")))
        assertEquals(600, service.secondsLeft(byId.getValue("theirs")), "my clock stops on the opponent's turn")
        assertNull(service.secondsLeft(byId.getValue("unl")))
        clock = 10_000_000
        assertEquals(0, service.secondsLeft(byId.getValue("mine")), "never below zero")
    }

    @Test
    fun theListFollowsTheGameOnTheBoardWithoutARead() = runBlocking {
        var clock = 0L
        val api = FakeLichessApi()
        val service = Correspondence(
            api = api, store = MemoryStore(), owner = { me }, scope = CoroutineScope(Dispatchers.Unconfined),
            io = Dispatchers.Unconfined, now = { clock },
        )
        fun state(vararg moves: String, status: String = "started") = GameState(
            moves = moves.toList(), whiteMillis = 100_000, blackMillis = 200_000, status = status, winner = null,
            whiteOffersDraw = false, blackOffersDraw = false,
        )
        fun row(id: String) = service.games.single { it.gameId == id }
        api.ongoingGames = listOf(
            game("other", seconds = 500),
            game("a", myTurn = false).copy(lastMove = "e2e4"),
            game("unl", myTurn = false, seconds = null).copy(lastMove = "e2e4"),
        )
        service.readAll()
        api.calls.clear()
        clock = 60_000

        assertFalse(service.heard("a", null, state("e2e4")), "nothing new: no read")
        assertFalse(service.heard("a", null, state("e2e4", "e7e5", status = "resign")), "over: left to the read")
        assertFalse(row("a").isMyTurn)

        // The opponent moved: my turn, my clock, sorted again.
        assertTrue(service.heard("a", null, state("e2e4", "e7e5")))
        assertTrue(row("a").isMyTurn)
        assertEquals("e7e5", row("a").lastMove)
        assertTrue(row("a").fen.startsWith("rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w"))
        assertEquals(100, service.secondsLeft(row("a")))
        assertEquals("a", service.games.first().gameId)

        // My own move, once Lichess has it.
        assertTrue(service.heard("a", null, state("e2e4", "e7e5", "g1f3")))
        assertFalse(row("a").isMyTurn)
        assertEquals(200, service.secondsLeft(row("a")))

        assertTrue(service.heard("unl", null, state("e2e4", "e7e5")))
        assertNull(row("unl").secondsLeft, "still no clock")

        assertTrue(service.heard("new", null, state()), "not listed yet: a read is needed")
        assertTrue(api.calls.isEmpty())
    }

    @Test
    fun nothingWithoutAToken() = runBlocking {
        val api = FakeLichessApi()
        val service = service(api, MemoryStore(), owner = null)
        service.readAll()
        assertTrue(api.calls.isEmpty())
    }

    /** A game stream that sends [lines], then keeps silent until closed,
     * as a connection that died without an error. */
    private class SilentStream(lines: List<String>) : LineStream {
        private val rest = java.util.concurrent.LinkedBlockingQueue(lines)
        private val closed = java.util.concurrent.CountDownLatch(1)
        override fun next(): String? = rest.poll() ?: run { closed.await(); null }
        override fun close() = closed.countDown()
    }

    @Test
    fun aSilentGameStreamCountsAsDisconnected() = runBlocking {
        val full = """{"type":"gameFull","id":"g1","rated":true,"white":{"name":"Alice"},"black":{"name":"Bob"},""" +
            """"initialFen":"startpos","state":{"type":"gameState","moves":"e2e4","status":"started"}}"""
        val opened = java.util.concurrent.atomic.AtomicInteger()
        val api = object : FakeLichessApi() {
            // A keep-alive line after the full state, then silence.
            override fun gameStream(gameId: String): LineStream = SilentStream(listOf(full, "")).also { opened.incrementAndGet() }
        }
        val syncs = java.util.Collections.synchronizedList(mutableListOf<LiveSync>())
        val updates = java.util.Collections.synchronizedList(mutableListOf<GameUpdate>())
        val scope = CoroutineScope(Dispatchers.Default)
        val service = Correspondence(
            api = api, store = MemoryStore(), owner = { me }, scope = scope, io = Dispatchers.IO,
            silenceMillis = 200,
        )
        service.onSync = { _, s -> syncs += s }
        service.onGameUpdate = { _, u -> updates += u }
        service.watch("g1")

        val deadline = System.currentTimeMillis() + 5_000
        while (LiveSync.Disconnected !in syncs && System.currentTimeMillis() < deadline) kotlinx.coroutines.delay(20)
        assertEquals(listOf(LiveSync.Connecting, LiveSync.Live, LiveSync.Disconnected), syncs.toList())
        // The keep-alive line is no update.
        assertEquals(1, updates.size)
        assertEquals(1, opened.get(), "reopened only after the backoff")

        // Waiting 5 s for the next try, with a countdown; Try now cuts it short.
        while (service.retryAt == null && System.currentTimeMillis() < deadline) kotlinx.coroutines.delay(20)
        assertTrue(assertNotNull(service.retryInMillis()) in 1..5_000)
        service.tryNow()
        while (opened.get() < 2 && System.currentTimeMillis() < deadline) kotlinx.coroutines.delay(20)
        assertEquals(2, opened.get(), "tried again at once")
        service.stop()
        scope.cancel()
    }

    @Test
    fun sortedYourTurnFirstLeastTimeUnlimitedLast() {
        val sorted = Correspondence.sorted(
            listOf(game("wait", myTurn = false, seconds = 1), game("unl", seconds = null), game("slow", seconds = 9000), game("urgent", seconds = 60)),
        )
        assertEquals(listOf("urgent", "slow", "unl", "wait"), sorted.map { it.gameId })
    }
}
