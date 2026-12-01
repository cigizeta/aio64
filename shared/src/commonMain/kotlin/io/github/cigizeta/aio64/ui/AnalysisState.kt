package io.github.cigizeta.aio64.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import io.github.cigizeta.aio64.explain.Explain
import io.github.cigizeta.aio64.games.GameRecord
import io.github.cigizeta.aio64.games.GamesService
import io.github.cigizeta.aio64.book.BookService
import io.github.cigizeta.aio64.book.NoBook
import io.github.cigizeta.aio64.games.OpeningBook
import io.github.cigizeta.aio64.games.key
import io.github.cigizeta.aio64.games.title
import io.github.cigizeta.aio64.games.isoDate
import io.github.cigizeta.aio64.games.speedOf
import io.github.cigizeta.aio64.settings.Site
import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.GameRef
import io.github.cigizeta.aio64.chess.LiveGame
import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.chess.START_FEN
import io.github.cigizeta.aio64.lichess.Correspondence
import io.github.cigizeta.aio64.lichess.GameRequest
import io.github.cigizeta.aio64.lichess.GameState
import io.github.cigizeta.aio64.lichess.GameUpdate
import io.github.cigizeta.aio64.lichess.OngoingGame
import io.github.cigizeta.aio64.lichess.LiveSync
import io.github.cigizeta.aio64.explain.ExplainException
import io.github.cigizeta.aio64.explain.Explainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import io.github.cigizeta.aio64.engine.Analyzer
import io.github.cigizeta.aio64.engine.EngineResult
import io.github.cigizeta.aio64.engine.InfoLine
import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.Move
import io.github.cigizeta.aio64.chess.Node
import io.github.cigizeta.aio64.chess.Trees
import io.github.cigizeta.aio64.chess.Paste

/**
 * The analysis screen's state. The trees are plain mutable objects; every
 * change goes through here and bumps [revision], which composables read so
 * that they redraw.
 */
class AnalysisState(val trees: Trees = Trees()) {
    var revision by mutableIntStateOf(0)
        private set

    /** The square whose piece is picked up, or null. */
    var selected by mutableStateOf<Int?>(null)
        private set

    /** Promotion moves waiting for a piece choice, or empty. */
    var promotionChoices by mutableStateOf<List<Move>>(emptyList())
        private set

    /** A message to show once (e.g. the tree cap), or null. */
    var notice by mutableStateOf<String?>(null)

    val tree: GameTree get() = trees.current

    /**
     * True while the board shows a Lichess correspondence game still being
     * played. Then nothing that could help is allowed: no engine, no
     * Explain, no Explorer, no copy or paste, no moves but your own on your
     * turn at the game's last position. Every such feature checks this.
     */
    val isLive: Boolean get() {
        revision
        return tree.isLive
    }

    /** True while the Settings dialog is open. */
    var settingsOpen by mutableStateOf(false)

    /** The local game databases; set by the app at startup. */
    var games: GamesService? = null

    /** Lichess correspondence play (the Ongoing tab); set by the app. */
    var correspondence: Correspondence? = null

    /** The Lichess token's account, or null without a token; set by the app. */
    var lichessOwner: () -> String? = { null }

    /** The seek and challenge dialog's last choices, for its next opening. */
    var lastRequest: GameRequest = GameRequest(days = 3, rated = true, color = "random")

    /** The engine book (the Explorer's Book source); set by the app at
     * startup, [NoBook] when this build has none. */
    var book: BookService = NoBook

    /** Opening names by position; set by the app at startup. */
    var openings: OpeningBook? = null

    /** The opening of the board's position: its own name, or else the
     * nearest named position before it in the tree. */
    fun openingName(): Pair<String, String>? {
        val book = openings ?: return null
        var node: Node? = tree.current
        while (node != null) {
            book.name(node.position.zobrist)?.let { return it }
            node = node.parent
        }
        return null
    }

    /** Bumped when accounts or their games change (after a sync, or in
     * Settings), so views that list them reload. */
    var gamesRevision by mutableIntStateOf(0)

    fun gamesChanged() { gamesRevision++ }

    // --- Engine ---

    private var engine: Analyzer? = null

    /** Why there are no engine lines (starting, or it failed), or null. */
    var engineStatus by mutableStateOf<String?>(STARTING_ENGINE)
        private set

    /** How many lines the engine panel shows (the engine's MultiPV). */
    var engineLines by mutableStateOf(3)

    /** The deepest result seen per FEN; written from the engine's thread. */
    private val results = mutableStateMapOf<String, EngineResult>()

    /** The engine's lines for [fen]; none in a live game, even ones known
     * from an analysis of the same position. */
    fun resultFor(fen: String): EngineResult? = if (isLive) null else results[fen]

    /** Replaces the engine (closing the old one); null removes it, with
     * [status] saying why. Known results are dropped: they were computed
     * with the old options (e.g. fewer lines). */
    fun attachEngine(newEngine: Analyzer?, status: String? = null) {
        engine?.close()
        engine = newEngine
        results.clear()
        engineStatus = if (newEngine == null) status ?: NO_ENGINE else null
        analyzeCurrent()
    }

