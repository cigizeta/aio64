package io.github.cigizeta.aio64.ui

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.GameRef
import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.LiveGame
import io.github.cigizeta.aio64.chess.START_FEN
import io.github.cigizeta.aio64.chess.Trees
import io.github.cigizeta.aio64.chess.WatchedGame
import io.github.cigizeta.aio64.engine.Analyzer
import io.github.cigizeta.aio64.engine.InfoLine
import io.github.cigizeta.aio64.lichess.BOT_TITLE
import io.github.cigizeta.aio64.lichess.GameClocks
import io.github.cigizeta.aio64.lichess.GameEnding
import io.github.cigizeta.aio64.lichess.GamePlayers
import io.github.cigizeta.aio64.lichess.Player
import io.github.cigizeta.aio64.lichess.TvGame
import io.github.cigizeta.aio64.lichess.WatchedState
import io.github.cigizeta.aio64.toSession
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What is allowed on a watched game, while it runs and after. */
class WatchedGameTest {
    private class FakeEngine : Analyzer {
        val calls = mutableListOf<String>()
        override val name = "Fake"
        override fun analyze(fen: String) { calls += "analyze" }
        override fun stop() { calls += "stop" }
        override fun close() { calls += "close" }
    }

    private fun tree(betweenBots: Boolean, over: Boolean = false) =
        GameTree.fromUci(null, listOf("e2e4", "e7e5"), ref = GameRef("lichess", "g1"))!!.also {
            it.watched = WatchedGame("g1", betweenBots, over)
        }

    /** On the board, with the engine's lines known for its position. */
    private fun state(tree: GameTree): Pair<AnalysisState, FakeEngine> {
        val state = AnalysisState(Trees(tree))
        val engine = FakeEngine()
        state.attachEngine(engine)
        state.onEngineLines(START_FEN, listOf(InfoLine(1, 30, 30, null, listOf("e2e4"))))
        return state to engine
    }

    @Test
    fun theRuleInOneTable() {
        fun allowed(tree: GameTree) = Triple(tree.engineAllowed, tree.booksAllowed, tree.analysisAllowed)
        assertEquals(Triple(true, true, true), allowed(GameTree()))
        assertEquals(Triple(false, true, false), allowed(GameTree(live = LiveGame("g", Color.WHITE))))
        assertEquals(Triple(true, false, false), allowed(tree(betweenBots = true)))
        assertEquals(Triple(false, false, false), allowed(tree(betweenBots = false)))
        // The end changes nothing...
        assertEquals(Triple(true, false, false), allowed(tree(betweenBots = true, over = true)))
        assertEquals(Triple(false, false, false), allowed(tree(betweenBots = false, over = true)))
        // ...but that a human's game can then be copied.
        assertTrue(GameTree().copyAllowed)
        assertFalse(GameTree(live = LiveGame("g", Color.WHITE)).copyAllowed)
        assertTrue(tree(betweenBots = true).copyAllowed)
        assertFalse(tree(betweenBots = false).copyAllowed)
        assertTrue(tree(betweenBots = false, over = true).copyAllowed)
    }

    @Test
    fun withAHumanPlayingStockfishNeverStarts() {
        val (state, engine) = state(tree(betweenBots = false))
        state.last()
        state.first()
        state.toggleEnginePause()
        assertFalse("analyze" in engine.calls)
        assertFalse(state.enginePaused)
        assertNull(state.resultFor(START_FEN), "not even what is known from elsewhere")
        assertFalse(state.copyAllowed, "nor can anything be copied")
        assertNull(state.questionHere())
    }

    @Test
    fun betweenBotsStockfishRunsButNothingCanBeAsked() {
        val (state, engine) = state(tree(betweenBots = true))
        assertEquals("analyze", engine.calls.last())
        assertNotNull(state.resultFor(START_FEN))
        assertNull(state.questionHere())
        assertFalse(state.askWaitsForDepth())
        assertFalse(state.canPaste())
    }

    @Test
    fun noMoveCanBeMadeNorOnceTheGameIsOver() {
        for (betweenBots in listOf(true, false)) {
            val tree = tree(betweenBots)
            val (state, _) = state(tree)
            val d4 = state.tree.current.position.legalMoves.first { it.uci == "d2d4" }
            assertFalse(state.canMoveHere())
            state.play(d4)
            assertEquals(1, tree.root.children.size)
            // Stepping through the game is free.
            state.last()
            assertEquals(2, state.tree.current.ply)

            tree.watched = tree.watched?.copy(over = true)
            state.first()
            assertFalse(state.canMoveHere())
            state.play(d4)
            assertEquals(1, tree.root.children.size)
        }
    }

    @Test
    fun noNotesDuringTheGameNorAfter() {
        assertNull(state(tree(betweenBots = true)).first.noteHere)
        assertNull(state(tree(betweenBots = true, over = true)).first.noteHere)
    }

