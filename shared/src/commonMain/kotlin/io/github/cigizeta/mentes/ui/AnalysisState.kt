package io.github.cigizeta.mentes.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import io.github.cigizeta.mentes.explain.Explain
import io.github.cigizeta.mentes.games.GameRecord
import io.github.cigizeta.mentes.games.GamesService
import io.github.cigizeta.mentes.games.MasterRecord
import io.github.cigizeta.mentes.games.MasterService
import io.github.cigizeta.mentes.games.OpeningBook
import io.github.cigizeta.mentes.games.key
import io.github.cigizeta.mentes.games.title
import io.github.cigizeta.mentes.chess.GameRef
import io.github.cigizeta.mentes.explain.ExplainException
import io.github.cigizeta.mentes.explain.Explainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import io.github.cigizeta.mentes.engine.Analyzer
import io.github.cigizeta.mentes.engine.EngineResult
import io.github.cigizeta.mentes.engine.InfoLine
import io.github.cigizeta.mentes.chess.GameTree
import io.github.cigizeta.mentes.chess.Move
import io.github.cigizeta.mentes.chess.Node
import io.github.cigizeta.mentes.chess.Trees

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

    /** True while the Settings dialog is open. */
    var settingsOpen by mutableStateOf(false)

    /** The local game databases; set by the app at startup. */
    var games: GamesService? = null

    /** The master database; set by the app at startup. */
    var master: MasterService? = null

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

    /** Why there are no engine lines (no engine set, or it failed), or null. */
    var engineStatus by mutableStateOf<String?>(NO_ENGINE)
        private set

    /** The deepest result seen per FEN; written from the engine's thread. */
    private val results = mutableStateMapOf<String, EngineResult>()

    fun resultFor(fen: String): EngineResult? = results[fen]

    /** Replaces the engine (closing the old one); null removes it. */
    fun attachEngine(newEngine: Analyzer?, status: String? = null) {
        engine?.close()
        engine = newEngine
        engineStatus = if (newEngine == null) status ?: NO_ENGINE else null
        analyzeCurrent()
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

    /** The answer so far (reasoning blocks hidden). */
    var explainText by mutableStateOf("")
        private set

    /** The model's reasoning, shown above the answer. */
    var explainThinking by mutableStateOf("")
        private set

    /** How long the model thought, once its answer started; null while
     * still thinking or when it did not think. */
    var thinkingSeconds by mutableStateOf<Int?>(null)
        private set

    /** What the explanation is about, e.g. "Analysis 1, after 1. e4". */
    var explainTitle by mutableStateOf<String?>(null)
        private set

    /** Progress or a failure, shown above the answer; null when done. */
    var explainStatus by mutableStateOf<String?>(null)
        private set

    var explaining by mutableStateOf(false)
        private set

    private var explainJob: Job? = null

    /**
     * Explains the board's position: waits until the engine reaches
     * [Explain.MIN_DEPTH] there (or uses a deeper known result), then streams
     * the answer. Moving away before that depth drops the request, so an
     * answer is never about another position.
     */
    fun explain(scope: CoroutineScope) {
        if (explaining) return
        val ex = explainer ?: run {
            explainStatus = "No AI endpoint: set it in Settings (⚙)."
            return
        }
        val node = tree.current
        val position = node.position
        val fen = position.fen
        val gameOver = position.legalMoves.isEmpty()
        if (!gameOver && engine == null) {
            explainStatus = engineStatus ?: NO_ENGINE
            return
        }
        val label = trees.label(trees.currentIndex)

        explainJob = scope.launch {
            explaining = true
            try {
                var result: EngineResult? = null
                if (!gameOver) {
                    explainStatus = "Waiting for depth ${Explain.MIN_DEPTH}..."
                    val (reached, _) = snapshotFlow {
                        revision
                        results[fen]?.takeIf { it.depth >= Explain.MIN_DEPTH } to (tree.current.position.fen != fen)
                    }.first { (reached, moved) -> reached != null || moved }
                    if (reached == null) {
                        explainStatus = "Not sent: the board moved before depth ${Explain.MIN_DEPTH}."
                        return@launch
                    }
                    result = reached
                }
                val message = Explain.message(label, node, engine?.name ?: "Engine", result)
                explainTitle = message.lineSequence().first().removePrefix("Explain this position (").removeSuffix(").")
                explainText = ""
                explainThinking = ""
                thinkingSeconds = null
                explainStatus = "Asking ${ex.model}..."
                var raw = ""
                var reasoning = ""
                var thinkingStart: TimeMark? = null
                fun thinking() {
                    if (thinkingStart == null) thinkingStart = TimeSource.Monotonic.markNow()
                }
                fun answering() {
                    val start = thinkingStart
                    if (start != null && thinkingSeconds == null) {
                        thinkingSeconds = start.elapsedNow().inWholeSeconds.toInt().coerceAtLeast(1)
                    }
                }
                val finish = ex.stream(
                    Explain.SYSTEM_PROMPT,
                    message,
                    onReasoning = { delta ->
                        thinking()
                        reasoning += delta
                        explainThinking = reasoning
                        explainStatus = null
                    },
                    onDelta = { delta ->
                        raw += delta
                        // Some models think inline, in a leading <think> block.
                        val (inline, answer) = Explain.splitThink(raw)
                        if (inline.isNotEmpty()) {
                            thinking()
                            explainThinking = inline
                        }
                        explainText = answer
                        if (answer.isNotEmpty()) answering()
                        if (inline.isNotEmpty() || answer.isNotEmpty()) explainStatus = null
                    },
                )
                explainStatus = when {
                    finish == "length" -> "Truncated: the model reached its length limit."
                    explainText.isBlank() -> "The model returned no text."
                    else -> null
                }
            } catch (e: ExplainException) {
                explainStatus = e.message
            } catch (e: CancellationException) {
                explainStatus = "Stopped."
                throw e
            } finally {
                explaining = false
            }
        }
    }

    fun stopExplain() {
        explainJob?.cancel()
    }

    private fun analyzeCurrent() {
        val engine = engine ?: return
        val position = tree.current.position
        if (position.legalMoves.isEmpty()) engine.stop() else engine.analyze(position.fen)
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

    /** A tap on [square]: pick up a piece of the side to move, or move the
     * picked-up piece there. */
    fun tap(square: Int) {
        val position = tree.current.position
        val from = selected
        if (from != null && square in targets()) {
            moveTo(from, square)
            return
        }
        val piece = position[square]
        selected = if (piece != null && piece.color == position.sideToMove && square != from) square else null
    }

    fun drag(from: Int, to: Int) {
        if (tree.current.position.legalMoves.any { it.from == from && it.to == to }) moveTo(from, to)
        else selected = null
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
        tree.play(move)
        changed()
    }

    fun cancelPromotion() {
        promotionChoices = emptyList()
        selected = null
    }

    fun goTo(node: Node) { tree.goTo(node); changed() }
    fun first() { tree.first(); changed() }
    fun back() { tree.back(); changed() }
    fun forward() { tree.forward(); changed() }
    fun last() { tree.last(); changed() }
    fun flip() { tree.flipped = !tree.flipped; changed() }
    fun promoteToMainLine() { tree.promoteToMainLine(tree.current); changed() }

    fun selectTree(index: Int) { trees.select(index); changed() }
    fun closeTree() { trees.close(trees.currentIndex); changed() }

    fun open(newTree: GameTree) {
        if (trees.open(newTree) == Trees.OpenResult.Full) notice = Trees.FULL_MESSAGE
        changed()
    }

    /**
     * Opens a played game in a new tree, at [ply] (null: its final
     * position); if the game is already open, its tree becomes current
     * (and moves to [ply] when given).
     */
    fun openPlayed(record: GameRecord, ply: Int? = null) {
        val headers = buildMap {
            put("White", record.white)
            put("Black", record.black)
            record.whiteRating?.let { put("WhiteElo", it.toString()) }
            record.blackRating?.let { put("BlackElo", it.toString()) }
            put("Result", record.result)
            put("Site", record.site.title)
        }
        openGame(GameTree.fromUci(record.initialFen, record.moves, headers, GameRef(record.site.key, record.siteId)), ply)
    }

    /**
     * Opens a master game like [openPlayed]. Its reference is the game's
     * duplicate key, which a rebuild of the database keeps, so a restored
     * tree is still recognized as that game.
     */
    fun openMaster(record: MasterRecord, ply: Int? = null) {
        val headers = buildMap {
            record.event?.let { put("Event", it) }
            record.site?.let { put("Site", it) }
            record.date?.let { put("Date", it) }
            record.round?.let { put("Round", it) }
            put("White", record.white)
            put("Black", record.black)
            record.whiteElo?.let { put("WhiteElo", it.toString()) }
            record.blackElo?.let { put("BlackElo", it.toString()) }
            put("Result", record.result)
        }
        openGame(GameTree.fromUci(record.initialFen, record.moves, headers, GameRef(MASTER_SITE, record.key)), ply)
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
        const val NO_ENGINE = "No engine: choose Stockfish in Settings (⚙)."

        /** The site part of a master game's tree reference. */
        const val MASTER_SITE = "master"
    }
}