    /** Shown while the engine restarts with new options. */
    fun engineRestarting() {
        engine?.close()
        engine = null
        results.clear()
        engineStatus = STARTING_ENGINE
    }

    fun closeEngine() {
        engine?.close()
        engine = null
    }

    /** The engine's callback: keeps the deeper of the known and new result. */
    fun onEngineLines(fen: String, lines: List<InfoLine>) {
        val depth = lines.firstOrNull { it.multipv == 1 }?.depth ?: return
        val known = results[fen]
        if (known == null || depth >= known.depth) results[fen] = EngineResult(depth, lines)
    }

    // --- Explain ---

    /** The configured endpoint, or null when Settings has none. */
    var explainer: Explainer? = null

    /** The answers asked so far, one per move of a tree (by node identity,
     * not by position), in memory only. Closing a tree drops its answers. */
    private val answers = mutableStateMapOf<Node, ExplainAnswer>()

    /** The answer for the board's move, or null if it was never asked. */
    fun answerHere(): ExplainAnswer? {
        revision
        return answers[tree.current]
    }

    /** The one request running (waiting for depth, or streaming), or null:
     * only one at a time, so a local model or a ChatGPT plan is never
     * loaded with parallel requests. */
    var running by mutableStateOf<ExplainAnswer?>(null)
        private set

    /** True when the board shows the move whose request is running. */
    fun runningHere(): Boolean {
        revision
        val r = running ?: return false
        return answers[tree.current] === r
    }

    /** Whether the board's move may be asked (again): never while a request
     * runs; always without a complete answer (none, stopped, failed);
     * with one, only once the engine is deeper than when it was asked. */
    fun canExplainHere(): Boolean {
        if (isLive || running != null) return false
        val answer = answerHere() ?: return true
        if (!answer.complete) return true
        val asked = answer.depth ?: return false
        val now = results[tree.current.position.fen]?.depth ?: return false
        return now > asked
    }

    private var explainJob: Job? = null

    /**
     * Explains the board's move: waits until the engine reaches
     * [Explain.MIN_DEPTH] there (or uses a deeper known result), then streams
     * the answer into that move's [ExplainAnswer], wherever the board goes
     * meanwhile. Moving away before that depth drops the request: the engine
     * stops analysing a position the board has left.
     */
    fun explain(scope: CoroutineScope) {
        if (!canExplainHere()) return
        val node = tree.current
        val position = node.position
        val fen = position.fen
        val gameOver = position.legalMoves.isEmpty()
        val label = trees.label(trees.currentIndex)
        // The title is the message's first line, which needs no engine result.
        val title = Explain.message(label, node, "", null).lineSequence().first()
            .removePrefix("Explain this position (").removeSuffix(").")
        val answer = ExplainAnswer(title)
        answers[node] = answer
        val ex = explainer ?: run {
            answer.status = "No AI endpoint: set it in Settings (⚙)."
            return
        }
        if (!gameOver && engine == null) {
            answer.status = engineStatus ?: NO_ENGINE
            return
        }
        // Paused, the depth Explain waits for would never come (unless known).
        val known = results[fen]?.takeIf { it.depth >= Explain.MIN_DEPTH }
        if (!gameOver && enginePaused && known == null) {
            answer.status = "The engine is paused: resume it (the depth square) to explain."
            return
        }

        running = answer
        explainJob = scope.launch {
            try {
                var result: EngineResult? = null
                if (!gameOver) {
                    answer.status = "Waiting for depth ${Explain.MIN_DEPTH}..."
                    val (reached, _) = snapshotFlow {
                        revision
                        results[fen]?.takeIf { it.depth >= Explain.MIN_DEPTH } to (tree.current !== node)
                    }.first { (reached, moved) -> reached != null || moved }
                    if (reached == null) {
                        answer.status = "Not sent: the board moved before depth ${Explain.MIN_DEPTH}."
                        return@launch
                    }
                    result = reached
                }
                answer.depth = result?.depth
                val message = Explain.message(label, node, engine?.name ?: "Engine", result)
                answer.status = "Asking ${ex.model}..."
                var raw = ""
                var reasoning = ""
                var thinkingStart: TimeMark? = null
                fun thinking() {
                    if (thinkingStart == null) thinkingStart = TimeSource.Monotonic.markNow()
                }
                fun answering() {
                    val start = thinkingStart
                    if (start != null && answer.thinkingSeconds == null) {
                        answer.thinkingSeconds = start.elapsedNow().inWholeSeconds.toInt().coerceAtLeast(1)
                    }
                }
                val finish = ex.stream(
                    Explain.SYSTEM_PROMPT,
                    message,
                    onReasoning = { delta ->
                        thinking()
                        reasoning += delta
                        answer.thinking = reasoning
                        answer.status = null
                    },
                    onDelta = { delta ->
                        raw += delta
                        // Some models think inline, in a leading <think> block.
                        val (inline, text) = Explain.splitThink(raw)
                        if (inline.isNotEmpty()) {
                            thinking()
                            answer.thinking = inline
                        }
                        answer.text = text
                        if (text.isNotEmpty()) answering()
                        if (inline.isNotEmpty() || text.isNotEmpty()) answer.status = null
                    },
                )
                answer.status = when {
                    finish == "length" -> "Truncated: the model reached its length limit."
                    answer.text.isBlank() -> "The model returned no text."
                    else -> null
                }
                answer.complete = answer.status == null
            } catch (e: ExplainException) {
                answer.status = e.message
            } catch (e: CancellationException) {
                answer.status = "Stopped."
                throw e
            } finally {
                running = null
            }
        }
    }

