package io.github.cigizeta.aio64.wikibook

import io.github.cigizeta.aio64.chess.Node
import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.chess.moveFromSan

/** The title of the book's main page, which is about the starting position. */
const val WIKIBOOK_TITLE = "Chess Opening Theory"

/** What the titles of the other pages start with. */
const val WIKIBOOK_PREFIX = "$WIKIBOOK_TITLE/"

/** The moves a page's title names, "1. e4 c5 2. Nf3" (none for the starting
 * position), and the key of the position they reach ([Position.zobrist]). */
class WikiLine(val moves: String, val key: Long)

/**
 * Reads the titles of the Wikibook's pages, such as "Chess Opening
 * Theory/1. e4/1...c5/2. Nf3". The wiki is written by many hands: spaces
 * after numbers and slashes between moves may be missing, castling may be
 * written with zeros. One reader for a whole list: titles share their
 * beginnings, whose positions are kept rather than played again.
 */
class WikiTitles {
    private class Reached(val position: Position, val sans: List<String>)

    private val known = HashMap<List<String>, Reached>()

    /** Null for a title that is not a line of legal moves: never guessed. */
    fun read(title: String): WikiLine? {
        if (title == WIKIBOOK_TITLE) return WikiLine("", START.position.zobrist)
        if (!title.startsWith(WIKIBOOK_PREFIX)) return null
        val tokens = title.removePrefix(WIKIBOOK_PREFIX).split('/', ' ', '_')
            .map { it.replace(NUMBER, "") }
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null
        val reached = reach(tokens) ?: return null
        return WikiLine(numbered(reached.sans), reached.position.zobrist)
    }

    private fun reach(tokens: List<String>): Reached? {
        if (tokens.isEmpty()) return START
        known[tokens]?.let { return it }
        val before = reach(tokens.dropLast(1)) ?: return null
        val move = before.position.moveFromSan(tokens.last()) ?: return null
        return Reached(before.position.play(move), before.sans + before.position.san(move)).also { known[tokens] = it }
    }

    private companion object {
        val START = Reached(Position.start(), emptyList())

        /** "1.", "1...", "1" and an ellipsis in one character, or a number
         * alone; not the zeros of "0-0". */
        val NUMBER = Regex("^(\\d*[.\u2026]+|\\d+$)")
    }
}

/** Moves from the starting position with their numbers: "1. e4 c5 2. Nf3". */
fun numbered(sans: List<String>): String =
    sans.withIndex().joinToString(" ") { (ply, san) -> if (ply % 2 == 0) "${ply / 2 + 1}. $san" else san }

/** The moves that led to [node], in the form of [WikiLine.moves]. */
fun movesTo(node: Node): String = numbered(generateSequence(node) { it.parent }.mapNotNull { it.san }.toList().asReversed())
