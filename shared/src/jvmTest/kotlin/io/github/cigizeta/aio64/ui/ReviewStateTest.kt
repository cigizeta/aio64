package io.github.cigizeta.aio64.ui

import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.Trees
import io.github.cigizeta.aio64.engine.Analyzer
import io.github.cigizeta.aio64.engine.InfoLine
import io.github.cigizeta.aio64.engine.Wdl
import io.github.cigizeta.aio64.games.AccountSummary
import io.github.cigizeta.aio64.games.GameAt
import io.github.cigizeta.aio64.games.GameFilter
import io.github.cigizeta.aio64.games.GameRecord
import io.github.cigizeta.aio64.games.GameSummary
import io.github.cigizeta.aio64.games.GamesService
import io.github.cigizeta.aio64.games.OpponentSuggestion
import io.github.cigizeta.aio64.review.MoveClass
import io.github.cigizeta.aio64.review.ReviewEngine
import io.github.cigizeta.aio64.review.ReviewLevel
import io.github.cigizeta.aio64.review.StoredReview
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.Site
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReviewStateTest {
    private val moves = listOf("e2e4", "e7e5", "g1f3")

    private val record = GameRecord(
        site = Site.Lichess, siteId = "g1", white = "Me", black = "Bob", whiteRating = 1800, blackRating = 1900,
        result = "1-0", termination = "resignation", timeControl = "3d", rated = true,
        startedAt = 1_000, endedAt = 2_000, initialFen = null, moves = moves,
    )

    /** An engine that finds every position even, its best move never the
     * one played: every move comes out excellent. Cancelled, it returns
     * nothing. */
    private class FakeEngine : ReviewEngine {
        @Volatile var cancelled = false
        override val name = "Fake"
        override fun search(fen: String, nodes: Long, searchmoves: List<String>?): InfoLine? =
            if (cancelled) null else InfoLine(1, 20, 0, null, listOf("a2a3"), Wdl(100, 800, 100))
        override fun cancel() { cancelled = true }
        override fun close() {}
    }

    /** Only the review part of the games database. */
    private class FakeGames(var stored: StoredReview? = null) : GamesService {
        val saved = mutableListOf<Pair<String, StoredReview>>()
        override suspend fun summaries(): List<AccountSummary> = emptyList()
        override suspend fun syncAll(added: (Account) -> Unit, progress: (String) -> Unit) = ""
        override suspend fun lastSync(): String? = null
        override suspend fun games(filter: GameFilter, offset: Int, limit: Int): List<GameSummary> = emptyList()
        override suspend fun game(account: Account, siteId: String): GameRecord? = null
        override suspend fun opponents(text: String, limit: Int): List<OpponentSuggestion> = emptyList()
        override suspend fun gamesAt(hash: Long, limit: Int): List<GameAt> = emptyList()
        override suspend fun review(site: Site, siteId: String) = stored
        override suspend fun saveReview(site: Site, siteId: String, review: StoredReview): Boolean {
            saved += siteId to review
            return true
        }
    }

    private fun state(games: FakeGames, engine: FakeEngine = FakeEngine()): AnalysisState {
        val state = AnalysisState(Trees(GameTree()))
        state.games = games
        state.reviewLauncher = io.github.cigizeta.aio64.review.ReviewEngineLauncher { engine }
        return state
    }

    @Test
    fun aStoredGamesReviewIsShownAndSaved() {
        val games = FakeGames()
        val state = state(games)
        state.openPlayed(record)

        assertTrue(state.canReview())
        state.openReviewDialog()
        assertTrue(state.reviewChoosing)
        state.startReview(ReviewLevel.FAST)
        assertFalse(state.reviewChoosing)
        assertNotNull(state.reviewRun)

        runBlocking { state.runReview() }
        assertNull(state.reviewRun)
        val review = assertNotNull(state.boardReview())
        assertEquals(ReviewLevel.FAST, review.level)
        assertEquals("eee", review.classes)
        val first = state.tree.root.children.first()
        assertEquals(MoveClass.EXCELLENT, state.classOf(first))
        assertNull(state.classOf(state.tree.root))
        assertEquals(listOf("g1"), games.saved.map { it.first })
        // Only deeper levels are left.
        assertEquals(listOf(ReviewLevel.STANDARD, ReviewLevel.DEEP), state.reviewLevels())
    }

    @Test
    fun aSavedReviewIsReadWithItsGame() {
        val games = FakeGames(StoredReview(ReviewLevel.DEEP, 1, "bxm"))
        val state = state(games)
        state.openPlayed(record)
        runBlocking { state.loadReview() }
        assertEquals("bxm", state.boardReview()?.classes)
        assertEquals(MoveClass.BLUNDER, state.classOf(state.tree.root.children.first().children.first()))
        // Deep already: nothing deeper.
        assertFalse(state.canReview())
    }

    @Test
    fun anAnonymousReviewIsNotSaved() {
        val games = FakeGames()
        val state = AnalysisState(Trees(GameTree.fromUci(null, moves)!!))
        state.games = games
        state.reviewLauncher = io.github.cigizeta.aio64.review.ReviewEngineLauncher { FakeEngine() }
        state.startReview(ReviewLevel.STANDARD)
        runBlocking { state.runReview() }
        assertEquals("eee", state.boardReview()?.classes)
        assertTrue(games.saved.isEmpty())
    }

    @Test
    fun aCancelledReviewKeepsNothing() {
        val games = FakeGames()
        val engine = FakeEngine()
        val state = state(games, engine)
        state.openPlayed(record)
        state.startReview(ReviewLevel.FAST)
        state.cancelReview()
        runBlocking { state.runReview() }
        assertNull(state.reviewRun)
        assertNull(state.boardReview())
        assertTrue(games.saved.isEmpty())
    }

    /** A board engine that only records being closed. */
    private class BoardEngine : Analyzer {
        var closed = false
        override val name = "Board"
        override fun analyze(fen: String) {}
        override fun stop() {}
        override fun close() { closed = true }
    }

    @Test
    fun theBoardsEngineMakesRoomForTheReview() {
        val state = state(FakeGames())
        state.openPlayed(record)
        val board = BoardEngine()
        state.attachEngine(board)
        var restarts = 0
        // One Stockfish at a time: the board's engine closes while the
        // review searches, and one started meanwhile goes too.
        val late = BoardEngine()
        state.reviewLauncher = io.github.cigizeta.aio64.review.ReviewEngineLauncher {
            assertTrue(board.closed)
            state.attachEngine(late)
            assertTrue(late.closed)
            assertEquals(AnalysisState.REVIEWING, state.engineStatus)
            FakeEngine()
        }
        state.restartEngine = { restarts++ }
        state.startReview(ReviewLevel.FAST)
        runBlocking { state.runReview() }
        assertEquals("eee", state.boardReview()?.classes)
        // Asked back once, after the review.
        assertEquals(1, restarts)
    }

    @Test
    fun noReviewWithoutMovesOrEngine() {
        val empty = state(FakeGames())
        assertFalse(empty.canReview())
        val noEngine = AnalysisState(Trees(GameTree.fromUci(null, moves)!!))
        assertFalse(noEngine.canReview())
    }
}