    /** Stops the one running request, whatever move the board shows. */
    fun stopExplain() {
        explainJob?.cancel()
    }

    /** Drops the answers of [closed]'s moves. */
    private fun dropAnswers(closed: GameTree) {
        answers.keys.filter { rootOf(it) === closed.root }.forEach { answers.remove(it) }
    }

    /** The engine is paused by the user (the depth square): it searches
     * nothing until resumed. Not kept across restarts. Known results stay. */
    var enginePaused by mutableStateOf(false)
        private set

    fun toggleEnginePause() {
        if (tree.isLive) return
        enginePaused = !enginePaused
        analyzeCurrent()
    }

    private fun analyzeCurrent() {
        val engine = engine ?: return
        val position = tree.current.position
        if (tree.isLive || enginePaused || position.legalMoves.isEmpty()) engine.stop() else engine.analyze(position.fen)
    }

    /** Whether the board's move may be deleted: not the start, and in a
     * played game not one of the game's own moves (its main line is always
     * the moves played); variations always. */
    fun canDeleteHere(): Boolean {
        revision
        val node = tree.current
        val live = tree.live
        // A live game: only tries, in analysis mode; never a real move.
        if (live != null) return analysing[live.gameId] == true && !isReal(node, live.gameId)
        return node.parent != null && !(tree.isPlayedGame && node.isMainLine)
    }

    /** Whether a piece may be moved on the board. Always in an analysis; in
     * a live game only your own pieces, on your turn, at the game's last
     * position (no variations: trying lines on the board is analysis). */
    fun canMoveHere(): Boolean {
        revision
        val live = tree.live ?: return true
        // Analysis mode: any piece, anywhere; the moves are tries, never sent.
        if (analysing[live.gameId] == true) return tree.current.position.legalMoves.isNotEmpty()
        if (pendingMove != null || asking != null || !canPlay()) return false
        val position = tree.current.position
        return tree.current === tree.end && position.sideToMove == live.myColor && position.legalMoves.isNotEmpty()
    }

    /** Each live game's connection to Lichess, by game ID; set by the app
     * from the game stream. A game never watched is [LiveSync.Connecting]. */
    private val syncs = mutableStateMapOf<String, LiveSync>()

    /** The board's live game's connection, or null when not live. */
    fun liveSync(): LiveSync? {
        revision
        val live = tree.live ?: return null
        return syncs[live.gameId] ?: LiveSync.Connecting
    }

    /** Game [gameId]'s connection changed. A move waiting for confirmation
     * stays on the board (Confirm waits for [LiveSync.Live]); taking it
     * back on a mere drop would confuse. Only a game that changed on
     * Lichess meanwhile takes it back (see [applyLive]). */
    fun syncChanged(gameId: String, sync: LiveSync) {
        syncs[gameId] = sync
        changed()
    }

    /**
     * Whether the board's live game may be played now (a move, Confirm,
     * draws, Resign): its stream is [LiveSync.Live] (heard from lately) and
     * the board holds exactly the stream's latest moves. Lichess's move
     * names no ply, so this is what guarantees that a move is played from
     * the position the user sees, or refused. Not while the game is over.
     */
    fun canPlay(): Boolean {
        revision
        val live = tree.live ?: return false
        if (syncs[live.gameId] != LiveSync.Live) return false
        val state = liveStates[live.gameId] ?: return false
        if (state.isOver) return false
        // A confirmed move not yet echoed by the stream: real ply ahead of
        // it; nothing more may be sent until it is.
        // One action at a time: nothing while another is on its way.
        if (sendingAction != null) return false
        return realPly[live.gameId] == state.moves.size && arrived[live.gameId] == null
    }

    /** Sends a move made in a live game to Lichess; set by the app. */
    var onLiveMove: ((LiveGame, Move) -> Unit)? = null

    /** Resigns a live game (by Lichess ID); set by the app. */
    var onResign: ((String) -> Unit)? = null

    /** Offers or accepts a draw (true), or declines one (false); set by the app. */
    var onDraw: ((String, Boolean) -> Unit)? = null

    // --- Draws and resigning: the same path as a move ---

