package io.github.cigizeta.mentes.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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

    companion object {
        const val NO_ENGINE = "No engine: choose Stockfish in Settings (⚙)."
    }
}