    // --- The board, from the list and the stream ---

    private val bot = Player("BotA", 2900, BOT_TITLE)
    private val otherBot = Player("BotB", 2800, BOT_TITLE)
    private val human = Player("Alice", 2000)
    private fun listed(white: Player, black: Player) = TvGame("g1", "BotA", "3+2", null, GamePlayers(white, black))

    private fun told(vararg moves: String, white: Player = bot, black: Player = otherBot, ending: GameEnding? = null) =
        WatchedState("g1", GamePlayers(white, black), "Rated blitz game", moves.toList(), List(moves.size + 1) { GameClocks(180 - it, 180) }, ending)

    /** The app, with [game] opened from TV. */
    private fun opened(game: TvGame, accounts: List<String> = listOf("bota")): AnalysisState {
        val state = AnalysisState(Trees(GameTree()))
        state.useOneBoard()
        state.showTab(HomeTab.More)
        state.tvOpen = true
        state.openWatched(game, accounts)
        return state
    }

    @Test
    fun aGameOpensOnItsOwnBoardAndBackReturnsToTv() {
        val state = opened(listed(human, bot))
        assertTrue(state.boardShown)
        assertFalse(state.tvOpen)
        assertTrue(state.tree.isWatching)
        assertFalse(state.engineAllowed)
        assertEquals(2,state.trees.list.size, "the Analysis board stays")
        assertEquals("BotA", state.tree.headers["Black"])
        assertFalse(state.place.board, "not where a restart goes")

        assertTrue(state.portraitBack())
        assertTrue(state.tvOpen)
        assertFalse(state.boardShown)
        state.tvOpen = false
        state.showAnalysis()
        assertNull(state.tree.watched)

        // Another game takes the board of the first.
        state.openWatched(listed(bot, otherBot).copy(gameId = "g2"), listOf("BotA"))
        assertEquals(listOf("g2"), state.trees.list.mapNotNull { it.watched?.gameId })
    }

    @Test
    fun aWatchedGameHasOnlyItsMoves() {
        for (over in listOf(false, true)) {
            val (state, _) = state(tree(betweenBots = true, over = over))
            assertEquals(listOf(PortraitTab.Moves), PortraitTab.entries.filter(state::hasTab))
        }
    }

    @Test
    fun theWatchedAccountIsAtTheBottomWhiteWhenBothAre() {
        assertFalse(opened(listed(bot, human)).tree.flipped)
        assertTrue(opened(listed(human, bot)).tree.flipped)
        // A person can be the watched one.
        assertTrue(opened(listed(bot, human), listOf("alice")).tree.flipped)
        assertFalse(opened(listed(otherBot, bot), listOf("BotA", "BotB")).tree.flipped)
    }

    @Test
    fun aVariantIsNotOpened() {
        val state = opened(listed(bot, otherBot).copy(variant = "atomic"))
        assertFalse(state.boardShown)
        assertNull(state.tree.watched)
    }

    @Test
    fun aNewMoveLeavesTheBoardAloneWhileAnEarlierOneIsShown() {
        val state = opened(listed(bot, otherBot))
        state.applyWatched(told("e2e4"))
        assertEquals("e4", state.tree.current.san)
        state.applyWatched(told("e2e4", "e7e5"))
        assertEquals("e5", state.tree.current.san, "at the latest move, the board goes along")
        assertEquals(GameClocks(178, 180), state.watchedClocks())

        state.back()
        state.applyWatched(told("e2e4", "e7e5", "g1f3"))
        assertEquals("e4", state.tree.current.san)
        assertEquals(GameClocks(179, 180), state.watchedClocks(), "the clocks of the move shown")
        assertEquals(3, state.tree.end.ply)
        state.last()
        assertEquals("Nf3", state.tree.current.san)
    }

    @Test
    fun aStreamOpenedAgainNeitherRepeatsNorLosesMoves() {
        val state = opened(listed(bot, otherBot))
        val moves = arrayOf("e2e4", "e7e5", "g1f3", "b8c6")
        state.applyWatched(told(*moves.copyOf(3).requireNoNulls()))
        // From the start again: nothing moves until it is past what is known.
        for (n in 0..4) {
            state.applyWatched(told(*moves.take(n).toTypedArray()))
            assertEquals(maxOf(n, 3), state.tree.end.ply)
            assertEquals(maxOf(n, 3), state.tree.current.ply)
            assertNotNull(state.watchedClocks())
        }
        assertEquals(moves.toList(), state.tree.end.path().map { it.move?.uci })
    }

    @Test
    fun movesThatChangedRebuildTheGame() {
        val state = opened(listed(human, bot))
        state.applyWatched(told("e2e4", "e7e5", white = human, black = bot))
        state.applyWatched(told("e2e4", "c7c5", "g1f3", white = human, black = bot))
        assertEquals(listOf("e4", "c5", "Nf3"), state.tree.end.path().map { it.san })
        assertTrue(state.tree.current === state.tree.end)
        assertTrue(state.tree.flipped)
        assertTrue(state.tree.isWatching)
        assertFalse(state.engineAllowed)
    }

