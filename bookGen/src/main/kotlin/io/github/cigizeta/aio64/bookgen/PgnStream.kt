package io.github.cigizeta.aio64.bookgen

import io.github.cigizeta.aio64.chess.START_FEN
import java.io.Reader

enum class Result { WHITE, DRAW, BLACK }

/** A game as written in the file: its tags and its main line's moves, not
 * yet checked against the rules. */
class RawGame(val tags: Map<String, String>, val moves: List<String>) {
    /** Null for a game without a result ("*", or none at all). */
    val result: Result? = when (tags["Result"]) {
        "1-0" -> Result.WHITE
        "1/2-1/2" -> Result.DRAW
        "0-1" -> Result.BLACK
        else -> null
    }
    val whiteElo: Int? = elo("WhiteElo")
    val blackElo: Int? = elo("BlackElo")

    /** Played by other rules than standard chess. */
    val isVariant: Boolean
        get() = tags["Variant"].orEmpty().lowercase() !in setOf("", "standard", "chess", "from position")

    /** Starts from another position than the usual one (move counters aside). */
    val isOtherStart: Boolean
        get() {
            val fen = tags["FEN"]?.takeIf { tags["SetUp"] != "0" } ?: return false
            return fen.trim().split(SPACES).take(4) != START_FEN.split(' ').take(4)
        }

    // Two bytes hold a rating in the book.
    private fun elo(tag: String): Int? = tags[tag]?.trim()?.toIntOrNull()?.takeIf { it in 1..0xFFFF }

    private companion object {
        val SPACES = Regex("\\s+")
    }
}

/**
 * Reads a PGN collection one game at a time, so its size does not matter.
 * Comments, variations and glyphs are skipped. The moves are only split, not
 * read: that is the slow part, left to several threads.
 */
class PgnStream(private val input: Reader) {
    private val buffer = CharArray(1 shl 16)
    private var size = 0
    private var pos = 0
    private var lineStart = true

    init {
        // A UTF-8 byte order mark, as it looks when read byte by byte.
        if (peek() == 0xEF && size >= 3 && buffer[1].code == 0xBB && buffer[2].code == 0xBF) pos = 3
    }

    /** The next game, or null at the end. */
    fun next(): RawGame? {
        val tags = HashMap<String, String>()
        val moves = ArrayList<String>()
        var depth = 0
        while (true) {
            val c = peek()
            if (c < 0) return if (tags.isEmpty() && moves.isEmpty()) null else RawGame(tags, moves)
            when (c.toChar()) {
                '[' -> if (lineStart) {
                    // A tag after moves: the next game, the result left out.
                    if (moves.isNotEmpty()) return RawGame(tags, moves)
                    depth = 0
                    tag()?.let { (name, value) -> tags[name] = value }
                } else {
                    take()
                }
                '%' -> if (lineStart) skipLine() else take()
                ';' -> skipLine()
                '{' -> skipComment()
                '(' -> { take(); depth++ }
                ')' -> { take(); if (depth > 0) depth-- }
                ']', '}' -> take()
                else -> if (c.toChar().isWhitespace()) {
                    take()
                } else {
                    val token = token()
                    if (depth > 0) continue
                    if (token in RESULTS) {
                        if (tags.isNotEmpty() || moves.isNotEmpty()) return RawGame(tags, moves)
                    } else {
                        move(token)?.let { moves += it }
                    }
                }
            }
        }
    }

    /** The move in a token, or null for a move number or a glyph. */
    private fun move(token: String): String? {
        if (token[0] == '$' || token == "e.p." || token.all { it == '!' || it == '?' }) return null
        // "12", "12.", "12...", and a move written with its number: "12.Nf3".
        var digits = 0
        while (digits < token.length && token[digits] in '0'..'9') digits++
        if (digits == token.length) return null
        var start = digits
        while (start < token.length && token[start] == '.') start++
        if (start == token.length) return null
        return if (start > digits) token.substring(start) else token
    }

    private fun token(): String {
        val out = StringBuilder()
        while (true) {
            val c = peek()
            if (c < 0 || c.toChar().isWhitespace() || c.toChar() in "{}()[];") return out.toString()
            out.append(take())
        }
    }

    /** One tag, from its "[" to its "]", or to the line's end when that is
     * missing; null when it is not a name and a quoted value. */
    private fun tag(): Pair<String, String>? {
        take()
        val name = StringBuilder()
        val value = StringBuilder()
        var quoted = false
        var hasValue = false
        while (true) {
            val c = peek()
            if (c < 0 || c.toChar() == '\n') break
            take()
            when {
                quoted && c.toChar() == '\\' -> if (peek() >= 0) value.append(take())
                c.toChar() == '"' -> { quoted = !quoted; hasValue = true }
                quoted -> value.append(c.toChar())
                c.toChar() == ']' -> break
                !hasValue && !c.toChar().isWhitespace() -> name.append(c.toChar())
            }
        }
        return if (hasValue && name.isNotEmpty()) name.toString() to value.toString() else null
    }

    private fun skipLine() {
        while (peek() >= 0) if (take() == '\n') return
    }

    private fun skipComment() {
        while (peek() >= 0) if (take() == '}') return
    }

    private fun peek(): Int {
        if (pos == size) {
            size = input.read(buffer).coerceAtLeast(0)
            pos = 0
            if (size == 0) return -1
        }
        return buffer[pos].code
    }

    private fun take(): Char {
        val c = buffer[pos++]
        // Spaces before a line's first character do not count.
        lineStart = c == '\n' || (lineStart && c.isWhitespace())
        return c
    }

    private companion object {
        val RESULTS = setOf("1-0", "0-1", "1/2-1/2", "*")
    }
}
