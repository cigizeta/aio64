package io.github.cigizeta.aio64.ui

import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.Trees
import io.github.cigizeta.aio64.engine.Analyzer
import io.github.cigizeta.aio64.engine.EngineException
import io.github.cigizeta.aio64.engine.InfoLine
import io.github.cigizeta.aio64.games.AccountSummary
import io.github.cigizeta.aio64.games.GameAt
import io.github.cigizeta.aio64.games.GameFilter
import io.github.cigizeta.aio64.games.GameRecord
import io.github.cigizeta.aio64.games.GameSummary
import io.github.cigizeta.aio64.games.GamesService
import io.github.cigizeta.aio64.games.OpponentSuggestion
import io.github.cigizeta.aio64.lichess.BOT_TITLE
import io.github.cigizeta.aio64.lichess.GamePlayers
import io.github.cigizeta.aio64.lichess.Player
import io.github.cigizeta.aio64.lichess.TvGame
import io.github.cigizeta.aio64.review.MoveClass
import io.github.cigizeta.aio64.review.ReviewEngine
import io.github.cigizeta.aio64.review.StoredReview
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.Site
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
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
     * one played: every move comes out excellent. */
    private class FakeEngine : ReviewEngine {
        override val name = "Fake"
        override fun search(fen: String, depth: Int, searchmoves: List<String>?): InfoLine? =
            InfoLine(1, 20, 0, null, listOf("a2a3"))
        override fun cancel() {}
        override fun close() {}
    }

    /** The board's engine: records stops, and lends [reviewer] (none: it
     * cannot review). */
    private class BoardEngine(private val reviewer: ReviewEngine? = FakeEngine()) : Analyzer {
        var analyzed = 0
        override val name = "Board"
        override fun analyze(fen: String) { analyzed++ }
        override fun stop() {}
        override fun close() {}
        override fun reviewEngine() = reviewer
    }

    /** Only the review part of the games database, holding [records]. */
    private class FakeGames(vararg records: GameRecord) : GamesService {
        val records = records.toMutableList()
        override var ownAccounts: List<Account> = emptyList()
        var stored: StoredReview? = null
        val saved = mutableListOf<Pair<String, StoredReview>>()
        val queued = mutableListOf<Pair<Site, String>>()
        override suspend fun summaries(): List<AccountSummary> = emptyList()
        override suspend fun syncAll(added: (Account) -> Unit, progress: (String) -> Unit) = ""
        override suspend fun lastSyncs(): List<io.github.cigizeta.aio64.games.SiteSync> = emptyList()
        override suspend fun games(filter: GameFilter, offset: Int, limit: Int): List<GameSummary> = emptyList()
        override suspend fun game(account: Account, siteId: String): GameRecord? = null
        override suspend fun opponents(text: String, limit: Int): List<OpponentSuggestion> = emptyList()
        override suspend fun gamesAt(hash: Long, limit: Int): List<GameAt> = emptyList()
        override suspend fun review(site: Site, siteId: String) = stored
        override suspend fun saveReview(site: Site, siteId: String, review: StoredReview): Boolean {
            saved += siteId to review
            return true
        }
        override suspend fun game(site: Site, siteId: String) = records.firstOrNull { it.site == site && it.siteId == siteId }
        override suspend fun enqueue(site: Site, siteId: String): Boolean {
            if (game(site, siteId) == null || (site to siteId) in queued) return false
            queued += site to siteId
            return true
        }
        override suspend fun dequeue(site: Site, siteId: String) { queued.remove(site to siteId) }
        override suspend fun queue() = queued.toList()
    }

    private fun state(games: FakeGames, board: BoardEngine = BoardEngine()): AnalysisState {
        val state = AnalysisState(Trees(GameTree()))
        state.games = games
        state.attachEngine(board)
        return state
    }

    /** Runs the queue's loop until the queue is empty, then stops it. */
    private fun AnalysisState.drainQueue(games: FakeGames) = runBlocking {
        val loop = launch { runReviewQueue() }
        withTimeout(10_000) {
            while (games.queued.isNotEmpty() || reviewRun != null) delay(10)
        }
        loop.cancel()
    }

    @Test
    fun yourAccountIsAtTheBottomWhiteWhenBothAreYours() {
        fun flipped(vararg accounts: Account): Boolean {
            val games = FakeGames(record).also { it.ownAccounts = accounts.toList() }
            return state(games).also { it.openPlayed(record) }.tree.flipped
        }
        val me = Account(Site.Lichess, "me")
        val bob = Account(Site.Lichess, "bob")
        assertEquals(false, flipped(me))
        assertEquals(true, flipped(bob))
        assertEquals(false, flipped(me, bob))
        // The same name on the other site is someone else.
        assertEquals(false, flipped(Account(Site.ChessCom, "bob")))
    }

    @Test
    fun aQueuedGameIsReviewedAndSaved() {
        val games = FakeGames(record)
        val state = state(games)
        state.openPlayed(record)
        assertEquals(AnalysisState.ReviewState.NotReviewed, state.reviewState())

        runBlocking { state.queueReview() }
        assertEquals(AnalysisState.ReviewState.Queued, state.reviewState())
        assertEquals(listOf(Site.Lichess to "g1"), games.queued)

        state.drainQueue(games)
        val review = assertNotNull(state.boardReview())
        assertEquals("eee", review.classes)
        assertEquals(AnalysisState.ReviewState.Done, state.reviewState())
        assertEquals(MoveClass.EXCELLENT, state.classOf(state.tree.root.children.first()))
        assertNull(state.classOf(state.tree.root))
        assertEquals(listOf("g1"), games.saved.map { it.first })
    }

    @Test
    fun theBoardsEngineIsBusyWhileGamesWait() {
        val games = FakeGames(record)
        val state = state(games)
        state.openPlayed(record)
        assertNull(state.reviewBusy())
        runBlocking { state.queueReview() }
        assertEquals("The engine is reviewing games: 1 waiting.", state.reviewBusy())
        assertNull(state.resultFor(state.tree.current.position.fen))

        state.drainQueue(games)
        assertNull(state.reviewBusy())
    }

    @Test
    fun theEvaluationBarIsShownOnlyWhileTheEngineWorksForTheBoard() {
        val games = FakeGames(record)
        val state = state(games)
        state.openPlayed(record)
        assertEquals(true, state.evalBarShown)

        state.toggleEnginePause()
        assertEquals(false, state.evalBarShown, "paused")
        state.toggleEnginePause()
        assertEquals(true, state.evalBarShown, "resumed")

        runBlocking { state.queueReview() }
        assertEquals(false, state.evalBarShown, "reviewing")
        state.drainQueue(games)
        assertEquals(true, state.evalBarShown, "reviewed")

        state.attachEngine(null)
        assertEquals(false, state.evalBarShown, "no engine")
    }

    @Test
    fun aPauseIsNotOffAndOutlastsTheReviews() {
        val games = FakeGames(record)
        val state = state(games)
        state.openPlayed(record)
        state.toggleEnginePause()
        assertEquals(false, state.engineOff, "paused")

        runBlocking { state.queueReview() }
        assertEquals(true, state.engineOff, "reviewing")
        state.drainQueue(games)
        assertEquals(false, state.engineOff, "reviewed")
        assertEquals(true, state.enginePaused, "still paused")

        state.attachEngine(null)
        assertEquals(true, state.engineOff, "no engine")
    }

    @Test
    fun theEvaluationBarIsAlwaysShownAtCheckmateAndStalemate() {
        val mate = "rnb1kbnr/pppp1ppp/8/4p3/6Pq/5P2/PPPPP2P/RNBQKBNR w KQkq - 1 3"
        val stalemate = "7k/5Q2/6K1/8/8/8/8/8 b - - 0 1"
        for (fen in listOf(mate, stalemate)) {
            val state = state(FakeGames())
            assertNull(state.paste(fen))
            state.toggleEnginePause()
            assertEquals(true, state.evalBarShown, "paused: $fen")
            state.attachEngine(null)
            assertEquals(true, state.evalBarShown, "no engine: $fen")
        }
    }

    /** A game of the watched account BotA, a bot, against [opponent]. */
    private fun watched(opponent: Player) =
        TvGame("w1", "BotA", "3+2", null, GamePlayers(Player("BotA", 2900, BOT_TITLE), opponent))

    @Test
    fun aGameBetweenBotsHoldsTheQueueUntilItsBoardIsLeft() {
        val games = FakeGames(record)
        val board = BoardEngine()
        val state = state(games, board)
        state.useOneBoard()
        state.openWatched(watched(Player("BotB", 2800, BOT_TITLE)), listOf("BotA"))
        val analyzed = board.analyzed
        assertTrue(analyzed > 0)
        runBlocking {
            state.queueReview(Site.Lichess, "g1")
            assertNull(state.reviewBusy())
            val loop = launch { state.runReviewQueue() }
            delay(100)
            assertTrue(games.saved.isEmpty())
            assertNull(state.reviewRun)
            // Paused by the user, Stockfish is not free for a review either.
            state.toggleEnginePause()
            delay(100)
            assertTrue(games.saved.isEmpty())

            state.portraitBack()
            withTimeout(10_000) { while (games.saved.isEmpty()) delay(10) }
            loop.cancel()
        }
        assertEquals(listOf("g1"), games.saved.map { it.first })
    }

    @Test
    fun aQuestionBorrowsTheEngineFromTheReviews() {
        val games = FakeGames(record)
        val board = BoardEngine()
        val state = state(games, board)
        runBlocking {
            state.queueReview(Site.Lichess, "g1")
            assertTrue(state.askWaitsForDepth())
            val analyzed = board.analyzed
            state.waitForDepth(true)
            assertTrue(board.analyzed > analyzed, "the board's position is searched")
            assertNull(state.reviewBusy())
            val loop = launch { state.runReviewQueue() }
            delay(100)
            assertTrue(games.saved.isEmpty(), "the reviews wait")

            state.waitForDepth(false)
            withTimeout(10_000) { while (games.saved.isEmpty()) delay(10) }
            loop.cancel()
        }
        assertEquals(listOf("g1"), games.saved.map { it.first })
    }

    @Test
    fun aGameAgainstAHumanDoesNotHoldTheQueue() {
        val games = FakeGames(record)
        val state = state(games)
        state.openWatched(watched(Player("Alice", 2000)), listOf("BotA"))
        runBlocking { state.queueReview(Site.Lichess, "g1") }
        state.drainQueue(games)
        assertEquals(listOf("g1"), games.saved.map { it.first })
    }

    @Test
    fun aReviewUnderWayStopsForAGameBetweenBotsAndStaysQueued() {
        /** Every search lasts until it is cancelled. */
        class SlowBoard : Analyzer {
            @Volatile var reviewing = false
            override val name = "Slow"
            override fun analyze(fen: String) {}
            override fun stop() {}
            override fun close() {}
            override fun reviewEngine() = object : ReviewEngine {
                @Volatile private var cancelled = false
                override val name = "Slow"
                override fun search(fen: String, depth: Int, searchmoves: List<String>?): InfoLine? {
                    reviewing = true
                    while (!cancelled) Thread.sleep(5)
                    reviewing = false
                    return null
                }
                override fun cancel() { cancelled = true }
                override fun close() {}
            }
        }
        val games = FakeGames(record)
        val board = SlowBoard()
        val state = AnalysisState(Trees(GameTree()))
        state.games = games
        state.attachEngine(board)
        runBlocking {
            state.queueReview(Site.Lichess, "g1")
            val loop = launch { state.runReviewQueue() }
            withTimeout(10_000) { while (!board.reviewing) delay(10) }
            state.openWatched(watched(Player("BotB", 2800, BOT_TITLE)), listOf("BotA"))
            withTimeout(10_000) { while (state.reviewRun != null) delay(10) }
            delay(50)
            assertNull(state.reviewRun, "not started again")
            loop.cancel()
        }
        assertEquals(listOf(Site.Lichess to "g1"), games.queued)
        assertTrue(games.saved.isEmpty())
    }

    /** An engine whose process has ended: every search gives nothing. */
    private class DeadBoard : Analyzer {
        @Volatile var searches = 0
        override val name = "Dead"
        override val alive = false
        override fun analyze(fen: String) {}
        override fun stop() {}
        override fun close() {}
        override fun reviewEngine() = object : ReviewEngine {
            override val name = "Dead"
            override fun search(fen: String, depth: Int, searchmoves: List<String>?): InfoLine? {
                searches++
                return null
            }
            override fun cancel() {}
            override fun close() {}
        }
    }

    @Test
    fun aDeadEngineIsReplacedAndTheReviewGoesOn() {
        val games = FakeGames(record)
        val state = AnalysisState(Trees(GameTree()))
        state.games = games
        var restarts = 0
        state.restartEngine = {
            restarts++
            state.attachEngine(BoardEngine())
        }
        val first = BoardEngine()
        state.attachEngine(first)
        runBlocking { state.queueReview(Site.Lichess, "g1") }
        state.engineDied(first)
        assertEquals(1, restarts)
        // Told again of the old one: already replaced.
        state.engineDied(first)
        assertEquals(1, restarts)
        assertTrue(state.reviewsPending)
        state.drainQueue(games)
        assertEquals(listOf("g1"), games.saved.map { it.first })
        assertEquals(false, state.reviewsPending)
    }

    @Test
    fun anEngineThatKeepsDyingIsGivenUpUntilTheAppIsOpenedAgain() {
        val games = FakeGames(record)
        val state = AnalysisState(Trees(GameTree()))
        state.games = games
        val dead = DeadBoard()
        var works = false
        var restarts = 0
        // Dead at once: attaching it tells so.
        state.restartEngine = {
            restarts++
            state.attachEngine(if (works) BoardEngine() else dead)
        }
        runBlocking { state.queueReview(Site.Lichess, "g1") }
        state.attachEngine(dead)
        assertEquals(AnalysisState.MAX_ENGINE_DEATHS - 1, restarts)
        assertEquals("Stockfish keeps stopping.", state.engineStatus)
        assertEquals(false, state.reviewsPending)
        assertEquals(listOf(Site.Lichess to "g1"), games.queued)
        runBlocking {
            val loop = launch { state.runReviewQueue() }
            delay(100)
            assertEquals(0, dead.searches, "a dead engine was asked")
            works = true
            state.appHidden(true)
            state.appHidden(false)
            withTimeout(10_000) { while (games.saved.isEmpty()) delay(10) }
            loop.cancel()
        }
        assertEquals(AnalysisState.MAX_ENGINE_DEATHS, restarts)
    }

    private val other = record.copy(siteId = "g2", moves = listOf("d2d4", "d7d5", "g1f3"))

    /** Any engine lent by [interruptible]: no result while [bad] says so. */
    private class Trouble(var bad: (fen: String) -> Boolean) {
        val problems = mutableListOf<String>()
        var starts = 0
    }

    /** A state whose engines, each a fresh one, give no result where
     * [trouble] says so. */
    private fun interruptible(games: FakeGames, trouble: Trouble): AnalysisState {
        val state = AnalysisState(Trees(GameTree()))
        fun attach() {
            trouble.starts++
            state.attachEngine(
                BoardEngine(object : ReviewEngine by FakeEngine() {
                    override fun search(fen: String, depth: Int, searchmoves: List<String>?): InfoLine? =
                        if (trouble.bad(fen)) throw EngineException("No result.") else InfoLine(1, 20, 0, null, listOf("a2a3"))
                }),
            )
        }
        state.games = games
        state.restartEngine = ::attach
        state.onReviewProblem = { trouble.problems += it }
        attach()
        return state
    }

    /** A pawn on e4: only in [record]'s game, not in [other]'s. */
    private fun afterE4(fen: String) = "/4P3/" in fen

    /** Runs the queue's loop until [done], then stops it. */
    private fun AnalysisState.runUntil(done: () -> Boolean) = runBlocking {
        val loop = launch { runReviewQueue() }
        withTimeout(10_000) { while (!done()) delay(10) }
        loop.cancel()
    }

    @Test
    fun aSearchWithoutAResultIsMadeAgainByAFreshEngine() {
        val games = FakeGames(record)
        var failures = 1
        val trouble = Trouble { afterE4(it) && failures-- > 0 }
        val state = interruptible(games, trouble)
        runBlocking { state.queueReview(Site.Lichess, "g1") }
        state.drainQueue(games)
        assertEquals(listOf("g1"), games.saved.map { it.first })
        assertEquals(2, trouble.starts)
        assertNull(state.notice)
        assertTrue(trouble.problems.isEmpty())
    }

    @Test
    fun aGameThatAlwaysInterruptsIsSkippedUntilTheAppIsOpenedAgain() {
        val games = FakeGames(record, other)
        val trouble = Trouble(::afterE4)
        val state = interruptible(games, trouble)
        runBlocking {
            state.queueReview(Site.Lichess, "g1")
            state.queueReview(Site.Lichess, "g2")
        }
        state.runUntil { games.saved.isNotEmpty() && state.reviewRun == null }
        assertEquals(listOf("g2"), games.saved.map { it.first })
        // Still queued, but holding up nothing: the board has its engine.
        assertEquals(listOf(Site.Lichess to "g1"), games.queued)
        assertTrue(state.reviewsWaiting.isEmpty())
        assertEquals(false, state.reviewsPending)
        assertNull(state.reviewBusy())
        assertNull(state.engineStatus)
        assertEquals(1, trouble.problems.size)
        assertTrue("lichess g1" in trouble.problems.single(), trouble.problems.single())
        assertTrue("4P3" in trouble.problems.single(), trouble.problems.single())

        // Our bug fixed.
        trouble.bad = { false }
        state.appHidden(true)
        state.appHidden(false)
        assertTrue(state.reviewsPending)
        state.drainQueue(games)
        assertEquals(listOf("g2", "g1"), games.saved.map { it.first })
    }

    @Test
    fun aSkippedGameCanBeCancelled() {
        val games = FakeGames(record)
        val state = interruptible(games, Trouble(::afterE4))
        state.openPlayed(record)
        runBlocking { state.queueReview() }
        state.runUntil { state.reviewsWaiting.isEmpty() }
        assertEquals(AnalysisState.ReviewState.Queued, state.reviewState())
        runBlocking { state.cancelReview() }
        assertTrue(games.queued.isEmpty())
        // Queued again, it is tried again.
        runBlocking { state.queueReview() }
        assertEquals(1, state.reviewsWaiting.size)
    }

    @Test
    fun anEngineThatInterruptsEveryGameIsGivenUpAndNoGameIsSkipped() {
        val games = FakeGames(record, other)
        val trouble = Trouble { true }
        val state = interruptible(games, trouble)
        runBlocking {
            state.queueReview(Site.Lichess, "g1")
            state.queueReview(Site.Lichess, "g2")
        }
        state.runUntil { state.engineStatus == "Stockfish keeps stopping." }
        assertEquals(2 * AnalysisState.MAX_ENGINE_DEATHS, trouble.starts)
        assertEquals(2, games.queued.size)
        assertEquals(2, state.reviewsWaiting.size)
        assertEquals(false, state.reviewsPending)
    }

    @Test
    fun anEngineThatDoesNotStartIsTriedAgain() {
        val state = AnalysisState(Trees(GameTree()))
        var starts = 0
        var works = false
        state.restartEngine = {
            starts++
            if (works) state.attachEngine(BoardEngine()) else state.engineNotStarted("No answer.")
        }
        state.engineNotStarted("No answer.")
        assertEquals(AnalysisState.MAX_ENGINE_DEATHS - 1, starts)
        assertEquals("Engine failed to start: No answer.", state.engineStatus)

        works = true
        state.appHidden(true)
        state.appHidden(false)
        assertNull(state.engineStatus)
    }

    @Test
    fun aCancelledGameLeavesTheQueue() {
        val games = FakeGames(record)
        val state = state(games)
        state.openPlayed(record)
        runBlocking {
            state.queueReview()
            state.cancelReview()
        }
        assertTrue(games.queued.isEmpty())
        assertTrue(state.reviewQueue.isEmpty())
        assertEquals(AnalysisState.ReviewState.NotReviewed, state.reviewState())
        assertTrue(games.saved.isEmpty())
    }

    @Test
    fun aGameNoLongerStoredIsDropped() {
        val games = FakeGames(record)
        val state = state(games)
        state.openPlayed(record)
        runBlocking { state.queueReview() }
        // Its account deleted meanwhile.
        games.records.clear()
        state.drainQueue(games)
        assertTrue(games.saved.isEmpty())
        assertNull(state.boardReview())
    }

    @Test
    fun aSavedReviewIsReadWithItsGame() {
        val games = FakeGames(record)
        games.stored = StoredReview(1, "bxm")
        val state = state(games)
        state.openPlayed(record)
        runBlocking { state.loadReview() }
        assertEquals("bxm", state.boardReview()?.classes)
        assertEquals(MoveClass.BLUNDER, state.classOf(state.tree.root.children.first().children.first()))
    }

    @Test
    fun anOutdatedReviewStaysUntilTheNewOne() {
        val games = FakeGames(record)
        games.stored = StoredReview(1, "bxm", rules = 0)
        val state = state(games)
        state.openPlayed(record)
        runBlocking { state.loadReview() }
        assertEquals(AnalysisState.ReviewState.Done, state.reviewState())
        assertEquals(true, state.boardReview()?.outdated)

        runBlocking { state.queueReview() }
        assertEquals(AnalysisState.ReviewState.Queued, state.reviewState())
        assertEquals("bxm", state.boardReview()?.classes)
        // Cancelled: as before.
        runBlocking { state.cancelReview() }
        assertEquals(AnalysisState.ReviewState.Done, state.reviewState())
        assertEquals("bxm", state.boardReview()?.classes)

        runBlocking { state.queueReview() }
        state.drainQueue(games)
        assertEquals("eee", state.boardReview()?.classes)
        assertEquals(false, state.boardReview()?.outdated)
    }

    @Test
    fun aGameWithoutAMoveByEachSideIsNotReviewed() {
        val short = record.copy(moves = listOf("e2e4"))
        val games = FakeGames(short)
        val state = state(games)
        state.openPlayed(short)
        assertEquals(AnalysisState.ReviewState.TooShort, state.reviewState())
        // Queued before such games were refused: it leaves the queue.
        runBlocking { state.queueReview() }
        state.drainQueue(games)
        assertTrue(games.saved.isEmpty())
    }

    @Test
    fun aGameIsQueuedFromTheListWithoutOpeningIt() {
        val games = FakeGames(record)
        val state = state(games)
        runBlocking { state.queueReview(Site.Lichess, "g1") }
        assertEquals(listOf(Site.Lichess to "g1"), state.reviewQueue)
        // The empty board is untouched, and the review is saved all the same.
        assertEquals(AnalysisState.ReviewState.Anonymous, state.reviewState())
        state.drainQueue(games)
        assertEquals(listOf("g1"), games.saved.map { it.first })
        assertEquals(1, state.reviewsRevision)
    }

    @Test
    fun anAnonymousBoardIsNotReviewed() {
        val games = FakeGames(record)
        val state = AnalysisState(Trees(GameTree.fromUci(null, moves)!!))
        state.games = games
        state.attachEngine(BoardEngine())
        assertEquals(AnalysisState.ReviewState.Anonymous, state.reviewState())
        runBlocking { state.queueReview() }
        assertTrue(games.queued.isEmpty())
    }

    @Test
    fun onlyAStoredGameHasTheReviewTab() {
        val state = state(FakeGames(record))
        assertEquals(PortraitTab.entries - PortraitTab.Review, PortraitTab.entries.filter(state::hasTab))
        state.openPlayed(record)
        assertEquals(PortraitTab.entries.toList(), PortraitTab.entries.filter(state::hasTab))
        // Too short to review: its tab says so.
        state.openPlayed(record.copy(siteId = "g2", moves = listOf("e2e4")))
        assertTrue(state.hasTab(PortraitTab.Review))
    }

    @Test
    fun noReviewWithoutAnEngineThatCanReview() {
        val state = state(FakeGames(record), BoardEngine(reviewer = null))
        state.openPlayed(record)
        assertEquals(AnalysisState.ReviewState.NoEngine, state.reviewState())
    }
}