    /** A play action other than a move. */
    enum class PlayAction(val asking: String, val sending: String, val takenBack: String) {
        OFFER_DRAW("Offer a draw?", "Offering a draw…", "Your draw offer was taken back"),
        RESIGN("Resign?", "Resigning…", "Your resignation was taken back"),
        ACCEPT_DRAW("", "Accepting the draw…", "Your acceptance was taken back"),
        DECLINE_DRAW("", "Declining the draw…", "Your decline was taken back"),
    }

    /** An action in game [gameId]. */
    data class GameAction(val gameId: String, val action: PlayAction)

    /** Offer draw or Resign, waiting for Confirm (as a move does); Accept and
     * Decline need none. Null when none waits. */
    var asking by mutableStateOf<GameAction?>(null)
        private set

    /** The action on its way to Lichess; null when none is. */
    var sendingAction by mutableStateOf<GameAction?>(null)
        private set

    /** Offer draw or Resign pressed: waits for Confirm. */
    fun ask(action: PlayAction) {
        val live = tree.live ?: return
        if (!canPlay() || pendingMove != null) return
        asking = GameAction(live.gameId, action)
        changed()
    }

    fun cancelAction() {
        asking = null
        changed()
    }

    /** Sends the action waiting for Confirm. */
    fun confirmAction() {
        val a = asking ?: return
        asking = null
        if (!canPlay() || tree.live?.gameId != a.gameId) {
            notice = "Not sent: the game is not in step with Lichess. Try again."
            return changed()
        }
        send(a)
    }

    /** Accept or Decline the opponent's draw offer: sent at once. */
    fun answerDraw(accept: Boolean) {
        val live = tree.live ?: return
        if (!canPlay() || !opponentOffersDraw()) return
        send(GameAction(live.gameId, if (accept) PlayAction.ACCEPT_DRAW else PlayAction.DECLINE_DRAW))
    }

    private fun send(a: GameAction) {
        sendingAction = a
        when (a.action) {
            PlayAction.RESIGN -> onResign?.invoke(a.gameId)
            PlayAction.OFFER_DRAW, PlayAction.ACCEPT_DRAW -> onDraw?.invoke(a.gameId, true)
            PlayAction.DECLINE_DRAW -> onDraw?.invoke(a.gameId, false)
        }
        changed()
    }

    /** Lichess took the action sent in game [gameId]. */
    fun actionSent(gameId: String) {
        if (sendingAction?.gameId == gameId) sendingAction = null
        changed()
    }

    /** The action sent in game [gameId] got no answer (no connection): an
     * offer or a resignation waits for Confirm again; Accept and Decline
     * are simply pressed again. No message: the connection line says it. */
    fun actionNotSent(gameId: String) {
        val a = sendingAction?.takeIf { it.gameId == gameId } ?: return
        sendingAction = null
        if (a.action == PlayAction.OFFER_DRAW || a.action == PlayAction.RESIGN) {
            if (tree.live?.gameId == gameId) asking = a
        }
        changed()
    }

    /** Lichess refused the action sent in game [gameId]. */
    fun actionRefused(gameId: String, message: String) {
        if (sendingAction?.gameId == gameId) sendingAction = null
        notice = "Not done: $message"
        changed()
    }

    /** Game [gameId]'s new [state] against the action waiting for Confirm:
     * already done (a send that timed out reached Lichess), nothing to say;
     * the game changed otherwise (a move, the end), taken back, said so. */
    private fun checkAsking(gameId: String, state: GameState) {
        val a = asking?.takeIf { it.gameId == gameId } ?: return
        val live = trees.list.getOrNull(trees.liveIndex(gameId))?.live ?: return
        val done = when (a.action) {
            PlayAction.OFFER_DRAW -> if (live.myColor == Color.WHITE) state.whiteOffersDraw else state.blackOffersDraw
            PlayAction.RESIGN -> state.isOver && state.status == "resign" && state.winner != live.myColor
            else -> false
        }
        val changed = state.isOver || state.moves.size != (realPly[gameId] ?: state.moves.size)
        if (done) {
            asking = null
        } else if (changed) {
            asking = null
            notice = "${a.action.takenBack}: the game changed on Lichess."
        }
    }

    /** Whether the opponent in the board's live game offers a draw. */
    fun opponentOffersDraw(): Boolean {
        val live = tree.live ?: return false
        val s = liveState() ?: return false
        return if (live.myColor == Color.WHITE) s.blackOffersDraw else s.whiteOffersDraw
    }

    /** Whether you offer a draw in the board's live game. */
    fun iOfferDraw(): Boolean {
        val live = tree.live ?: return false
        val s = liveState() ?: return false
        return if (live.myColor == Color.WHITE) s.whiteOffersDraw else s.blackOffersDraw
    }

    /**
     * A move made on the board in a live game, shown there but not sent:
     * every move in a live game must be confirmed (the developer's rule).
     * Null when none waits.
     */
    var pendingMove by mutableStateOf<Node?>(null)
        private set

    // --- A live game's two modes ---

