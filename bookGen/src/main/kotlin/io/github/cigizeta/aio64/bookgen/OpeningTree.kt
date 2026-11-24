package io.github.cigizeta.aio64.bookgen

import io.github.cigizeta.aio64.chess.Move
import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.chess.moveFromSan

/** A book move: from the position [parent] (Zobrist key), [move] leads to
 * the position [child]. */
data class Edge(val parent: Long, val move: Move, val child: Long)

/**
 * The positions of the openings files as a book: every position along every
 * line (its prefixes too), with the moves leading out of it. A position
 * reached by several move orders appears once (by Zobrist key).
 */
class OpeningTree private constructor(val lines: Int, val edges: List<Edge>, val children: Map<Long, Position>) {
    companion object {
        private val MOVE_NUMBER = Regex("""^\d+\.+""")

        /** From the openings files shipped with the app (a.tsv to e.tsv). */
        fun fromResources(): OpeningTree {
            val pgns = "abcde".flatMap { volume ->
                val stream = OpeningTree::class.java.getResourceAsStream("/openings/$volume.tsv")
                    ?: error("openings/$volume.tsv missing from the classpath")
                stream.bufferedReader().useLines { lines ->
                    lines.drop(1).mapNotNull { it.split('\t').getOrNull(2)?.trim() }.toList()
                }
            }
            return of(pgns)
        }

        /** From lines in PGN movetext ("1. e4 e5 2. Nf3"), all from the start. */
        fun of(pgns: List<String>): OpeningTree {
            val edges = LinkedHashSet<Edge>()
            val children = LinkedHashMap<Long, Position>()
            var count = 0
            for (pgn in pgns) {
                var p = Position.start()
                var ok = true
                for (token in pgn.split(' ')) {
                    val san = token.replace(MOVE_NUMBER, "")
                    if (san.isEmpty()) continue
                    val move = p.moveFromSan(san)
                    if (move == null) {
                        // A line our rules reject: its moves so far still count.
                        ok = false
                        break
                    }
                    val next = p.play(move)
                    edges += Edge(p.zobrist, move, next.zobrist)
                    children.putIfAbsent(next.zobrist, next)
                    p = next
                }
                if (ok) count++
            }
            return OpeningTree(count, edges.toList(), children)
        }
    }
}
