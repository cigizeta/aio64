package io.github.cigizeta.aio64.ui

import io.github.cigizeta.aio64.MoveSound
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
import io.github.cigizeta.aio64.settings.Settings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Which moves sound: those made while the board is looked at, and one step,
 * back or forward. */
class MoveSoundTest {
    private val heard = mutableListOf<MoveSound>()

    private fun state(tree: GameTree = GameTree()) = AnalysisState(Trees(tree)).also {
        it.soundOn = true
        it.playSound = { sound -> heard += sound }
    }

    private fun gameState(moves: List<String>) = GameState(
        moves = moves, whiteMillis = 1000, blackMillis = 1000, status = "started", winner = null,
        whiteOffersDraw = false, blackOffersDraw = false,
    )

    private fun play(state: AnalysisState, uci: String) =
        state.play(state.tree.current.position.legalMoves.first { it.uci == uci })

    /** What was heard since the last call. */
    private fun heard(): List<MoveSound> = heard.toList().also { heard.clear() }

    private val move = listOf(MoveSound.Move)
    private val capture = listOf(MoveSound.Capture)

    @Test
    fun aMoveAndACaptureSoundDifferent() {
        val state = state()
        play(state, "e2e4")
        assertEquals(move, heard())
        play(state, "d7d5")
        heard()
        play(state, "e4d5")
        assertEquals(capture, heard())
        play(state, "e7e5")
        heard()
        play(state, "d5e6")
        assertEquals(capture, heard(), "en passant")
    }

    @Test
    fun aCheckAddsItsOwn() {
        // 1. e4 f5 2. Qh5+ g6 3. Qxg6+ hxg6
        val state = state()
        for (uci in listOf("e2e4", "f7f5", "d1h5", "g7g6", "h5g6", "h7g6")) play(state, uci)
        assertEquals(
            listOf(MoveSound.Move, MoveSound.Move, MoveSound.Check, MoveSound.Move, MoveSound.CaptureCheck, MoveSound.Capture),
            heard(),
        )
        // Mate sounds as a check; castling and promotion as any move.
        assertEquals(MoveSound.Check, MoveSound.of("Qh4#"))
        assertEquals(MoveSound.CaptureCheck, MoveSound.of("Qxf7#"))
        assertEquals(MoveSound.Move, MoveSound.of("O-O"))
        assertEquals(MoveSound.Move, MoveSound.of("e8=Q"))
        assertEquals(MoveSound.CaptureCheck, MoveSound.of("exd8=Q+"))
    }

    @Test
    fun oneStepSoundsAndAJumpDoesNot() {
        val state = state(GameTree.fromUci(null, listOf("e2e4", "d7d5", "e4d5"))!!)
        state.last()
        state.first()
        state.back()
        assertEquals(emptyList(), heard(), "already at the start")
        state.last()
        assertEquals(emptyList(), heard())
        state.back()
        assertEquals(move, heard(), "a plain move, though a capture is undone")
        state.forward()
        assertEquals(capture, heard())
        state.forward()
        assertEquals(emptyList(), heard(), "already at the last move")
        state.goTo(state.tree.root)
        state.flip()
        assertEquals(emptyList(), heard())
        state.forward()
        assertEquals(move, heard())
    }

    @Test
    fun nothingWhenOffOrOutOfSight() {
        val state = state()
        state.appHidden(true)
        play(state, "e2e4")
        state.appHidden(false)
        state.soundOn = false
        play(state, "e7e5")
        assertEquals(emptyList(), heard())
    }

    @Test
    fun turnedOnItIsHeardOnceAndSaved() {
        val state = state()
        val saved = mutableListOf<Boolean>()
        state.onSound = { on -> saved += on }
        state.toggleSound()
        assertEquals(emptyList(), heard())
        state.toggleSound()
        assertEquals(move, heard())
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
        assertEquals(emptyList(), heard())

        play(state, "g1f3")
        assertEquals(move, heard())
        state.confirmMove()
        assertEquals(emptyList(), heard(), "on its way")
        told("e2e4", "e7e5", "g1f3")
        assertEquals(move, heard(), "Lichess has it")
        state.sendDone(state.sendSerial)
        told("e2e4", "e7e5", "g1f3")
        assertEquals(emptyList(), heard(), "once only")

        told("e2e4", "e7e5", "g1f3", "b8c6")
        assertEquals(move, heard())
        told("e2e4", "e7e5", "g1f3", "b8c6")
        assertEquals(emptyList(), heard(), "no new move")

        // Moves made while the connection was down.
        full("e2e4", "e7e5", "g1f3", "b8c6", "f1b5", "a7a6")
        assertEquals(emptyList(), heard())
    }

    /** 1. e4 d5 on the board of an ongoing game, 2. exd5 sent. */
    private fun captureSent(): AnalysisState {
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
        assertEquals(capture, heard())
        state.confirmMove()
        assertEquals(emptyList(), heard())
        return state
    }

    @Test
    fun aMoveTakenByLichessIsHeardOnceAsAPlainOne() {
        val state = captureSent()
        state.sendDone(state.sendSerial)
        assertEquals(move, heard(), "a plain move, though it captures")
        state.applyLive("g1", GameUpdate.State(gameState(listOf("e2e4", "d7d5", "e4d5"))))
        assertEquals(emptyList(), heard(), "once only")
    }

    @Test
    fun aMoveThatFailedIsHeardOnlyIfLichessHadIt() {
        val state = captureSent()
        state.sendTimedOut(state.sendSerial)
        assertEquals(emptyList(), heard())
        state.applyLive("g1", GameUpdate.State(gameState(listOf("e2e4", "d7d5", "e4d5"))))
        assertEquals(move, heard())

        val refused = captureSent()
        refused.sendRefused(refused.sendSerial, "no")
        refused.closeSending()
        assertEquals(emptyList(), heard())
    }

    @Test
    fun aGameOverWithoutTheMoveSentIsSilent() {
        val state = captureSent()
        state.applyLive("g1", GameUpdate.State(gameState(listOf("e2e4", "d7d5")).copy(status = "resign", winner = Color.WHITE)))
        assertEquals(emptyList(), heard())
    }

    @Test
    fun aMoveTakenAndAnsweredAtOnceMakesOneSound() {
        val state = captureSent()
        state.applyLive("g1", GameUpdate.State(gameState(listOf("e2e4", "d7d5", "e4d5", "d8d5"))))
        assertEquals(capture, heard(), "the opponent's")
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
        assertEquals(emptyList(), heard())

        told("e2e4", "d7d5", "e4d5")
        assertEquals(capture, heard())
        state.watchedSettled()

        // Looking back: the board does not go along.
        state.back()
        heard()
        told("e2e4", "d7d5", "e4d5", "d8d5")
        assertEquals(emptyList(), heard())
        state.watchedSettled()
        state.last()

        // The stream opened again tells the game from its start.
        told()
        told("e2e4")
        told("e2e4", "d7d5", "e4d5", "d8d5", "b1c3")
        assertEquals(emptyList(), heard())
    }

    @Test
    fun theSoundsAreAudibleAndEndInSilence() {
        for (sound in MoveSound.entries) {
            assertTrue(sound.samples.maxOf { it.toInt() } > 10_000, sound.name)
            assertTrue(sound.samples.takeLast(100).all { it.toInt() in -100..100 }, sound.name)
        }
    }
}