    /** Live games (by Lichess ID) in analysis mode; the others are in play
     * mode. In memory only: a live game always opens in play mode. */
    private val analysing = mutableStateMapOf<String, Boolean>()

    /** How many moves of each live game's main line are real (played on
     * Lichess); anything after them, or beside them, is a try. */
    private val realPly = mutableMapOf<String, Int>()

    /**
     * True when the board's live game is in analysis mode: pieces move
     * freely, to think, and nothing is ever sent. Play mode and analysis
     * mode never mix (the developer's rule). Either way, nothing that could
     * help is allowed: no engine, Explain, Explorer, copy or paste.
     */
    val inAnalysisMode: Boolean get() {
        revision
        val live = tree.live ?: return false
        return analysing[live.gameId] == true
    }

    /** True in a live game's play mode: the only place where moves are real
     * (the board is blue there). */
    val inPlayMode: Boolean get() = isLive && !inAnalysisMode

    /** Switches the board's live game between play mode and analysis mode.
     * Back in play mode, every try is removed and the board goes to the
     * game's latest position. */
    fun toggleLiveMode() {
        val live = tree.live ?: return
        cancelMove()
        asking = null
        if (analysing[live.gameId] == true) {
            analysing.remove(live.gameId)
            clearTries(tree, live.gameId)
            // Moves that arrived meanwhile are seen now.
            arrived.remove(live.gameId)?.let { (start, moves) ->
                applyMoves(trees.currentIndex, live.gameId, start, moves)
            }
            tree.last()
        } else {
            analysing[live.gameId] = true
        }
        changed()
    }

    /** Removes every try from a live tree: only its real moves stay. */
    private fun clearTries(tree: GameTree, gameId: String) {
        val real = realPly[gameId] ?: tree.end.ply
        var node = tree.root
        while (true) {
            val next = if (node.ply < real) node.children.firstOrNull() else null
            node.children.filter { it !== next }.forEach { tree.delete(it) }
            node = next ?: break
        }
    }

    /** How many of live [tree]'s main-line moves are real, for saving it;
     * null when not known (all of them, then) or not live. */
    fun realMoves(tree: GameTree): Int? = tree.live?.let { realPly[it.gameId] }

    /** True when [node] is one of its live game's real moves (or the start). */
    private fun isReal(node: Node, gameId: String): Boolean =
        node.isMainLine && node.ply <= (realPly[gameId] ?: Int.MAX_VALUE)

    /** The latest state of each live game from its stream (clocks, draw
     * offers, status), by Lichess game ID. */
    private val liveStates = mutableStateMapOf<String, GameState>()

    /** The board's live game's latest state, or null (not live, or not
     * heard from yet). */
    fun liveState(): GameState? {
        revision
        return tree.live?.let { liveStates[it.gameId] }
    }

    /**
     * An update from game [gameId]'s stream. Its moves are the truth: the
     * live tree is brought up to them, or rebuilt from the game's start
     * when it cannot be (opened from a listed position, or out of step).
     */
    fun applyLive(gameId: String, update: GameUpdate) {
        val index = trees.liveIndex(gameId)
        if (index < 0) return
        val tree = trees.list[index]
        val (initialFen, state) = when (update) {
            is GameUpdate.Full -> update.game.initialFen to update.game.state
            is GameUpdate.State -> null to update.state
        }
        liveStates[gameId] = state
        if (update is GameUpdate.Full) {
            // Names and ratings as Lichess has them now.
            val g = update.game
            tree.headers = tree.headers + buildMap {
                put("White", g.white.name)
                put("Black", g.black.name)
                g.white.rating?.let { put("WhiteElo", it.toString()) }
                g.black.rating?.let { put("BlackElo", it.toString()) }
            }
        }
        // A move waiting for confirmation is not part of the game: taken
        // back before the game's moves are applied.
        // Nothing else can change the game on your turn, so this means it
        // changed elsewhere (a move from another device, the game ended):
        // said so, since the move goes without the user doing anything.
        val pending = pendingMove
        if (pending != null && this.tree === tree && (state.moves.size >= tree.end.ply || state.isOver)) {
            cancelMove()
            // Unless Lichess has this very move: a send that timed out had
            // reached it after all. It comes back as a real move; no message.
            val played = state.moves.getOrNull(pending.ply - 1) == pending.move?.uci
            if (!played) notice = "Your move ${pending.san} was taken back: the game changed on Lichess."
        }
        if (sending?.let { it.ply <= state.moves.size } == true) sending = null
        checkAsking(gameId, state)
        val start = if (update is GameUpdate.Full) Position.fromFen(initialFen ?: START_FEN)?.fen else tree.root.position.fen
        if (analysing[gameId] == true) {
            // In-game analysis: an arriving move never disturbs the board or
            // the tries; it is kept, and seen back in play mode.
            arrived[gameId] = start to state.moves
            changed()
            return
        }
        applyMoves(index, gameId, start, state.moves)
        changed()
    }

