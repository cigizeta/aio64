package io.github.cigizeta.aio64.ui

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.LiveGame
import io.github.cigizeta.aio64.chess.Move
import io.github.cigizeta.aio64.chess.START_FEN
import io.github.cigizeta.aio64.chess.Trees
import io.github.cigizeta.aio64.engine.InfoLine
import io.github.cigizeta.aio64.games.GameRecord
import io.github.cigizeta.aio64.lichess.GameFull
import io.github.cigizeta.aio64.lichess.GameState
import io.github.cigizeta.aio64.lichess.GameUpdate
import io.github.cigizeta.aio64.lichess.OngoingGame
import io.github.cigizeta.aio64.lichess.Player
import io.github.cigizeta.aio64.settings.Site
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LiveGameTest {
    private fun ongoing(id: String = "g1", color: Color = Color.WHITE, fen: String = START_FEN) = OngoingGame(
        gameId = id, myColor = color, opponent = Player("Bob", 1900), isMyTurn = true,
        secondsLeft = 1000, fen = fen, lastMove = null, rated = true,
    )

    private fun move(state: AnalysisState, uci: String): Move =
        assertNotNull(state.tree.current.position.legalMoves.firstOrNull { it.uci == uci }, uci)

    @Test
    fun nothingThatCouldHelpInALiveGame() {
        val state = AnalysisState(Trees(GameTree()))
        state.openLive(ongoing(), me = "Me")
        assertTrue(state.isLive)
        assertEquals("Lichess: vs Bob", state.trees.label(state.trees.currentIndex))

        // Engine lines known for the same position (from an analysis) stay hidden.
        state.onEngineLines(START_FEN, listOf(InfoLine(multipv = 1, depth = 30, cp = 20, mate = null, pv = listOf("e2e4"))))
        assertNull(state.resultFor(START_FEN))
        assertFalse(state.canExplainHere())
        assertFalse(state.canDeleteHere())
        assertFalse(state.canPaste())
        assertEquals("Not during a live game.", state.paste(START_FEN))
        assertEquals(2, state.trees.list.size, "nothing was pasted")
        state.toggleEnginePause()
        assertFalse(state.enginePaused, "the depth square does nothing")

        // Back in the analysis tree, everything works again.
        state.selectTree(0)
        assertFalse(state.isLive)
        assertTrue(state.canExplainHere())
        assertTrue(state.canPaste())
    }

    @Test
    fun onlyMyMovesOnMyTurnAtTheEnd() {
        val state = AnalysisState(Trees(GameTree()))
        val sent = mutableListOf<String>()
        state.onLiveMove = { live, m -> sent += "${live.gameId} ${m.uci}" }
        state.openLive(ongoing(color = Color.WHITE), me = "Me")
        assertTrue(state.canMoveHere())

        state.play(move(state, "e2e4"))
        // Shown, not sent: every move in a live game is confirmed first.
        assertTrue(sent.isEmpty())
        assertEquals("e4", state.pendingMove?.san)
        state.confirmMove()
        assertEquals(listOf("g1 e2e4"), sent)
        assertNull(state.pendingMove)
        // Now Black (the opponent) is to move: the board takes nothing.
        assertFalse(state.canMoveHere())
        state.press(52) // e7 is square 52 (a1 = 0): a black pawn
        assertNull(state.selected)

        // Stepping back is allowed, but no variation can be played there.
        state.back()
        assertFalse(state.canMoveHere())
        state.play(move(state, "d2d4"))
        assertEquals(listOf("g1 e2e4"), sent)
        assertEquals(1, state.tree.root.children.size)
    }

    @Test
    fun aMoveWaitingForConfirmationCanBeTakenBack() {
        val state = AnalysisState(Trees(GameTree()))
        val sent = mutableListOf<String>()
        state.onLiveMove = { _, m -> sent += m.uci }
        state.openLive(ongoing(), me = "Me")

        state.play(move(state, "e2e4"))
        assertFalse(state.canMoveHere(), "one move at a time")
        state.cancelMove()
        assertNull(state.pendingMove)
        assertEquals(0, state.tree.end.ply)
        assertTrue(state.canMoveHere())

        // Another move instead; leaving the tree takes it back unsent.
        state.play(move(state, "d2d4"))
        state.selectTree(0)
        assertNull(state.pendingMove)
        assertEquals(0, state.trees.list[1].end.ply)
        assertTrue(sent.isEmpty())
    }

    @Test
    fun blackIsFlippedAndWaits() {
        val state = AnalysisState(Trees(GameTree()))
        state.openLive(ongoing(color = Color.BLACK), me = "Me")
        assertTrue(state.tree.flipped)
        assertFalse(state.canMoveHere(), "White to move")
        assertEquals("Me", state.tree.headers["Black"])
    }

    @Test
    fun openingTwiceSelectsTheSameTree() {
        val state = AnalysisState(Trees(GameTree()))
        state.openLive(ongoing(), me = "Me")
        state.selectTree(0)
        state.openLive(ongoing(), me = "Me")
        assertEquals(2, state.trees.list.size)
        assertEquals(1, state.trees.currentIndex)
    }

    @Test
    fun theEndMakesItAnOrdinaryPlayedGame() {
        val state = AnalysisState(Trees(GameTree()))
        state.openLive(ongoing(), me = "Me")
        state.play(move(state, "e2e4"))
        state.confirmMove()
        val record = GameRecord(
            site = Site.Lichess, siteId = "g1", white = "Me", black = "Bob", whiteRating = 1800, blackRating = 1900,
            result = "1-0", termination = "resignation", timeControl = "3d", rated = true,
            startedAt = 1_000, endedAt = 2_000, initialFen = null, moves = listOf("e2e4", "e7e5", "g1f3"),
        )
        state.liveEnded(record)
        assertFalse(state.isLive)
        assertTrue(state.tree.isPlayedGame)
        assertEquals("1-0", state.tree.headers["Result"])
        assertNotNull(state.tree.headers["EndDate"])
        assertEquals(listOf("e2e4", "e7e5", "g1f3"), state.tree.end.path().map { it.move!!.uci })
        // The board was at the end: it follows to the new end.
        assertTrue(state.tree.current === state.tree.end)
        assertTrue(state.canExplainHere())
        assertTrue(state.canPaste())
    }

    @Test
    fun aTreeOpenedMidGameIsRebuiltFromTheWholeGame() {
        val afterE4 = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1"
        val state = AnalysisState(Trees(GameTree()))
        state.openLive(ongoing(color = Color.BLACK, fen = afterE4), me = "Me")
        val record = GameRecord(
            site = Site.Lichess, siteId = "g1", white = "Bob", black = "Me", whiteRating = 1900, blackRating = 1800,
            result = "0-1", termination = "resignation", timeControl = "3d", rated = true,
            startedAt = 1_000, endedAt = 2_000, initialFen = null, moves = listOf("e2e4", "e7e5"),
        )
        state.liveEnded(record)
        assertFalse(state.isLive)
        assertEquals(START_FEN, state.tree.root.position.fen)
        assertEquals(2, state.tree.end.ply)
        assertTrue(state.tree.flipped)
    }

    private fun gameState(moves: List<String>, wdraw: Boolean = false, bdraw: Boolean = false) = GameState(
        moves = moves, whiteMillis = 1000, blackMillis = 1000, status = "started", winner = null,
        whiteOffersDraw = wdraw, blackOffersDraw = bdraw,
    )

    @Test
    fun theStreamBringsTheMovesAndTheDrawOffers() {
        val afterE4 = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1"
        val state = AnalysisState(Trees(GameTree()))
        // Opened from the listed position: the moves are not known yet.
        state.openLive(ongoing(color = Color.WHITE, fen = afterE4), me = "Me")

        val full = GameFull(
            gameId = "g1", white = Player("Me", 1800), black = Player("Bob", 1910), rated = true,
            initialFen = null, state = gameState(listOf("e2e4", "e7e5")),
        )
        state.applyLive("g1", GameUpdate.Full(full))
        assertEquals(START_FEN, state.tree.root.position.fen, "rebuilt from the game's start")
        assertEquals(listOf("e2e4", "e7e5"), state.tree.end.path().map { it.move!!.uci })
        assertTrue(state.tree.current === state.tree.end)
        assertTrue(state.isLive)
        assertEquals("1910", state.tree.headers["BlackElo"])
        assertTrue(state.canMoveHere())

        // The opponent offers a draw; then plays on instead.
        state.applyLive("g1", GameUpdate.State(gameState(listOf("e2e4", "e7e5"), bdraw = true)))
        assertTrue(state.opponentOffersDraw())
        assertFalse(state.iOfferDraw())
        state.applyLive("g1", GameUpdate.State(gameState(listOf("e2e4", "e7e5", "g1f3", "b8c6"))))
        assertFalse(state.opponentOffersDraw())
        assertEquals(4, state.tree.end.ply)
    }

    @Test
    fun aMoveLichessRefusesLeavesTheBoard() {
        val state = AnalysisState(Trees(GameTree()))
        state.openLive(ongoing(), me = "Me")
        val e4 = move(state, "e2e4")
        state.play(e4)
        state.confirmMove()
        state.moveRefused("g1", e4, "not your turn")
        assertEquals(0, state.tree.end.ply)
        assertEquals("Move not sent: not your turn", state.notice)
    }

    @Test
    fun analysisModeTriesAreNeverSentAndNeverMixWithPlay() {
        val state = AnalysisState(Trees(GameTree()))
        val sent = mutableListOf<String>()
        state.onLiveMove = { _, m -> sent += m.uci }
        state.openLive(ongoing(), me = "Me")
        state.applyLive("g1", GameUpdate.Full(GameFull("g1", Player("Me", 1), Player("Bob", 1), true, null, gameState(listOf("e2e4", "e7e5")))))
        assertTrue(state.inPlayMode)

        state.toggleLiveMode()
        assertTrue(state.inAnalysisMode)
        assertFalse(state.inPlayMode)
        // Still no help of any kind.
        assertFalse(state.canExplainHere())
        assertFalse(state.canPaste())
        // Any piece, anywhere, even the opponent's, even back in the game.
        state.play(move(state, "g1f3"))
        state.play(move(state, "b8c6"))
        assertNull(state.pendingMove)
        state.first()
        state.play(move(state, "d2d4"))
        assertTrue(state.canDeleteHere(), "a try can be deleted")
        assertTrue(sent.isEmpty())

        // A draw offer (no new move) leaves the tries alone.
        state.applyLive("g1", GameUpdate.State(gameState(listOf("e2e4", "e7e5"), bdraw = true)))
        assertEquals(2, state.tree.root.children.size)

        // Back to play: tries gone, board at the latest position.
        state.toggleLiveMode()
        assertTrue(state.inPlayMode)
        assertEquals(1, state.tree.root.children.size)
        assertEquals(listOf("e2e4", "e7e5"), state.tree.end.path().map { it.move!!.uci })
        assertTrue(state.tree.current === state.tree.end)
        state.goTo(state.tree.end.parent!!)
        assertFalse(state.canDeleteHere(), "a real move can never be deleted")
    }

    @Test
    fun anArrivingMoveWaitsForPlayMode() {
        val state = AnalysisState(Trees(GameTree()))
        state.openLive(ongoing(color = Color.BLACK), me = "Me")
        state.applyLive("g1", GameUpdate.Full(GameFull("g1", Player("Bob", 1), Player("Me", 1), true, null, gameState(emptyList()))))
        state.toggleLiveMode()
        state.play(move(state, "d2d4"))

        // The opponent really plays e4: in-game analysis is not disturbed.
        state.applyLive("g1", GameUpdate.State(gameState(listOf("e2e4"))))
        assertTrue(state.inAnalysisMode)
        assertEquals(listOf("d2d4"), state.tree.root.children.map { it.move!!.uci })
        assertEquals("d4", state.tree.current.san)

        // Back in play mode: the tries go, the arrived move is seen.
        state.toggleLiveMode()
        assertEquals(listOf("e2e4"), state.tree.root.children.map { it.move!!.uci })
        assertTrue(state.tree.current === state.tree.end)
        assertTrue(state.canMoveHere(), "Black to move: my turn")
    }

    @Test
    fun timeLeftReadsAtAGlance() {
        assertEquals("∞", timeLeft(null))
        assertEquals("12 min", timeLeft(12 * 60L + 30))
        assertEquals("5 h 12 min", timeLeft((5 * 60 + 12) * 60L))
        assertEquals("2 d 4 h", timeLeft(((2 * 24 + 4) * 60 + 30) * 60L))
    }

    @Test
    fun extendingTheMainLine() {
        val tree = GameTree(live = LiveGame("g", Color.WHITE))
        assertTrue(tree.extendMainLine(listOf("e2e4")))
        assertTrue(tree.current === tree.end)
        assertTrue(tree.extendMainLine(listOf("e2e4", "e7e5")))
        assertEquals(2, tree.end.ply)
        // A different move, an illegal one, or fewer moves: nothing changes.
        assertFalse(tree.extendMainLine(listOf("d2d4", "e7e5", "g1f3")))
        assertFalse(tree.extendMainLine(listOf("e2e4", "e7e5", "e1e8")))
        assertFalse(tree.extendMainLine(listOf("e2e4")))
        assertEquals(2, tree.end.ply)
    }
}
