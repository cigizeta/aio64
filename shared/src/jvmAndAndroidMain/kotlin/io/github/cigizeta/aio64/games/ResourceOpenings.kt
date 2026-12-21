package io.github.cigizeta.aio64.games

import io.github.cigizeta.aio64.AppFiles
import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.chess.moveFromSan

/**
 * Opening names from the bundled lichess-org/chess-openings files
 * (openings/a.tsv to e.tsv, CC0-1.0; see openings/SOURCE.md): each row's
 * moves are replayed with our rules, and the final position's Zobrist hash
 * keyed to its ECO code and name. Loaded once, on first use.
 *
 * Replaying a few thousand lines takes a moment on a phone, with the name
 * missing meanwhile at every start. So the Android build does it, and packs
 * only the result, [NAMES] (see [write]); the desktop replays.
 */
object ResourceOpenings : OpeningBook {
    /** Hash, ECO code and name, separated by tabs. */
    const val NAMES = "openings/names.tsv"

    private val byHash: Map<Long, Pair<String, String>> by lazy {
        AppFiles.open(NAMES)?.use { read(it.bufferedReader().readText()) } ?: replayAll()
    }

    override fun name(hash: Long): Pair<String, String>? = byHash[hash]

    /** The content of [NAMES]. */
    fun write(names: Map<Long, Pair<String, String>>): String =
        names.entries.joinToString("") { (hash, opening) -> "$hash\t${opening.first}\t${opening.second}\n" }

    fun read(text: String): Map<Long, Pair<String, String>> {
        val map = HashMap<Long, Pair<String, String>>()
        for (line in text.lineSequence()) {
            val cols = line.split('\t')
            if (cols.size == 3) map[cols[0].toLong()] = cols[1] to cols[2]
        }
        return map
    }

    private val MOVE_NUMBER = Regex("""^\d+\.+""")

    /** The names from the original files. */
    fun replayAll(): Map<Long, Pair<String, String>> {
        val map = HashMap<Long, Pair<String, String>>()
        // The positions already reached, by the moves leading there: most
        // lines begin as others do, and replaying each from the first move
        // takes several times the work.
        val reached = HashMap<String, Position>()
        for (volume in "abcde") {
            val stream = AppFiles.open("openings/$volume.tsv") ?: continue
            stream.bufferedReader().useLines { lines ->
                for ((index, line) in lines.withIndex()) {
                    if (index == 0) continue // header: eco, name, pgn
                    val cols = line.split('\t')
                    if (cols.size < 3) continue
                    val position = replay(cols[2].trim(), reached) ?: continue
                    // Several rows may share a position; the first wins.
                    map.putIfAbsent(position.zobrist, cols[0].trim() to cols[1].trim())
                }
            }
        }
        return map
    }

    private fun replay(pgn: String, reached: HashMap<String, Position>): Position? {
        var moves = ""
        var p = reached.getOrPut(moves) { Position.start() }
        for (token in pgn.split(' ')) {
            val san = token.replace(MOVE_NUMBER, "")
            if (san.isEmpty()) continue
            moves += " $san"
            p = reached[moves] ?: p.play(p.moveFromSan(san) ?: return null).also { reached[moves] = it }
        }
        return p
    }
}
