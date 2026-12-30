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
        override fun moved(game: OngoingGame, before: OngoingGame?) { events += "moved ${game.gameId}" }
        override fun ended(record: GameRecord, me: String) { events += "ended ${record.siteId}" }
        override fun aborted(game: OngoingGame) { events += "aborted ${game.gameId}" }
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
        assertEquals(listOf("a", "c", "d", "e", "g"),opponentMoved(stored, listed, listedBefore = true).map { it.gameId })
    }

    @Test
    fun nothingIsNotifiedOnTheFirstRead() {
        val listed = listOf(game("a", myTurn = true, "e7e5"), game("b", myTurn = false, null))
        assertTrue(opponentMoved(emptyList(), listed, listedBefore = false).isEmpty())
    }

    @Test
    fun aNewGameIsNotifiedWhenItIsTheOnlyOne() {
        // Read before with no games at all: an empty list, not a first read.
        assertEquals(listOf("a"), opponentMoved(emptyList(), listOf(game("a", myTurn = true, null)), listedBefore = true).map { it.gameId })
    }

    @Test
    fun anEndingIsTheOpponentsUnlessItCameFromYou() {
        fun ended(result: String, termination: String, acted: Boolean = false) =
            endedByOpponent(record(result, termination), "Alice", acted)
        assertTrue(ended("1-0", "resignation"), "Bob resigned")
        assertFalse(ended("0-1", "resignation"), "I resigned")
        assertTrue(ended("0-1", "checkmate"), "Bob mated me")
        assertFalse(ended("1-0", "checkmate"), "I mated Bob")
        assertTrue(ended("0-1", "time"), "my time ran out")
        assertTrue(ended("1/2-1/2", "agreement"))
        assertFalse(ended("1/2-1/2", "agreement", acted = true), "I accepted here")
    }

    @Test
    fun aDrawByAMoveIsWhoseMoveItWas() {
        // One move played: White's, so Alice's.
        val draw = record("1/2-1/2", "stalemate")
        assertFalse(endedByOpponent(draw, "alice", acted = false))
        assertTrue(endedByOpponent(draw, "Bob", acted = false))
        val answered = draw.copy(moves = listOf("e2e4", "e7e5"))
        assertTrue(endedByOpponent(answered, "Alice", acted = false))
        // Black to move first, from a set position.
        val blackStarts = draw.copy(initialFen = START_FEN.replace(" w ", " b "), moves = listOf("e7e5"))
        assertTrue(endedByOpponent(blackStarts, "Alice", acted = false))
    }

    @Test
    fun aMateAfterMyMoveOnLichessItselfIsNotified() = runBlocking {
        val api = FakeLichessApi()
        val notifier = Recorder()
        val service = Correspondence(
            api = api, store = MemoryStore(), owner = { me },
            scope = CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined,
            notifier = notifier, onBoard = { false },
        )
        // My turn when last read; then g4 on Lichess's page, and Qh4#.
        api.ongoingGames = listOf(game("a", myTurn = true, "e7e5"))
        service.readAll()
        notifier.events.clear()
        api.ongoingGames = emptyList()
        api.exports = mapOf(
            "a" to """{"id":"a","rated":true,"variant":"standard","speed":"correspondence","createdAt":1,"lastMoveAt":2,""" +
                """"status":"mate","winner":"black","daysPerTurn":3,""" +
                """"players":{"white":{"user":{"name":"Alice"}},"black":{"user":{"name":"Bob"}}},"moves":"f3 e5 g4 Qh4#"}""",
        )
        service.readAll()
        assertEquals(listOf("ended a"), notifier.events)
    }

    @Test
    fun theTexts() {
        val afterE4 = game("a", myTurn = false, "e2e4").copy(fen = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1")
        val afterE5 = game("a", myTurn = true, "e7e5").copy(fen = "rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 2")
        assertEquals("Bob (1900)" to "Played e5. Your turn.", movedText(afterE5, afterE4))
        assertEquals("Bob (1900)" to "Your turn.", movedText(afterE5, game("a", myTurn = true, null)), "more moves since")
        assertEquals("Bob (1900)" to "New game. Your turn.", movedText(game("a", myTurn = true, null), null))
        assertEquals("Bob (1900)" to "New game. Your turn.", movedText(afterE5, null), "new, already begun")
        val asBlack = game("a", myTurn = false, null).copy(myColor = Color.BLACK)
        assertEquals("Bob (1900)" to "New game. You play Black.", movedText(asBlack, null))
        assertEquals("Bob (1900)" to "You won by resignation.", endedText(record("1-0", "resignation"), "Alice"))
        assertEquals("Bob (1900)" to "You lost on time.", endedText(record("0-1", "time"), "alice"))
    }

    @Test
    fun movesAreInSanFromThePositionBefore() {
        assertEquals("Nf3", sanOf(START_FEN, "g1f3", "rnbqkbnr/pppppppp/8/8/8/5N2/PPPPPPPP/RNBQKB1R b KQkq - 1 1"))
        // Capture and mate.
        assertEquals(
            "Qxf7#",
            sanOf("r1bqkbnr/pppp1ppp/2n5/4p3/2B1P3/5Q2/PPPP1PPP/RNB1K1NR w KQkq - 2 4", "f3f7", "r1bqkbnr/pppp1Qpp/2n5/4p3/2B1P3/8/PPPP1PPP/RNB1K1NR b KQkq - 0 4"),
        )
        assertEquals("O-O", sanOf("r3k2r/8/8/8/8/8/8/R3K2R b KQkq - 0 1", "e8g8", "r4rk1/8/8/8/8/8/8/R3K2R w KQ - 1 2"))
        assertEquals("e8=Q", sanOf("8/4P3/8/8/8/8/8/k6K w - - 0 1", "e7e8q", "4Q3/8/8/8/8/8/8/k6K b - - 0 1"))
        assertNull(sanOf(START_FEN, "e2e4", START_FEN), "does not lead to the position after: more moves since")
        assertNull(sanOf("not a fen", "e2e4", START_FEN))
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

    private fun state(vararg moves: String) = GameState(
        moves = moves.toList(), whiteMillis = 100_000, blackMillis = 200_000, status = "started", winner = null,
        whiteOffersDraw = false, blackOffersDraw = false,
    )

    @Test
    fun aMoveSeenOnTheBoardIsNotNotifiedOnceTheBoardIsLeft() = runBlocking {
        val api = FakeLichessApi()
        val notifier = Recorder()
        var board: String? = null
        val service = Correspondence(
            api = api, store = MemoryStore(), owner = { me },
            scope = CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined,
            notifier = notifier, onBoard = { it == board },
        )
        api.ongoingGames = listOf(game("a", myTurn = false, "g1f3"))
        service.readAll()
        board = "a"
        service.heard("a", null, state("g1f3", "g8f6"))
        board = null
        api.ongoingGames = listOf(game("a", myTurn = true, "g8f6"))
        service.readAll()
        assertTrue("moved a" !in notifier.events, "${notifier.events}")

        // The knights go back, and Nf6 is played again: another move.
        for ((mine, last) in listOf(false to "f3g1", true to "f6g8", false to "g1f3")) {
            api.ongoingGames = listOf(game("a", myTurn = mine, last))
            service.readAll()
        }
        notifier.events.clear()
        api.ongoingGames = listOf(game("a", myTurn = true, "g8f6"))
        service.readAll()
        assertEquals(listOf("moved a"), notifier.events)
    }

    @Test
    fun aMoveHeardWithTheBoardOutOfSightIsNotified() = runBlocking {
        val api = FakeLichessApi()
        val notifier = Recorder()
        val service = Correspondence(
            api = api, store = MemoryStore(), owner = { me },
            scope = CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined,
            notifier = notifier, onBoard = { false },
        )
        api.ongoingGames = listOf(game("a", myTurn = false, "e2e4"))
        service.readAll()
        notifier.events.clear()
        assertTrue(service.heard("a", null, state("e2e4", "e7e5")))
        api.ongoingGames = listOf(game("a", myTurn = true, "e7e5"))
        service.readAll()
        assertEquals(listOf("moved a"), notifier.events)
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
    fun myResignationOnLichessItselfTakesYourTurnAway() = runBlocking {
        val api = FakeLichessApi()
        val notifier = Recorder()
        val service = Correspondence(
            api = api, store = MemoryStore(), owner = { me },
            scope = CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined,
            notifier = notifier, onBoard = { false },
        )
        api.ongoingGames = listOf(game("a", myTurn = false, "e2e4"))
        service.readAll()
        notifier.events.clear()
        api.ongoingGames = listOf(game("a", myTurn = true, "e7e5"))
        service.readAll()
        assertEquals(listOf("moved a"), notifier.events)

        notifier.events.clear()
        api.ongoingGames = emptyList()
        api.exports = mapOf(
            "a" to """{"id":"a","rated":true,"variant":"standard","speed":"correspondence","createdAt":1,"lastMoveAt":2,""" +
                """"status":"resign","winner":"black","daysPerTurn":3,""" +
                """"players":{"white":{"user":{"name":"Alice"}},"black":{"user":{"name":"Bob"}}},"moves":"e4 e5"}""",
        )
        service.readAll()
        assertEquals(listOf("cancel a"), notifier.events)
    }

    @Test
    fun anAbortedGameIsNotifiedOnceUnlessOnTheBoard() = runBlocking {
        val api = FakeLichessApi()
        val notifier = Recorder()
        val service = Correspondence(
            api = api, store = MemoryStore(), owner = { me },
            scope = CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined,
            notifier = notifier, onBoard = { it == "board" },
        )
        fun export(id: String, variant: String, status: String) =
            id to """{"id":"$id","variant":"$variant","createdAt":1,"lastMoveAt":2,"status":"$status"}"""
        api.ongoingGames = listOf("a", "board", "deleted", "variant").map { game(it, myTurn = false, "e2e4") }
        service.readAll()
        notifier.events.clear()

        api.ongoingGames = emptyList()
        api.exports = mapOf(
            export("a", "standard", "aborted"),
            export("board", "standard", "aborted"),
            export("variant", "chess960", "mate"),
        )
        api.deleted = setOf("deleted")
        service.readAll()
        assertEquals(setOf("aborted a", "cancel board", "aborted deleted", "cancel variant"), notifier.events.toSet())

        notifier.events.clear()
        service.readAll()
        assertTrue(notifier.events.isEmpty(), "notified once: ${notifier.events}")
        assertEquals("Bob (1900)" to "Game aborted.", abortedText(game("a", myTurn = false)))
    }

    @Test
    fun aGameJustStartedAsBlackIsNotifiedUntilSeen() = runBlocking {
        val api = FakeLichessApi()
        val notifier = Recorder()
        var board: String? = null
        val service = Correspondence(
            api = api, store = MemoryStore(), owner = { me },
            scope = CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined,
            notifier = notifier, onBoard = { it == board },
        )
        api.ongoingGames = emptyList()
        service.readAll()

        val new = game("a", myTurn = false, null).copy(myColor = Color.BLACK)
        api.ongoingGames = listOf(new)
        service.readAll()
        assertEquals(listOf("moved a"), notifier.events)

        // White has not moved yet: neither repeated nor taken away.
        notifier.events.clear()
        service.readAll()
        assertTrue(notifier.events.isEmpty(), "still there: ${notifier.events}")

        // White's first move replaces it.
        api.ongoingGames = listOf(new.copy(isMyTurn = true, lastMove = "e2e4"))
        service.readAll()
        assertEquals(listOf("moved a"), notifier.events)

        // Another one, looked at before the read: nothing to tell.
        notifier.events.clear()
        board = "b"
        api.ongoingGames += new.copy(gameId = "b")
        service.readAll()
        assertEquals(listOf("cancel b"), notifier.events)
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
