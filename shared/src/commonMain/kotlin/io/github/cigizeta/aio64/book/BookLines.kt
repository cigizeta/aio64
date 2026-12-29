package io.github.cigizeta.aio64.book

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.Move
import io.github.cigizeta.aio64.chess.Position

/** A line people played, a row of the Explorer's table: its [moves] in SAN,
 * the first [shared] of them the same as in the row above. */
data class BookLine(val moves: List<String>, val shared: Int)

/** A position of the table, reached by the move [san] ("" for the first);
 * [next] are the moves shown from it, each opening a row but the first. */
private class LineNode(val san: String, val position: Position, val ply: Int, val games: Int) {
    val next = mutableListOf<LineNode>()
}

/** A move not shown yet, from [node]. */
private class Alternative(val node: LineNode, val move: Move, val games: Int)

/**
 * The main lines from [start], at most [rows], up to [columns] move numbers
 * long; [played] gives the book's moves from a position, the most played
 * first ([GameBook.moves]).
 *
 * The first line is the most played move, again and again. Then the most
 * played alternative along the lines there are opens another, which goes on
 * in the same way, until there are enough: a rare move never takes the place
 * of a common one.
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

    /** Follows the most played moves from [from], collecting the others. */
    fun follow(from: LineNode) {
        var node = from
        while (node.ply < plies) {
            // The book pools transpositions: a rare move can lead to a
            // popular position, whose moves count no more than it does.
            val moves = played(node.position).map { (move, counts) -> Alternative(node, move, minOf(counts.games, node.games)) }
            val best = moves.firstOrNull() ?: return
            alternatives += moves.drop(1)
            node = best.open()
        }
    }

    val root = LineNode("", start, 0, Int.MAX_VALUE)
    follow(root)
    if (root.next.isEmpty()) return emptyList()
    repeat(rows - 1) {
        // The first found, when equally played: the nearest to the start.
        val most = alternatives.maxByOrNull { it.games } ?: return@repeat
        alternatives -= most
        follow(most.open())
    }

    val lines = mutableListOf<BookLine>()
    fun collect(node: LineNode, path: List<String>) {
        if (node.next.isEmpty()) {
            val above = lines.lastOrNull()?.moves.orEmpty()
            lines += BookLine(path, path.zip(above).takeWhile { (a, b) -> a == b }.size)
        }
        node.next.forEach { collect(it, path + it.san) }
    }
    collect(root, emptyList())
    return lines
}

/** Shows the move: the position after it, added to those of its node. */
private fun Alternative.open(): LineNode =
    LineNode(node.position.san(move), node.position.play(move), node.ply + 1, games).also { node.next += it }
