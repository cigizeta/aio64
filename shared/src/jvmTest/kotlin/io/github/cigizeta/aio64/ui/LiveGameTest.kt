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
import io.github.cigizeta.aio64.lichess.LiveSync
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

    /** Game g1's stream opens: its full state with [moves], then Live. */
    private fun connect(state: AnalysisState, moves: List<String> = emptyList()) {
        state.applyLive("g1", GameUpdate.Full(GameFull("g1", Player("Me", 1), Player("Bob", 1), true, null, gameState(moves))))
        state.syncChanged("g1", LiveSync.Live)
    }

    @Test
    fun nothingThatCouldHelpInALiveGame() {
        val state = AnalysisState(Trees(GameTree()))
        state.openLive(ongoing(), me = "Me")
        assertTrue(state.isLive)
        assertEquals("vs Bob (1900)", state.trees.label(state.trees.currentIndex))

        // Engine lines known for the same position (from an analysis) stay hidden.
        state.onEngineLines(START_FEN, listOf(InfoLine(multipv = 1, depth = 30, cp = 20, mate = null, pv = listOf("e2e4"))))
        assertNull(state.resultFor(START_FEN))
        assertEquals("Not during a live game.", state.askRefusal())
        assertFalse(state.canPaste())
        assertEquals("Not during a live game.", state.paste(START_FEN))
        assertEquals(2, state.trees.list.size, "nothing was pasted")
        state.toggleEnginePause()
        assertFalse(state.enginePaused, "the depth square does nothing")

        // Back in the analysis tree (below the live game), everything works again.
        state.selectTree(1)
        assertFalse(state.isLive)
        assertTrue(state.askRefusal() != "Not during a live game.")
        assertTrue(state.canPaste())
    }

    @Test
    fun onlyMyMovesOnMyTurnAtTheEnd() {
        val state = AnalysisState(Trees(GameTree()))
        val sent = mutableListOf<String>()
        state.onLiveMove = { live, m -> sent += "${live.gameId} ${m.uci}" }
        state.openLive(ongoing(color = Color.WHITE), me = "Me")
        assertFalse(state.canMoveHere(), "not before the stream is live")
        connect(state)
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
    fun itIsYourTurnUntilLichessHasYourMove() {
        val state = AnalysisState(Trees(GameTree()))
        assertNull(state.liveTurn(), "no live game")
        state.openLive(ongoing(color = Color.WHITE), me = "Me")
        connect(state)
        assertEquals(Color.WHITE, state.liveTurn())
        state.play(move(state, "e2e4"))
        assertEquals(Color.WHITE, state.liveTurn(), "waiting for Send")
        state.confirmMove()
        assertEquals(Color.WHITE, state.liveTurn(), "on its way")
        state.sendDone(state.sendSerial)
        assertEquals(Color.BLACK, state.liveTurn())
    }

    @Test
    fun aMoveWaitingForConfirmationCanBeTakenBack() {
        val state = AnalysisState(Trees(GameTree()))
        val sent = mutableListOf<String>()
        state.onLiveMove = { _, m -> sent += m.uci }
        state.openLive(ongoing(), me = "Me")
        connect(state)

        state.play(move(state, "e2e4"))
        assertFalse(state.canMoveHere(), "one move at a time")
        state.cancelMove()
        assertNull(state.pendingMove)
        assertEquals(0, state.tree.end.ply)
        assertTrue(state.canMoveHere())

        // Another move instead; leaving the tree takes it back unsent.
        state.play(move(state, "d2d4"))
        state.selectTree(1)
        assertNull(state.pendingMove)
        assertEquals(0, state.trees.list[0].end.ply)
        assertTrue(sent.isEmpty())
    }

    @Test
    fun atMostOneLiveGameAndNotCounted() {
        val state = AnalysisState(Trees(GameTree()))
        state.openLive(ongoing("g1"), me = "Me")
        // The live game goes first, as in the menu.
        assertEquals(0, state.trees.currentIndex)
        state.selectTree(1)
        // Another game takes the live game's place, and becomes current.
        state.openLive(ongoing("g2").copy(opponent = Player("Carl", 1800)), me = "Me")
        assertEquals(2, state.trees.list.size)
        assertEquals(0, state.trees.currentIndex)
        assertEquals("g2", state.tree.live?.gameId)
        assertEquals(-1, state.trees.liveIndex("g1"))

        // A full set of analyses besides the live game: the limit ignores it.
        repeat(Trees.MAX - 1) { state.open(GameTree()) }
        assertEquals(Trees.MAX + 1, state.trees.list.size)
        assertEquals(Trees.MAX, state.trees.list.count { !it.isLive })
        state.open(GameTree())
        assertEquals(Trees.FULL_MESSAGE, state.notice)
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
        state.selectTree(1)
        state.openLive(ongoing(), me = "Me")
        assertEquals(2, state.trees.list.size)
        assertEquals(0, state.trees.currentIndex)
    }

    @Test
    fun theEndMakesItAnOrdinaryPlayedGame() {
        val state = AnalysisState(Trees(GameTree()))
        state.openLive(ongoing(), me = "Me")
        connect(state)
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
        assertTrue(state.askRefusal() != "Not during a live game.")
        assertTrue(state.canPaste())
    }

    @Test
    fun theGameOverDialogTurnsTheBoardToAnalysisAndBackGoesToFinished() {
        val state = AnalysisState(Trees(GameTree()))
        state.useOneBoard()
        state.keepEndedOnPlayingBoard = true
        state.openLive(ongoing(), me = "Me")
        connect(state)
        assertTrue(state.boardShown)
        assertNull(state.endedOnBoard())
        val record = GameRecord(
            site = Site.Lichess, siteId = "g1", white = "Me", black = "Bob", whiteRating = 1800, blackRating = 1900,
            result = "1-0", termination = "resignation", timeControl = "3d", rated = true,
            startedAt = 1_000, endedAt = 2_000, initialFen = null, moves = listOf("e2e4", "e7e5", "g1f3"),
        )
        state.liveEnded(record)
        // Still the playing board, ended, with its dialog.
        assertTrue(state.isLive)
        assertEquals(record, state.endedOnBoard())

        state.closeEnded()
        assertNull(state.endedOnBoard())
        assertFalse(state.isLive)
        assertTrue(state.tree.isPlayedGame)
        assertEquals(-1, state.trees.liveIndex("g1"), "the playing board is gone")
        assertEquals(3, state.tree.end.ply)
        assertTrue(state.boardShown)
        // Back: to Finished games, though the game came from Ongoing.
        assertTrue(state.portraitBack())
        assertTrue(state.finishedShown)
    }

    @Test
    fun anAbortedGameLeavesItsBoardAndTheAnalysisIsKept() {
        val state = AnalysisState(Trees(GameTree()))
        state.useOneBoard()
        state.keepEndedOnPlayingBoard = true
        val analysis = state.tree
        state.play(move(state, "d2d4"))
        state.openLive(ongoing(), me = "Me")
        connect(state, listOf("e2e4"))
        assertFalse(state.abortedOnBoard())
        state.closeAborted()
        assertTrue(state.isLive, "nothing to close")

        state.applyLive("g1", GameUpdate.State(gameState(listOf("e2e4")).copy(status = "aborted")))
        assertTrue(state.abortedOnBoard())
        assertNull(state.endedOnBoard())

        state.closeAborted()
        assertFalse(state.abortedOnBoard())
        assertEquals(-1, state.trees.liveIndex("g1"), "the playing board is gone")
        assertTrue(state.tree === analysis)
        assertEquals(1, state.tree.end.ply, "the analysis is as it was left")
        assertTrue(state.boardShown)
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
        state.syncChanged("g1", LiveSync.Live)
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
        connect(state)
        val e4 = move(state, "e2e4")
        state.play(e4)
        state.confirmMove()
        state.sendRefused(state.sendSerial, "not your turn")
        // The dialog says so; Close takes the move off the board.
        assertEquals("Lichess refused: not your turn", state.outgoing?.failure)
        assertEquals(1, state.tree.end.ply)
        state.closeSending()
        assertNull(state.outgoing)
        assertEquals(0, state.tree.end.ply)
        assertNull(state.notice)
        assertTrue(state.canMoveHere())
    }

    @Test
    fun aLiveGameIsOnlyPlayedNeverAnalysed() {
        val state = AnalysisState(Trees(GameTree()))
        state.openLive(ongoing(color = Color.BLACK), me = "Me")
        state.applyLive("g1", GameUpdate.Full(GameFull("g1", Player("Bob", 1), Player("Me", 1), true, null, gameState(emptyList()))))
        state.syncChanged("g1", LiveSync.Live)
        assertTrue(state.inPlayMode, "always: the board is blue")

        // White to move: no piece moves, not even to try a line.
        assertFalse(state.canMoveHere())
        state.press(12) // e2 (a1 = 0): a white pawn
        assertNull(state.selected)

        // The opponent plays e4: seen at once, and it is my turn.
        state.applyLive("g1", GameUpdate.State(gameState(listOf("e2e4"))))
        assertEquals(listOf("e2e4"), state.tree.root.children.map { it.move!!.uci })
        assertTrue(state.tree.current === state.tree.end)
        assertTrue(state.canMoveHere())
        // Stepping back allows no variation.
        state.back()
        assertFalse(state.canMoveHere())
    }

    @Test
    fun nothingIsSentUnlessLiveAndInStep() {
        val state = AnalysisState(Trees(GameTree()))
        val sent = mutableListOf<String>()
        state.onLiveMove = { _, m -> sent += m.uci }
        state.openLive(ongoing(), me = "Me")
        connect(state)
        assertEquals(LiveSync.Live, state.liveSync())

        // The connection drops with a move waiting: it stays, and Confirm
        // stays too (nothing shows the connection); pressed, it sends
        // nothing and the dialog says why. Close takes the move back.
        state.play(move(state, "e2e4"))
        state.syncChanged("g1", LiveSync.Disconnected)
        assertEquals("e4", state.pendingMove?.san)
        assertTrue(state.canPlay())
        assertFalse(state.connected())
        state.confirmMove()
        assertTrue(sent.isEmpty())
        assertEquals(AnalysisState.NO_CONNECTION, state.outgoing?.failure)
        state.closeSending()
        assertNull(state.pendingMove)
        assertEquals(0, state.tree.end.ply)

        // Offer draw without a connection: the same dialog, nothing sent.
        var offered = false
        state.onDraw = { _, _ -> offered = true }
        state.ask(AnalysisState.PlayAction.OFFER_DRAW)
        state.confirmAction()
        assertFalse(offered)
        assertEquals(AnalysisState.NO_CONNECTION, state.outgoing?.failure)
        state.closeSending()
        assertNull(state.outgoing)

        // The same, then back with the game unchanged: the move stays, and goes.
        state.notice = null
        connect(state)
        state.play(move(state, "e2e4"))
        state.syncChanged("g1", LiveSync.Disconnected)
        connect(state)
        assertEquals("e4", state.pendingMove?.san)
        assertNull(state.notice)
        state.confirmMove()
        assertEquals(listOf("e2e4"), sent)
        // Sent, not yet echoed by the stream: nothing more may go.
        assertFalse(state.canPlay())
        state.applyLive("g1", GameUpdate.State(gameState(listOf("e2e4"))))
        state.applyLive("g1", GameUpdate.State(gameState(listOf("e2e4", "e7e5"))))
        assertTrue(state.canPlay())
        assertTrue(state.canMoveHere())
    }

    @Test
    fun aGameChangedElsewhereTakesTheWaitingMoveBackAndSaysSo() {
        val state = AnalysisState(Trees(GameTree()))
        state.openLive(ongoing(), me = "Me")
        connect(state)
        state.play(move(state, "e2e4"))
        state.syncChanged("g1", LiveSync.Disconnected)
        // Meanwhile d4 was played from another device.
        connect(state, listOf("d2d4"))
        assertNull(state.pendingMove)
        assertEquals(listOf("d2d4"), state.tree.end.path().map { it.move!!.uci })
        assertEquals("Your move e4 was taken back: the game changed on Lichess.", state.notice)
    }

    @Test
    fun aMoveSentWithoutAConnectionIsTakenBackOnClose() {
        val state = AnalysisState(Trees(GameTree()))
        val sent = mutableListOf<String>()
        state.onLiveMove = { _, m -> sent += m.uci }
        state.openLive(ongoing(), me = "Me")
        connect(state)
        state.play(move(state, "e2e4"))
        state.confirmMove()
        assertEquals("Sending…", state.waiting()?.label)
        assertEquals("e4", state.sendingMove()?.san, "Take back and Send stay, off")
        assertNull(state.pendingMove)

        // No connection: the dialog says so; nothing more may go meanwhile.
        state.sendOffline(state.sendSerial)
        assertEquals("No connection to Lichess.", state.outgoing?.failure)
        assertNull(state.waiting())
        assertEquals("e4", state.sendingMove()?.san, "still there until Close")
        assertFalse(state.canPlay())
        state.closeSending()
        assertNull(state.sendingMove())
        assertNull(state.pendingMove)
        assertEquals(0, state.tree.end.ply)
        state.syncChanged("g1", LiveSync.Disconnected)

        // Back, unchanged: played and sent again, and this time it goes.
        connect(state)
        state.play(move(state, "e2e4"))
        state.confirmMove()
        assertEquals(listOf("e2e4", "e2e4"), sent)
        state.sendDone(state.sendSerial)
        assertNull(state.outgoing)
    }

    @Test
    fun aSendThatTimedOutButArrivedComesBackAsARealMove() {
        val state = AnalysisState(Trees(GameTree()))
        state.openLive(ongoing(), me = "Me")
        connect(state)
        state.play(move(state, "e2e4"))
        state.confirmMove()
        state.sendTimedOut(state.sendSerial)
        assertEquals("Lichess did not answer.", state.outgoing?.failure)
        // Lichess had it after all: the dialog goes, the move is real.
        state.applyLive("g1", GameUpdate.State(gameState(listOf("e2e4"))))
        assertNull(state.outgoing)
        assertNull(state.pendingMove)
        assertNull(state.notice, "nothing was taken back")
        assertEquals(listOf("e2e4"), state.tree.end.path().map { it.move!!.uci })
    }

    @Test
    fun aMoveArrivingAfterCloseIsPlayed() {
        val state = AnalysisState(Trees(GameTree()))
        state.openLive(ongoing(), me = "Me")
        connect(state)
        state.play(move(state, "e2e4"))
        state.confirmMove()
        state.sendTimedOut(state.sendSerial)
        state.closeSending()
        assertEquals(0, state.tree.end.ply)
        state.applyLive("g1", GameUpdate.State(gameState(listOf("e2e4"))))
        assertEquals(listOf("e2e4"), state.tree.end.path().map { it.move!!.uci })
        assertNull(state.notice)
    }

    @Test
    fun aLateReplyToATimedOutSendIsIgnored() {
        val state = AnalysisState(Trees(GameTree()))
        state.openLive(ongoing(), me = "Me")
        connect(state)
        state.play(move(state, "e2e4"))
        state.confirmMove()
        val first = state.sendSerial
        state.sendTimedOut(first)
        state.closeSending()

        state.play(move(state, "e2e4"))
        state.confirmMove()
        val second = state.sendSerial
        state.sendDone(first)
        assertEquals(second, state.outgoing?.serial, "the old reply ends nothing")
        state.sendOffline(first)
        assertNull(state.outgoing?.failure)
        state.sendDone(second)
        assertNull(state.outgoing)
    }

    @Test
    fun drawOffersAndResigningGoTheWayOfAMove() {
        val state = AnalysisState(Trees(GameTree()))
        val calls = mutableListOf<String>()
        state.onDraw = { id, accept -> calls += "draw $id $accept" }
        state.onResign = { id -> calls += "resign $id" }
        state.openLive(ongoing(), me = "Me")
        connect(state)

        // Offer draw waits for Confirm; nothing moves on the board meanwhile.
        state.ask(AnalysisState.PlayAction.OFFER_DRAW)
        assertFalse(state.canMoveHere())
        state.cancelAction()
        assertTrue(calls.isEmpty())
        state.ask(AnalysisState.PlayAction.OFFER_DRAW)
        state.confirmAction()
        assertEquals(listOf("draw g1 true"), calls)
        assertEquals(AnalysisState.PlayAction.OFFER_DRAW, state.outgoing?.action)
        assertEquals("Offering a draw…", state.outgoing?.label)
        assertFalse(state.canPlay(), "one action at a time")

        // No connection: the dialog says so; the offer is not asked again.
        state.sendOffline(state.sendSerial)
        assertEquals("No connection to Lichess.", state.outgoing?.failure)
        assertNull(state.asking)
        assertNull(state.notice)

        // Back: Lichess shows the offer (the send had reached it): the
        // dialog goes, silently.
        state.syncChanged("g1", LiveSync.Disconnected)
        state.applyLive("g1", GameUpdate.Full(GameFull("g1", Player("Me", 1), Player("Bob", 1), true, null, gameState(emptyList(), wdraw = true))))
        state.syncChanged("g1", LiveSync.Live)
        assertNull(state.outgoing)
        assertNull(state.asking)
        assertNull(state.notice)
        assertTrue(state.iOfferDraw())

        // Resign waiting, and the game changes elsewhere: taken back, said so.
        state.ask(AnalysisState.PlayAction.RESIGN)
        state.applyLive("g1", GameUpdate.State(gameState(listOf("e2e4"))))
        assertNull(state.asking)
        assertEquals("Your resignation was taken back: the game changed on Lichess.", state.notice)
    }

    @Test
    fun acceptAndDeclineNeedNoConfirm() {
        val state = AnalysisState(Trees(GameTree()))
        val calls = mutableListOf<String>()
        state.onDraw = { id, accept -> calls += "draw $id $accept" }
        state.openLive(ongoing(), me = "Me")
        state.applyLive("g1", GameUpdate.Full(GameFull("g1", Player("Me", 1), Player("Bob", 1), true, null, gameState(emptyList(), bdraw = true))))
        state.syncChanged("g1", LiveSync.Live)
        state.answerDraw(false)
        assertEquals(listOf("draw g1 false"), calls)
        assertEquals("Declining the draw…", state.outgoing?.label)
        // Offline: said in the dialog; after Close nothing waits, and
        // Decline is pressed again.
        state.sendOffline(state.sendSerial)
        state.closeSending()
        assertNull(state.asking)
        assertNull(state.outgoing)
        assertNull(state.notice)
        assertTrue(state.canPlay())
    }

    @Test
    fun timeLeftReadsAtAGlance() {
        assertEquals("∞", timeLeft(null))
        val minute = 60L
        val hour = 60 * minute
        val day = 24 * hour
        // Days and hours from a day, rounded down.
        assertEquals("2 days 4 hours", timeLeft(2 * day + 4 * hour + 59 * minute))
        assertEquals("2 days 23 hours", timeLeft(2 * day + 23 * hour + 40 * minute))
        assertEquals("3 days", timeLeft(3 * day + 59 * minute))
        assertEquals("1 day 1 hour", timeLeft(day + hour + 59 * minute))
        assertEquals("1 day", timeLeft(day))
        // Hours from 2 hours, rounded down.
        assertEquals("23 hours", timeLeft(day - 1))
        assertEquals("2 hours", timeLeft(2 * hour))
        // Minutes below 2 hours, rounded down; never "1 hour".
        assertEquals("119 minutes", timeLeft(2 * hour - 1))
        assertEquals("2 minutes", timeLeft(2 * minute))
        // Never seconds.
        assertEquals("1 minute", timeLeft(2 * minute - 1))
        assertEquals("1 minute", timeLeft(minute))
        assertEquals("less than a minute", timeLeft(minute - 1))
        assertEquals("less than a minute", timeLeft(1))
        // At zero: time is up, never "0 minutes".
        assertEquals("time is up", timeLeft(0))
        assertEquals("time is up", timeLeft(-3))
        // In a sentence: "left" added, except when time is up.
        assertEquals("2 hours left", leftText(2 * hour))
        assertEquals("less than a minute left", leftText(1))
        assertEquals("time is up", leftText(0))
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
