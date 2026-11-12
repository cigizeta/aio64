package io.github.cigizeta.mentes

import io.github.cigizeta.mentes.chess.GameRef
import io.github.cigizeta.mentes.chess.GameTree
import io.github.cigizeta.mentes.chess.Pgn
import io.github.cigizeta.mentes.chess.PgnException
import io.github.cigizeta.mentes.chess.Trees
import kotlinx.serialization.Serializable

/** What session.json holds: the open trees and the window. */
@Serializable
data class Session(
    val trees: List<SavedTree> = emptyList(),
    val currentTree: Int = 0,
    val window: SavedWindow? = null,
)

/** One tree as PGN (headers, moves, variations), plus what PGN cannot
 * hold: the current move (child indexes from the start), flip, game ref. */
@Serializable
data class SavedTree(
    val pgn: String,
    val currentPath: List<Int> = emptyList(),
    val flipped: Boolean = false,
    val refSite: String? = null,
    val refId: String? = null,
)

/** Window bounds in dp. */
@Serializable
data class SavedWindow(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val maximized: Boolean = false,
)

fun Trees.toSaved(): List<SavedTree> = list.map { tree ->
    val path = generateSequence(tree.current) { it.parent }
        .mapNotNull { node -> node.parent?.children?.indexOf(node) }
        .toList()
        .asReversed()
    SavedTree(Pgn.write(tree), path, tree.flipped, tree.ref?.site, tree.ref?.id)
}

/** The saved trees, skipping any that no longer read; null when none do. */
fun Session.restoreTrees(): Trees? {
    val restored = trees.mapNotNull { saved ->
        val ref = if (saved.refSite != null && saved.refId != null) GameRef(saved.refSite, saved.refId) else null
        val tree = try {
            Pgn.read(saved.pgn) { ref }.singleOrNull()?.tree
        } catch (e: PgnException) {
            null
        } ?: return@mapNotNull null
        var node = tree.root
        for (i in saved.currentPath) node = node.children.getOrNull(i) ?: break
        tree.goTo(node)
        tree.flipped = saved.flipped
        tree
    }.take(Trees.MAX)
    if (restored.isEmpty()) return null
    return Trees.of(restored, currentTree.coerceIn(0, restored.lastIndex))
}

/** Convenience for a fresh start. */
fun freshTrees(): Trees = Trees(GameTree())
