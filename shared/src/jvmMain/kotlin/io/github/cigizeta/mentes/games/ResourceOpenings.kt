package io.github.cigizeta.mentes.games

import io.github.cigizeta.mentes.chess.Position
import io.github.cigizeta.mentes.chess.moveFromSan

/**
 * Opening names from the bundled lichess-org/chess-openings files
 * (resources openings/a.tsv to e.tsv, CC0-1.0; see openings/SOURCE.md).
 * Each row's moves are replayed with our rules and the final position's
 * Zobrist hash keyed to its ECO code and name. Loaded once, on first use
 * (a few thousand short lines).
 */
object ResourceOpenings : OpeningBook {
    private val byHash: Map<Long, Pair<String, String>> by lazy { load() }

    override fun name(hash: Long): Pair<String, String>? = byHash[hash]

    private val MOVE_NUMBER = Regex("""^\d+\.+""")

    private fun load(): Map<Long, Pair<String, String>> {
        val map = HashMap<Long, Pair<String, String>>()
        for (volume in "abcde") {
            val stream = ResourceOpenings::class.java.getResourceAsStream("/openings/$volume.tsv") ?: continue
            stream.bufferedReader().useLines { lines ->
                for ((index, line) in lines.withIndex()) {
                    if (index == 0) continue // header: eco, name, pgn
                    val cols = line.split('\t')
                    if (cols.size < 3) continue
                    val position = replay(cols[2].trim()) ?: continue
                    // Several rows may share a position; the first wins.
                    map.putIfAbsent(position.zobrist, cols[0].trim() to cols[1].trim())
                }
            }
        }
        return map
    }

    private fun replay(pgn: String): Position? {
        var p = Position.start()
        for (token in pgn.split(' ')) {
            val san = token.replace(MOVE_NUMBER, "")
            if (san.isEmpty()) continue
            p = p.play(p.moveFromSan(san) ?: return null)
        }
        return p
    }
}