    /** Game moves that arrived during in-game analysis, waiting for play
     * mode: the game's start (FEN) and its moves. */
    private val arrived = mutableMapOf<String, Pair<String?, List<String>>>()

    /** Brings live tree [index] up to the game's [moves] from [start]:
     * extended, or rebuilt from the start when it cannot be. Tries go. */
    private fun applyMoves(index: Int, gameId: String, start: String?, moves: List<String>) {
        val tree = trees.list[index]
        // No new move (a draw offer, a reconnection): nothing to change.
        val sameGame = start == tree.root.position.fen && realPly[gameId] == moves.size
        if (!sameGame) {
            clearTries(tree, gameId)
            if (start != tree.root.position.fen || !tree.extendMainLine(moves)) {
                val rebuilt = GameTree.fromUci(start, moves, tree.headers, tree.ref, tree.live) ?: return
                rebuilt.flipped = tree.flipped
                rebuilt.last()
                trees.replace(index, rebuilt)
            }
        }
        realPly[gameId] = moves.size
    }

    /** The confirmed move on its way to Lichess, shown as "Sending e4…";
     * null when none is. */
    var sending by mutableStateOf<Node?>(null)
        private set

    /** Lichess took the move sent in game [gameId]. */
    fun moveSent(gameId: String) {
        // One move in flight at most (nothing is sent until the last is echoed).
        sending = null
        changed()
    }

    /**
     * The move sent in game [gameId] got no answer (no connection): it goes
     * back to waiting for confirmation, to be confirmed again once
     * connected. No message: the connection line says what is true now.
     */
    fun moveNotSent(gameId: String) {
        val node = sending ?: return
        val index = trees.liveIndex(gameId)
        sending = null
        if (index < 0 || node.parent?.children?.contains(node) != true) return changed()
        // Still the board's last move, beyond what the stream has.
        val streamed = liveStates[gameId]?.moves?.size ?: 0
        if (node.ply > streamed) {
            realPly[gameId] = node.ply - 1
            if (trees.list[index] === tree) {
                pendingMove = node
                tree.goTo(node)
            } else {
                trees.list[index].delete(node)
            }
        }
        changed()
    }

    /** Lichess refused [move] in game [gameId]: it leaves the board, and
     * [message] says why. */
    fun moveRefused(gameId: String, move: Move, message: String) {
        sending = null
        val index = trees.liveIndex(gameId)
        if (index >= 0) {
            val tree = trees.list[index]
            val real = realPly[gameId]
            val end = tree.root.mainContinuation().getOrNull(real ?: tree.end.ply)
            if (end != null && end.move == move) {
                tree.delete(end)
                realPly[gameId] = end.ply - 1
            }
        }
        notice = "Move not sent: $message"
        changed()
    }

    /** Sends the waiting move to Lichess. */
    fun confirmMove() {
        val node = pendingMove ?: return
        val live = tree.live ?: return cancelMove()
        // The waiting move sits on the board, one past the stream's moves.
        if (!canPlay() || !node.isMainLine || node.ply != realPly[live.gameId]?.plus(1)) {
            cancelMove()
            notice = "Move not sent: the game is not in step with Lichess. Try again."
            return
        }
        pendingMove = null
        sending = node
        realPly[live.gameId] = node.ply
        onLiveMove?.invoke(live, node.move!!)
        changed()
    }

    /** Takes the waiting move back from the board; another may be played. */
    fun cancelMove() {
        val node = pendingMove ?: return
        pendingMove = null
        generateSequence(node) { it.parent }.last().let { root ->
            trees.list.firstOrNull { it.root === root }?.delete(node)
        }
        changed()
    }

    /** How many moves deleting the board's move removes (it and every move
     * after it, variations included). */
    fun movesFromHere(): Int {
        fun count(n: Node): Int = 1 + n.children.sumOf { count(it) }
        return count(tree.current)
    }

    /** Deletes the board's move and every move after it; the board goes to
     * the move before. Their Explain answers go too, and a request running
     * on one of them is stopped. */
    fun deleteFromHere() {
        if (!canDeleteHere()) return
        val gone = tree.current
        fun isGone(n: Node) = generateSequence(n) { it.parent }.any { it === gone }
        running?.let { r -> if (answers.entries.any { it.value === r && isGone(it.key) }) stopExplain() }
        answers.keys.filter(::isGone).forEach { answers.remove(it) }
        tree.delete(gone)
        changed()
    }

    private fun changed() {
        selected = null
        promotionChoices = emptyList()
        revision++
        analyzeCurrent()
    }

    fun targets(): Set<Int> {
        val from = selected ?: return emptySet()
        return tree.current.position.legalMoves.filter { it.from == from }.map { it.to }.toSet()
    }

    // The gesture in progress (see press and release).
    private var pressedPiece: Int? = null
    private var pressedWasSelected = false

