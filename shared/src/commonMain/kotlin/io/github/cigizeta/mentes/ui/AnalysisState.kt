package io.github.cigizeta.mentes.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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

    private fun changed() {
        selected = null
        promotionChoices = emptyList()
        revision++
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
}
