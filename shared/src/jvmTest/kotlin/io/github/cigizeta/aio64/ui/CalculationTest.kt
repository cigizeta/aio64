package io.github.cigizeta.aio64.ui

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.START_FEN
import io.github.cigizeta.aio64.chess.Trees
import io.github.cigizeta.aio64.games.GameRecord
import io.github.cigizeta.aio64.lichess.GameFull
import io.github.cigizeta.aio64.lichess.GameState
import io.github.cigizeta.aio64.lichess.GameUpdate
import io.github.cigizeta.aio64.lichess.LiveSync
import io.github.cigizeta.aio64.lichess.OngoingGame
import io.github.cigizeta.aio64.lichess.Player
import io.github.cigizeta.aio64.notes.NoteStore
import io.github.cigizeta.aio64.settings.Site
import io.github.cigizeta.aio64.toSession
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Trying moves in an ongoing game, on a copy that can send nothing. */
class CalculationTest {
    private val opening = listOf("e2e4", "e7e5")
    private val sent = mutableListOf<String>()

    private fun gameState(moves: List<String>, bdraw: Boolean = false) = GameState(
        moves = moves, whiteMillis = 1000, blackMillis = 1000, status = "started", winner = null,
        whiteOffersDraw = false, blackOffersDraw = bdraw,
    )

    private fun full(moves: List<String>) =
        GameUpdate.Full(GameFull("g1", Player("Me", 1800), Player("Bob", 1900), true, null, gameState(moves)))

    private fun open(state: AnalysisState) = state.openLive(
        OngoingGame(
            gameId = "g1", myColor = Color.WHITE, opponent = Player("Bob", 1900), isMyTurn = true,
            secondsLeft = 1000, fen = START_FEN, lastMove = null, rated = true,
        ),
        me = "Me",
    )

    /** White's ongoing game g1 on the phone's board, after [moves]. */
    private fun playing(moves: List<String> = opening) = AnalysisState(Trees(GameTree())).also {
        it.useOneBoard()
        it.keepEndedOnPlayingBoard = true
        it.onLiveMove = { _, m -> sent += m.uci }
        open(it)
        it.applyLive("g1", full(moves))
        it.syncChanged("g1", LiveSync.Live)
    }

    private fun AnalysisState.playAll(vararg uci: String) {
        for (move in uci) play(assertNotNull(tree.current.position.moveFromUci(move), move))
    }

    private fun line(tree: GameTree) = tree.end.path().map { it.move!!.uci }

    private fun record() = GameRecord(
        site = Site.Lichess, siteId = "g1", white = "Me", black = "Bob", whiteRating = 1800, blackRating = 1900,
        result = "1-0", termination = "resignation", timeControl = "3d", rated = true,
        startedAt = 1_000, endedAt = 2_000, initialFen = null, moves = opening,
    )

    @Test
    fun bothSidesMovesAreTriedAndNeverSent() {
        val state = playing()
        state.calculate()
        assertTrue(state.calculating)
        assertFalse(state.isLive)
        assertFalse(state.inPlayMode, "the board is brown")
        assertEquals("Bob", state.tree.headers["Black"])
        assertEquals(2, state.tree.calculatedFrom)

        state.playAll("g1f3", "b8c6", "f1b5")
        assertNull(state.pendingMove)
        state.confirmMove()
        assertTrue(sent.isEmpty())
        assertNull(state.outgoing)
        assertEquals(opening + listOf("g1f3", "b8c6", "f1b5"), line(state.tree))

        // Back: the game, as it was; Back again: its list.
        assertTrue(state.portraitBack())
        assertFalse(state.calculating)
        assertTrue(state.isLive && state.boardShown)
        assertEquals(opening, line(state.tree))
        assertTrue(state.canMoveHere())
        assertTrue(state.portraitBack())
        assertTrue(state.ongoingShown)
    }

    @Test
    fun theOngoingGameAndItsCalculationHaveTheSameTabs() {
        val inPlay = listOf(PortraitTab.Moves, PortraitTab.Explorer, PortraitTab.Wikibook, PortraitTab.Notes)
        val state = playing()
        assertEquals(inPlay, PortraitTab.entries.filter(state::hasTab))
        state.calculate()
        assertEquals(inPlay, PortraitTab.entries.filter(state::hasTab))
    }

    @Test
    fun itStartsFromAnyPositionAndOnEitherTurn() {
        val state = playing(listOf("e2e4"))
        assertFalse(state.canMoveHere(), "the opponent's turn")
        state.calculate()
        state.playAll("c7c5")
        state.leaveCalculation()

        state.first()
        state.calculate()
        assertEquals(0, state.tree.calculatedFrom)
        assertEquals(0, state.tree.end.ply, "only up to the position shown")
        state.playAll("d2d4")
        state.leaveCalculation()
        assertEquals(0, state.tree.current.ply, "where the game was left")
        assertEquals(listOf("e2e4"), line(state.tree))
    }