    /**
     * The pointer went down on [square], as on Lichess and Chess.com: with
     * a piece selected and [square] one of its targets, the move is played;
     * on a piece of the side to move, that piece is selected at once, so
     * its targets show before any dragging; elsewhere the selection clears.
     */
    fun press(square: Int) {
        pressedPiece = null
        if (!canMoveHere()) {
            selected = null
            return
        }
        val from = selected
        if (from != null && square in targets()) {
            moveTo(from, square)
            return
        }
        val position = tree.current.position
        val piece = position[square]
        if (piece != null && piece.color == position.sideToMove) {
            pressedWasSelected = from == square
            pressedPiece = square
            selected = square
        } else {
            selected = null
        }
    }

    /**
     * The pointer went up over [square] (null: off the board) after a
     * [press]. After a drag: a legal target plays the move, anywhere else
     * keeps the piece selected. After a click: the piece stays selected
     * for click-click, unless it was already selected (a second click
     * deselects).
     */
    fun release(square: Int?, dragged: Boolean) {
        val from = pressedPiece ?: return
        pressedPiece = null
        if (selected != from) return
        if (dragged) {
            if (square != null && square != from && square in targets()) moveTo(from, square)
        } else if (pressedWasSelected) {
            selected = null
        }
    }

    private fun moveTo(from: Int, to: Int) {
        val moves = tree.current.position.legalMoves.filter { it.from == from && it.to == to }
        if (moves.size > 1) {
            promotionChoices = moves
            return
        }
        moves.singleOrNull()?.let { play(it) }
    }

    fun play(move: Move) {
        if (!canMoveHere()) return
        val node = tree.play(move)
        // A live game in play mode: shown, but sent only once confirmed.
        if (inPlayMode) pendingMove = node
        changed()
    }

    fun cancelPromotion() {
        promotionChoices = emptyList()
        selected = null
    }

    // Stepping through the moves takes back a move waiting for confirmation:
    // what is confirmed is always the move on the board.
    fun goTo(node: Node) { cancelMove(); tree.goTo(node); changed() }
    fun first() { cancelMove(); tree.first(); changed() }
    fun back() { cancelMove(); tree.back(); changed() }
    fun forward() { cancelMove(); tree.forward(); changed() }
    fun last() { cancelMove(); tree.last(); changed() }
    fun flip() { tree.flipped = !tree.flipped; changed() }

    /** Another tree: a move waiting for confirmation is taken back, so none
     * is ever sent from a game no longer on the board. */
    fun selectTree(index: Int) {
        cancelMove()
        asking = null
        trees.select(index)
        changed()
    }
    /** Closes the current tree, dropping its answers; a request running
     * for one of its moves is stopped (no one could ever see it). */
    fun closeTree() {
        if (!trees.canClose) return
        cancelMove()
        asking = null
        val closed = tree
        val runningClosed = running?.let { r -> answers.any { (node, a) -> a === r && rootOf(node) === closed.root } } == true
        if (runningClosed) stopExplain()
        trees.close(trees.currentIndex)
        dropAnswers(closed)
        changed()
    }

    private fun rootOf(node: Node): Node = generateSequence(node) { it.parent }.last()

    fun open(newTree: GameTree) {
        cancelMove()
        asking = null
        if (trees.open(newTree) == Trees.OpenResult.Full) notice = Trees.FULL_MESSAGE
        changed()
    }

    /** True when the paste box may open; with the trees full it says so
     * instead, before anything is typed. */
    fun canPaste(): Boolean {
        if (tree.isLive) return false
        if (trees.list.size < Trees.MAX) return true
        notice = Trees.FULL_MESSAGE
        return false
    }

    /** Opens [text], a FEN or a PGN, as a new tree: null when opened, else
     * why not (shown in the paste box, which stays open). */
    fun paste(text: String): String? = if (tree.isLive) "Not during a live game." else when (val result = Paste.read(text)) {
        is Paste.Result.Refused -> result.message
        is Paste.Result.Ok -> {
            open(result.tree)
            result.notice?.let { notice = it }
            null
        }
    }

    /** "2026.11.24" for epoch milliseconds, UTC. */
    private fun pgnDate(millis: Long): String = isoDate(millis).replace('-', '.')

    /** "18:03:12" for epoch milliseconds, UTC. */
    private fun pgnTime(millis: Long): String {
        val seconds = millis.floorDiv(1000L).mod(86_400L)
        fun two(n: Long) = n.toString().padStart(2, '0')
        return "${two(seconds / 3600)}:${two(seconds / 60 % 60)}:${two(seconds % 60)}"
    }

    /** The game's page on its site (Chess.com's IDs are "live/123" or
     * "daily/123"). */
    private fun gameUrl(record: GameRecord): String = when (record.site) {
        Site.Lichess -> "https://lichess.org/${record.siteId}"
        Site.ChessCom -> "https://www.chess.com/game/${record.siteId}"
    }

    /**
     * Opens a played game in a new tree, at [ply] (null: its final
     * position); if the game is already open, its tree becomes current
     * (and moves to [ply] when given).
     */
    fun openPlayed(record: GameRecord, ply: Int? = null) {
        openGame(GameTree.fromUci(record.initialFen, record.moves, playedHeaders(record), GameRef(record.site.key, record.siteId)), ply)
    }

