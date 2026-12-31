package io.github.cigizeta.aio64.ui

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.START_FEN
import io.github.cigizeta.aio64.chess.Trees
import io.github.cigizeta.aio64.lichess.BOT_TITLE
import io.github.cigizeta.aio64.lichess.GameClocks
import io.github.cigizeta.aio64.lichess.GameFull
import io.github.cigizeta.aio64.lichess.GamePlayers
import io.github.cigizeta.aio64.lichess.GameState
import io.github.cigizeta.aio64.lichess.GameUpdate
import io.github.cigizeta.aio64.lichess.LiveSync
import io.github.cigizeta.aio64.lichess.OngoingGame
import io.github.cigizeta.aio64.lichess.Player
import io.github.cigizeta.aio64.lichess.TvGame
import io.github.cigizeta.aio64.lichess.WatchedState
import io.github.cigizeta.aio64.moveSound
import io.github.cigizeta.aio64.settings.Settings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What sounds: moves made while the board is looked at, and going to another
 * position, near or far. One sound for all. */
class MoveSoundTest {
    private var count = 0

    private fun state(tree: GameTree = GameTree()) = AnalysisState(Trees(tree)).also {
        it.soundOn = true
        it.playSound = { count++ }
    }

    private fun gameState(moves: List<String>) = GameState(
        moves = moves, whiteMillis = 1000, blackMillis = 1000, status = "started", winner = null,
        whiteOffersDraw = false, blackOffersDraw = false,
    )

    private fun play(state: AnalysisState, uci: String) =
        state.play(state.tree.current.position.legalMoves.first { it.uci == uci })

    /** How many sounds were heard since the last call. */
    private fun heard(): Int = count.also { count = 0 }

    @Test
    fun everyMoveSoundsOnce() {
        // 1. e4 f5 2. Qh5+ g6 3. Qxg6+ hxg6: checks and captures too.
        val state = state()
        for (uci in listOf("e2e4", "f7f5", "d1h5", "g7g6", "h5g6", "h7g6")) {
            play(state, uci)
            assertEquals(1, heard(), uci)
        }
    }

    @Test
    fun goingToAnotherPositionSoundsOnce() {
        val state = state(GameTree.fromUci(null, listOf("e2e4", "d7d5", "e4d5"))!!)
        state.last()
        heard()
        state.first()
        assertEquals(1, heard(), "a jump makes one sound")
        state.first()
        state.back()
        assertEquals(0, heard(), "already at the start")
        state.last()
        assertEquals(1, heard())
        state.back()
        assertEquals(1, heard())
        state.forward()
        assertEquals(1, heard())
        state.forward()
        state.last()
        assertEquals(0, heard(), "already at the last move")
        state.goTo(state.tree.root)
        assertEquals(1, heard(), "a tap on a move")
        state.goTo(state.tree.root)
        assertEquals(0, heard(), "already there")
        state.flip()
        assertEquals(0, heard())
        state.forward()
        assertEquals(1, heard())
    }

    @Test
    fun nothingWhenOffOrOutOfSight() {
        val state = state()
        state.appHidden(true)
        play(state, "e2e4")
        state.appHidden(false)
        state.soundOn = false
        play(state, "e7e5")
        assertEquals(0, heard())
    }

    @Test
    fun turnedOnItIsHeardOnceAndSaved() {
        val state = state()
        val saved = mutableListOf<Boolean>()
        state.onSound = { on -> saved += on }
        state.toggleSound()
        assertEquals(0, heard())
        state.toggleSound()
        assertEquals(1, heard())
        assertEquals(listOf(false, true), saved)
        assertFalse(Settings().sound, "off until turned on")
    }

    @Test
    fun anOngoingGameOpensInSilenceThenTheOpponentIsHeard() {
        val state = state()
        state.openLive(
            OngoingGame(
                gameId = "g1", myColor = Color.WHITE, opponent = Player("Bob", 1900), isMyTurn = true,
                secondsLeft = 1000, fen = START_FEN, lastMove = null, rated = true,
            ),
            me = "Me",
        )
        fun full(vararg moves: String) =
            state.applyLive("g1", GameUpdate.Full(GameFull("g1", Player("Me", 1), Player("Bob", 1), true, null, gameState(moves.toList()))))
        fun told(vararg moves: String) = state.applyLive("g1", GameUpdate.State(gameState(moves.toList())))

        full("e2e4", "e7e5")
        state.syncChanged("g1", LiveSync.Live)
        assertEquals(0, heard())

        play(state, "g1f3")
        assertEquals(1, heard())
        state.takeBack()
        assertEquals(1, heard(), "the piece goes back")
        state.takeBack()
        assertEquals(0, heard(), "nothing to take back")
        play(state, "g1f3")
        heard()
        state.confirmMove()
        assertEquals(0, heard(), "on its way")
        told("e2e4", "e7e5", "g1f3")
        assertEquals(1, heard(), "Lichess has it")
        state.sendDone(state.sendSerial)
        told("e2e4", "e7e5", "g1f3")
        assertEquals(0, heard(), "once only")

        told("e2e4", "e7e5", "g1f3", "b8c6")
        assertEquals(1, heard())
        told("e2e4", "e7e5", "g1f3", "b8c6")
        assertEquals(0, heard(), "no new move")

        // Moves made while the connection was down.
        full("e2e4", "e7e5", "g1f3", "b8c6", "f1b5", "a7a6")
        assertEquals(0, heard())
    }