    @Test
    fun itIsOneLine() {
        val state = playing()
        state.calculate()
        state.playAll("g1f3", "b8c6")
        // The same move again keeps what follows it.
        state.back()
        state.back()
        state.playAll("g1f3")
        assertEquals(opening + listOf("g1f3", "b8c6"), line(state.tree))
        // Another one replaces it.
        state.back()
        state.playAll("f1c4")
        assertEquals(opening + "f1c4", line(state.tree))
        assertEquals(1, state.tree.end.parent!!.children.size)
        assertEquals(2, state.tree.calculatedFrom)

        // Before the start of the line: fewer moves are the game's own.
        state.first()
        state.forward()
        state.playAll("c7c5")
        assertEquals(listOf("e2e4", "c7c5"), line(state.tree))
        assertEquals(1, state.tree.calculatedFrom)
        state.leaveCalculation()
        assertEquals(opening, line(state.tree))
    }

    @Test
    fun notWhileSomethingWaitsNorOnceOver() {
        val state = playing()
        state.playAll("g1f3")
        assertFalse(state.canCalculate(), "a move waits for confirmation")
        state.calculate()
        assertFalse(state.calculating)
        state.confirmMove()
        assertFalse(state.canCalculate(), "on its way")
        state.sendDone(state.sendSerial)
        assertTrue(state.canCalculate())

        state.applyLive("g1", GameUpdate.State(gameState(opening + listOf("g1f3", "b8c6"), bdraw = true)))
        assertFalse(state.canCalculate(), "a draw offer waits")
        state.applyLive("g1", GameUpdate.State(gameState(opening + listOf("g1f3", "b8c6"))))
        assertTrue(state.canCalculate())
        state.ask(AnalysisState.PlayAction.RESIGN)
        assertFalse(state.canCalculate(), "Resign? waits")
        state.cancelAction()

        state.liveEnded(record())
        assertFalse(state.canCalculate(), "over")

        assertFalse(AnalysisState(Trees(GameTree())).canCalculate(), "not a game")
    }

    @Test
    fun nothingThatCouldHelp() {
        val state = playing()
        state.notes = NotesState(NoteStore(Files.createTempDirectory("notes").toFile()))
        state.calculate()
        assertTrue(state.booksAllowed)
        assertFalse(state.engineAllowed || state.copyAllowed || state.analysisAllowed)
        assertFalse(state.onAnalysisBoard)
        assertFalse(state.canPaste())
        assertNotNull(state.askRefusal())
        // It must not pass for a finished game either.
        assertNull(state.reviewKey())
        assertNull(state.isStudied())
        assertNull(state.gamePage())
        // Notes are read, not written.
        assertNotNull(state.noteHere)
        state.editNote()
        assertNull(state.notes!!.editing)
    }

    @Test
    fun theOpponentsMoveIsSeenOnReturn() {
        val state = playing(listOf("e2e4"))
        state.calculate()
        state.playAll("c7c5")
        state.applyLive("g1", full(opening))
        assertEquals(listOf("e2e4", "c7c5"), line(state.tree))
        assertEquals("c5", state.tree.current.san)

        state.leaveCalculation()
        assertEquals(opening, line(state.tree))
        assertTrue(state.tree.current === state.tree.end)
        assertTrue(state.canMoveHere())
    }

    @Test
    fun theGamesEndIsSeenOnReturn() {
        val state = playing()
        state.calculate()
        state.playAll("g1f3")
        state.liveEnded(record())
        assertTrue(state.calculating)
        assertNull(state.endedOnBoard())
        state.leaveCalculation()
        assertEquals(record(), state.endedOnBoard())
    }

    @Test
    fun anotherBoardEndsIt() {
        val state = playing()
        state.calculate()
        state.playAll("g1f3")
        // As a notification tapped.
        open(state)
        assertFalse(state.calculating)
        assertTrue(state.isLive)
        assertEquals(opening, line(state.tree))

        state.calculate()
        state.showAnalysis()
        assertFalse(state.calculating)
        assertTrue(state.onAnalysisBoard)
    }

    @Test
    fun theSessionKeepsTheGameAlone() {
        val state = playing()
        val before = state.trees.toSession(window = null, realMoves = state::realMoves)
        state.calculate()
        state.playAll("g1f3")
        assertEquals(before, state.trees.toSession(window = null, realMoves = state::realMoves))
    }
}