    /**
     * Opens a Lichess correspondence game still being played, played by
     * [me], as a live tree, or selects it if already open. Its moves come
     * from the game's stream; until then the tree starts at the position
     * Lichess listed.
     */
    fun openLive(game: OngoingGame, me: String) {
        val index = trees.liveIndex(game.gameId)
        if (index >= 0) {
            selectTree(index)
            return
        }
        val white = if (game.myColor == Color.WHITE) me else game.opponent.name
        val black = if (game.myColor == Color.WHITE) game.opponent.name else me
        val headers = buildMap {
            put("Event", "${if (game.rated) "Rated" else "Casual"} correspondence game")
            put("Site", "https://lichess.org/${game.gameId}")
            put("Date", "????.??.??")
            put("Round", "-")
            put("White", white)
            put("Black", black)
            put("Result", "*")
            game.opponent.rating?.let { put(if (game.myColor == Color.WHITE) "BlackElo" else "WhiteElo", it.toString()) }
        }
        val tree = GameTree(game.fen, headers, GameRef(Site.Lichess.key, game.gameId), LiveGame(game.gameId, game.myColor))
        tree.flipped = game.myColor == Color.BLACK
        // Opens in play mode, at the listed position (no move known yet).
        analysing.remove(game.gameId)
        arrived.remove(game.gameId)
        realPly[game.gameId] = 0
        open(tree)
    }

    /**
     * A live game has ended: its open tree, if any, becomes an ordinary
     * played game, with the final moves and headers, and analysis enabled.
     */
    fun liveEnded(record: GameRecord) {
        val index = trees.liveIndex(record.siteId)
        if (index < 0) return
        // A move still waiting for confirmation can no longer be sent.
        if (pendingMove != null && trees.list[index] === tree) cancelMove()
        if (asking?.gameId == record.siteId) asking = null
        if (sendingAction?.gameId == record.siteId) sendingAction = null
        // Tries end with the game: it becomes an ordinary tree.
        clearTries(trees.list[index], record.siteId)
        analysing.remove(record.siteId)
        realPly.remove(record.siteId)
        arrived.remove(record.siteId)
        val tree = trees.list[index]
        val sameStart = tree.root.position.fen == (Position.fromFen(record.initialFen ?: START_FEN)?.fen)
        if (!sameStart || !tree.extendMainLine(record.moves)) {
            // The tree does not start where the game did (opened from a
            // listed position): rebuilt from the full game.
            val rebuilt = GameTree.fromUci(record.initialFen, record.moves, playedHeaders(record), GameRef(record.site.key, record.siteId))
                ?: return
            rebuilt.flipped = tree.flipped
            rebuilt.last()
            trees.replace(index, rebuilt)
        } else {
            tree.headers = playedHeaders(record)
            tree.live = null
        }
        changed()
    }

    /** As the sites' own PGN exports write them, so a copied PGN carries the
     * game's details. */
    private fun playedHeaders(record: GameRecord): Map<String, String> = buildMap {
            val speed = speedOf(record.timeControl).title
            put("Event", "${if (record.rated) "Rated" else "Casual"} $speed game")
            put("Site", gameUrl(record))
            // The start in the standard Date (unknown: "????.??.??", never the
            // end passed off as the start) and Lichess's UTCTime; the end in
            // Chess.com's EndDate and EndTime, by which games are listed (All
            // Games, and the tree menu). All in UTC.
            val start = record.startedAt
            put("Date", start?.let(::pgnDate) ?: "????.??.??")
            start?.let { put("UTCTime", pgnTime(it)) }
            put("EndDate", pgnDate(record.endedAt))
            put("EndTime", pgnTime(record.endedAt))
            put("Round", "-")
            put("White", record.white)
            put("Black", record.black)
            put("Result", record.result)
            record.whiteRating?.let { put("WhiteElo", it.toString()) }
            record.blackRating?.let { put("BlackElo", it.toString()) }
            put("TimeControl", record.timeControl)
            put("Termination", record.termination)
    }

    private fun openGame(newTree: GameTree?, ply: Int?) {
        if (newTree == null) {
            notice = "This game's moves could not be read."
            return
        }
        when (val result = trees.open(newTree)) {
            is Trees.OpenResult.Opened -> moveTo(newTree, ply)
            is Trees.OpenResult.AlreadyOpen -> if (ply != null) moveTo(trees.list[result.index], ply)
            Trees.OpenResult.Full -> notice = Trees.FULL_MESSAGE
        }
        changed()
    }

    /** Puts [t] at main-line [ply], or at the end when null. */
    private fun moveTo(t: GameTree, ply: Int?) {
        val line = t.root.mainContinuation()
        t.goTo(if (ply == null) line.last() else line[ply.coerceIn(0, line.lastIndex)])
    }

    companion object {
        const val NO_ENGINE = "No engine."
        const val STARTING_ENGINE = "Starting the engine..."
    }
}