    /** 1. e4 d5 on the board of an ongoing game, 2. exd5 sent. */
    private fun moveSent(): AnalysisState {
        val state = state()
        state.openLive(
            OngoingGame(
                gameId = "g1", myColor = Color.WHITE, opponent = Player("Bob", 1900), isMyTurn = true,
                secondsLeft = 1000, fen = START_FEN, lastMove = null, rated = true,
            ),
            me = "Me",
        )
        val moves = gameState(listOf("e2e4", "d7d5"))
        state.applyLive("g1", GameUpdate.Full(GameFull("g1", Player("Me", 1), Player("Bob", 1), true, null, moves)))
        state.syncChanged("g1", LiveSync.Live)
        play(state, "e4d5")
        assertEquals(1, heard())
        state.confirmMove()
        assertEquals(0, heard())
        return state
    }

    @Test
    fun aMoveTakenByLichessIsHeardOnce() {
        val state = moveSent()
        state.sendDone(state.sendSerial)
        assertEquals(1, heard())
        state.applyLive("g1", GameUpdate.State(gameState(listOf("e2e4", "d7d5", "e4d5"))))
        assertEquals(0, heard(), "once only")
    }

    @Test
    fun aMoveThatFailedIsHeardOnlyIfLichessHadIt() {
        val state = moveSent()
        state.sendTimedOut(state.sendSerial)
        assertEquals(0, heard())
        state.applyLive("g1", GameUpdate.State(gameState(listOf("e2e4", "d7d5", "e4d5"))))
        assertEquals(1, heard())

        val refused = moveSent()
        refused.sendRefused(refused.sendSerial, "no")
        refused.closeSending()
        assertEquals(0, heard())
    }

    @Test
    fun aGameOverWithoutTheMoveSentIsSilent() {
        val state = moveSent()
        state.applyLive("g1", GameUpdate.State(gameState(listOf("e2e4", "d7d5")).copy(status = "resign", winner = Color.WHITE)))
        assertEquals(0, heard())
    }

    @Test
    fun aMoveTakenAndAnsweredAtOnceMakesOneSound() {
        val state = moveSent()
        state.applyLive("g1", GameUpdate.State(gameState(listOf("e2e4", "d7d5", "e4d5", "d8d5"))))
        assertEquals(1, heard())
    }

    @Test
    fun aWatchedGameIsJoinedInSilenceThenHeard() {
        val state = state()
        val players = GamePlayers(Player("BotA", 2900, BOT_TITLE), Player("BotB", 2800, BOT_TITLE))
        fun told(vararg moves: String) = state.watchedArrived(
            WatchedState("g1", players, "Rated blitz game", moves.toList(), List(moves.size + 1) { GameClocks(180 - it, 180) }, null),
        )
        state.openWatched(TvGame("g1", "BotA", "3+2", null, players), listOf("bota"))
        told("e2e4")
        told("e2e4", "d7d5")
        state.watchedSettled()
        assertEquals(0, heard())

        told("e2e4", "d7d5", "e4d5")
        assertEquals(1, heard())
        state.watchedSettled()

        // Looking back: the board does not go along.
        state.back()
        heard()
        told("e2e4", "d7d5", "e4d5", "d8d5")
        assertEquals(0, heard())
        state.watchedSettled()
        state.last()
        heard()

        // The stream opened again tells the game from its start.
        told()
        told("e2e4")
        told("e2e4", "d7d5", "e4d5", "d8d5", "b1c3")
        assertEquals(0, heard())
    }

    @Test
    fun theSoundIsAudibleAndEndsInSilence() {
        assertTrue(moveSound.maxOf { it.toInt() } > 10_000)
        assertTrue(moveSound.takeLast(100).all { it.toInt() in -100..100 })
    }
}