    @Test
    fun untilThePlayersAreKnownAHumanMayBePlaying() {
        val state = opened(TvGame("g1", "BotA", "3+2", null, players = null))
        assertFalse(state.engineAllowed)
        state.applyWatched(told("e2e4"))
        assertTrue(state.engineAllowed)
    }

    @Test
    fun theEndOnlyAddsTheResult() {
        val state = opened(listed(human, bot))
        val moves = arrayOf("f2f3", "e7e5", "g2g4", "d8h4")
        state.applyWatched(told(*moves, white = human, black = bot))
        assertNull(gameEnd(state.tree))
        state.applyWatched(told(*moves, white = human, black = bot, ending = GameEnding("mate", Color.BLACK)))
        assertFalse(state.tree.isWatching)
        assertFalse(state.engineAllowed || state.booksAllowed || state.analysisAllowed)
        assertTrue(state.copyAllowed)
        assertEquals("0-1 · Checkmate", gameEnd(state.tree))
        assertEquals(GameClocks(176, 180), state.watchedClocks())
        assertNull(state.noteHere)

        // Nothing late changes it.
        state.applyWatched(told("d2d4"))
        assertEquals("Qh4#", state.tree.end.san)
        assertTrue(state.portraitBack())
        assertTrue(state.tvOpen)
    }

    @Test
    fun drawsAndAbortedGames() {
        val drawn = opened(listed(bot, otherBot))
        drawn.applyWatched(told("e2e4", ending = GameEnding("draw", null)))
        assertEquals("½-½ · Draw agreed", gameEnd(drawn.tree))
        val aborted = opened(listed(bot, otherBot))
        aborted.applyWatched(told(ending = GameEnding("aborted", null)))
        assertEquals("Game aborted", gameEnd(aborted.tree))
    }

    @Test
    fun aWatchedGameIsNotSaved() {
        val state = opened(listed(bot, otherBot))
        val session = state.trees.toSession(null)
        assertEquals(1, session.trees.size)
        assertEquals(0, session.currentTree)
    }

    @Test
    fun realTimeClocksInWords() {
        assertEquals("0:07", clockText(7))
        assertEquals("2:05", clockText(125))
        assertEquals("1:02:05", clockText(3725))
        assertEquals("?", clockText(null))
    }

    @Test
    fun theClockOfTheSideToMoveRunsAtTheLatestMove() {
        val state = opened(listed(bot, otherBot))
        state.applyWatched(told("e2e4"))
        assertNull(state.watchedRunning(), "not before both have moved")
        state.applyWatched(told("e2e4", "e7e5"))
        assertEquals(Color.WHITE, state.watchedRunning())
        state.back()
        assertNull(state.watchedRunning(), "an earlier move is shown")
        state.last()

        // No connection: still, also while a new stream tells the old moves.
        state.watchedDropped()
        assertNull(state.watchedRunning())
        state.applyWatched(told("e2e4", "e7e5"))
        assertNull(state.watchedRunning())
        state.applyWatched(told("e2e4", "e7e5", "g1f3"))
        assertEquals(Color.BLACK, state.watchedRunning())

        state.applyWatched(told("e2e4", "e7e5", "g1f3", ending = GameEnding("resign", Color.WHITE)))
        assertNull(state.watchedRunning())
        assertEquals(state.watchedClocks(), state.watchedClocksNow())
    }

    @Test
    fun onlyTheLatestOfManyMovesIsSearched() {
        val state = opened(listed(bot, otherBot))
        val engine = FakeEngine()
        state.attachEngine(engine)
        engine.calls.clear()
        state.watchedArrived(told("e2e4"))
        state.watchedArrived(told("e2e4", "e7e5"))
        assertFalse("analyze" in engine.calls)
        state.watchedSettled()
        assertEquals(1, engine.calls.count { it == "analyze" })
    }

    @Test
    fun eachStripShowsItsSidesPoints() {
        fun points(result: String?) = pointsOf(result, white = true) to pointsOf(result, white = false)
        assertEquals("1" to "0", points("1-0"))
        assertEquals("0" to "1", points("0-1"))
        assertEquals("½" to "½", points("1/2-1/2"))
        assertEquals(null to null, points("*"))
        assertEquals(null to null, points(null))
    }

    @Test
    fun aClockRunsDownToZeroAtMost() {
        assertEquals(GameClocks(5, 60), GameClocks(8, 60).runDown(Color.WHITE, 3))
        assertEquals(GameClocks(8, 0), GameClocks(8, 60).runDown(Color.BLACK, 90))
        assertEquals(GameClocks(null, 60), GameClocks(null, 60).runDown(Color.WHITE, 3))
    }
}
