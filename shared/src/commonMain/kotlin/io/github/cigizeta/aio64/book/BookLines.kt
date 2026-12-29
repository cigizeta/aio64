package io.github.cigizeta.aio64.book

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.Move
import io.github.cigizeta.aio64.chess.Position

/** A line people played, a row of the Explorer's table: its [moves] in SAN,
 * the first [shared] of them the same as in the row above. */
data class BookLine(val moves: List<String>, val shared: Int)

/** A position reached from [parent]'s by the move [san] ("" for the first);
 * [next] are those after it that the table shows. */
private class LineNode(val parent: LineNode?, val san: String, val position: Position, val ply: Int, val games: Int) {
    val next = mutableListOf<LineNode>()
}

/** A move not tried yet, from [node]. */
private class Alternative(val node: LineNode, val move: Move, val games: Int) {
    fun played() = LineNode(node, node.position.san(move), node.position.play(move), node.ply + 1, games)
}

/**
 * The main lines from [start], at most [rows], up to [columns] move numbers
 * long; [played] gives the book's moves from a position, the most played
 * first ([GameBook.moves]).
 *
 * The first line is the most played move, again and again. Then the most
 * played alternative along the way opens another, which goes on in the same
 * way, until there are enough: a rare move never takes the place of a common
 * one. A line that reaches a position already in the table is left out: it
 * would go on with the same moves, only another order of them (developer,
 * 2026-12-29).
 */
fun bookLines(
    start: Position,
    rows: Int,
    columns: Int,
    played: (Position) -> List<Pair<Move, MoveCounts>>,
): List<BookLine> {
    // With Black to move the first column has one move only.
    val plies = columns * 2 - if (start.sideToMove == Color.BLACK) 1 else 0
    val alternatives = mutableListOf<Alternative>()
    val shown = mutableSetOf<Long>()

    /** Follows the most played moves from [from] to the line's last position,
     * collecting the others; null when it joins a line of the table. */
    fun follow(from: LineNode): LineNode? {
        var node = from
        while (true) {
            if (node.position.zobrist in shown) return null
            if (node.ply >= plies) return node
            // The book pools transpositions: a rare move can lead to a
            // popular position, whose moves count no more than it does.
            val moves = played(node.position).map { (move, counts) -> Alternative(node, move, minOf(counts.games, node.games)) }
            val best = moves.firstOrNull() ?: return node
            alternatives += moves.drop(1)
            node = best.played()
        }
    }

    /** Puts the line that ends with [last] in the table. */
    fun show(last: LineNode) {
        var node = last
        while (true) {
            shown += node.position.zobrist
            val parent = node.parent ?: return
            if (node !in parent.next) parent.next += node
            node = parent
        }
    }

    val root = LineNode(null, "", start, 0, Int.MAX_VALUE)
    val first = follow(root)
    if (first == null || first === root) return emptyList()
    show(first)
    var count = 1
    while (count < rows) {
        // The first found, when equally played.
        val most = alternatives.maxByOrNull { it.games } ?: break
        alternatives -= most
        show(follow(most.played()) ?: continue)
        count++
    }

    val lines = mutableListOf<BookLine>()
    fun collect(node: LineNode, path: List<String>) {
        if (node.next.isEmpty()) {
            val above = lines.lastOrNull()?.moves.orEmpty()
            lines += BookLine(path, path.zip(above).takeWhile { (a, b) -> a == b }.size)
        }
        node.next.sortedByDescending { it.games }.forEach { collect(it, path + it.san) }
    }
    collect(root, emptyList())
    return lines
}
