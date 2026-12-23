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
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MoveNotifierTest {
    private val me = Account(Site.Lichess, "Alice")

    private class MemoryStore : OngoingStore {
        val ongoing = mutableMapOf<String, OngoingGame>()
        override suspend fun ongoing(owner: Account) = ongoing.values.toList()
        var listed = false
        override suspend fun saveOngoing(owner: Account, games: List<OngoingGame>) {
            games.forEach { ongoing[it.gameId] = it }
            listed = true
        }
        override suspend fun listedBefore(owner: Account) = listed
        override suspend fun deleteOngoing(owner: Account, gameId: String) { ongoing.remove(gameId) }
        override suspend fun finish(owner: Account, record: GameRecord) { ongoing.remove(record.siteId) }
    }

    private class Recorder : MoveNotifier {
        val events = mutableListOf<String>()
        override fun moved(game: OngoingGame) { events += "moved ${game.gameId}" }
        override fun ended(record: GameRecord, me: String) { events += "ended ${record.siteId}" }
        override fun cancel(gameId: String) { events += "cancel $gameId" }
    }

    private fun game(id: String, myTurn: Boolean, last: String? = null) = OngoingGame(
        gameId = id, myColor = Color.WHITE, opponent = Player("Bob", 1900), isMyTurn = myTurn,
        secondsLeft = 1000, fen = START_FEN, lastMove = last, rated = true,
    )

    private fun record(result: String, termination: String) = GameRecord(
        site = Site.Lichess, siteId = "g", white = "Alice", black = "Bob", whiteRating = 1800, blackRating = 1900,
        result = result, termination = termination, timeControl = "3d", rated = true, startedAt = 1, endedAt = 2,
        initialFen = null, moves = listOf("e2e4"),
    )

    @Test
    fun theOpponentsMoveIsANewTurnOrANewLastMove() {
        val stored = listOf(game("a", myTurn = false, "e2e4"), game("b", myTurn = true, "e7e5"), game("c", myTurn = true, "d7d5"))
        val listed = listOf(
            game("a", myTurn = true, "e7e5"), // they moved
            game("b", myTurn = true, "e7e5"), // nothing new
            game("c", myTurn = true, "c7c5"), // moved again (seen from elsewhere)
            game("d", myTurn = true, "e2e4"), // a new game, they opened
            game("e", myTurn = true, null), // a new game, I am White
            game("f", myTurn = false, "e2e4"), // their turn
            game("g", myTurn = false, null), // a new game, I am Black, nothing played
        )
        assertEquals(listOf("a", "c", "d", "e"), opponentMoved(stored, listed, listedBefore = true).map { it.gameId })
    }

    @Test
    fun nothingIsNotifiedOnTheFirstRead() {
        assertTrue(opponentMoved(emptyList(), listOf(game("a", myTurn = true, "e7e5")), listedBefore = false).isEmpty())
    }

    @Test
    fun aNewGameIsNotifiedWhenItIsTheOnlyOne() {
        // Read before with no games at all: an empty list, not a first read.
        assertEquals(listOf("a"), opponentMoved(emptyList(), listOf(game("a", myTurn = true, null)), listedBefore = true).map { it.gameId })
    }

    @Test
    fun anEndingIsTheOpponentsUnlessItCameFromYou() {
        val theirTurn = game("g", myTurn = false)
        val myTurn = game("g", myTurn = true)
        assertTrue(endedByOpponent(record("1-0", "resignation"), theirTurn, "Alice", acted = false), "Bob resigned")
        assertFalse(endedByOpponent(record("0-1", "resignation"), theirTurn, "Alice", acted = false), "I resigned")
        assertTrue(endedByOpponent(record("0-1", "checkmate"), theirTurn, "Alice", acted = false), "Bob mated me")
        assertFalse(endedByOpponent(record("1-0", "checkmate"), myTurn, "Alice", acted = false), "I mated Bob")
        assertTrue(endedByOpponent(record("0-1", "time"), myTurn, "Alice", acted = false), "my time ran out")
        assertTrue(endedByOpponent(record("1/2-1/2", "agreement"), theirTurn, "Alice", acted = false))
        assertFalse(endedByOpponent(record("1/2-1/2", "agreement"), theirTurn, "Alice", acted = true), "I accepted here")
    }

    @Test
    fun theTexts() {
        assertEquals("Bob (1900)" to "Played e7-e5. Your turn.", movedText(game("a", myTurn = true, "e7e5").copy(fen = "rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 2")))
        assertEquals("Bob (1900)" to "New game. Your turn.", movedText(game("a", myTurn = true, null)))
        assertEquals("Bob (1900)" to "You won by resignation.", endedText(record("1-0", "resignation"), "Alice"))
        assertEquals("Bob (1900)" to "You lost on time.", endedText(record("0-1", "time"), "alice"))
    }

    @Test
    fun movesAreReadFromThePositionAfter() {
        val afterNf3 = "rnbqkbnr/pppppppp/8/8/8/5N2/PPPPPPPP/RNBQKB1R b KQkq - 1 1"
        assertEquals("Ng1-f3", describeMove(afterNf3, "g1f3"))
        assertEquals("O-O", describeMove("rnbq1rk1/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQ - 0 1", "e8g8"))
        assertEquals("e7-e8=Q", describeMove("4Q3/8/8/8/8/8/8/k6K b - - 0 1", "e7e8q"))
        assertNull(describeMove(START_FEN, "e2e4"), "nothing on e4: unreadable")
    }

    @Test
    fun aReadNotifiesNewMovesOnceAndNotTheGameOnTheBoard() = runBlocking {
        val api = FakeLichessApi()
        val store = MemoryStore()
        val notifier = Recorder()
        var board: String? = null
        val service = Correspondence(
            api = api, store = store, owner = { me },
            scope = CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined,
            notifier = notifier, onBoard = { it == board },
        )
        api.ongoingGames = listOf(game("a", myTurn = false, "e2e4"), game("b", myTurn = false, "d2d4"))
        service.readAll()
        notifier.events.clear()

        api.ongoingGames = listOf(game("a", myTurn = true, "e7e5"), game("b", myTurn = true, "d7d5"))
        board = "b"
        service.readAll()
        assertEquals(listOf("moved a", "cancel b"), notifier.events)

        notifier.events.clear()
        board = null
        service.readAll()
        assertTrue(notifier.events.isEmpty(), "already notified, or seen: ${notifier.events}")
    }

    @Test
    fun theOpponentsResignationAfterMyMoveFromHereIsNotified() = runBlocking {
        val api = FakeLichessApi()
        val notifier = Recorder()
        val service = Correspondence(
            api = api, store = MemoryStore(), owner = { me },
            scope = CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined,
            notifier = notifier, onBoard = { false },
        )
        api.ongoingGames = listOf(game("a", myTurn = true, "e7e5"))
        service.readAll()
        // My move from Aio64; the read after it shows their turn.
        api.ongoingGames = listOf(game("a", myTurn = false, "g1f3"))
        service.move("a", "g1f3")
        service.readAll()
        notifier.events.clear()

        // Bob resigns.
        api.ongoingGames = emptyList()
        api.exports = mapOf(
            "a" to """{"id":"a","rated":true,"variant":"standard","speed":"correspondence","createdAt":1,"lastMoveAt":2,""" +
                """"status":"resign","winner":"white","daysPerTurn":3,""" +
                """"players":{"white":{"user":{"name":"Alice"}},"black":{"user":{"name":"Bob"}}},"moves":"e4 e5 Nf3"}""",
        )
        service.readAll()
        assertEquals(listOf("ended a"), notifier.events)
    }

    @Test
    fun aGameJustStartedAsWhiteIsNotifiedAfterAnEmptyList() = runBlocking {
        val api = FakeLichessApi()
        val notifier = Recorder()
        val service = Correspondence(
            api = api, store = MemoryStore(), owner = { me },
            scope = CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined,
            notifier = notifier, onBoard = { false },
        )
        api.ongoingGames = emptyList()
        service.readAll()
        assertTrue(notifier.events.isEmpty(), "first read: ${notifier.events}")

        api.ongoingGames = listOf(game("a", myTurn = true, null))
        service.readAll()
        assertEquals(listOf("moved a"), notifier.events)

        notifier.events.clear()
        service.readAll()
        assertTrue(notifier.events.isEmpty(), "notified once: ${notifier.events}")
    }
}
