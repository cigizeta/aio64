package io.github.cigizeta.aio64.chess

/** A game read from PGN: its headers and its tree (variations kept). */
class PgnGame(val headers: Map<String, String>, val tree: GameTree)

class PgnException(message: String) : Exception(message)

object Pgn {
    private val RESULTS = setOf("1-0", "0-1", "1/2-1/2", "*")
    private val MOVE_NUMBER = Regex("""\d+\.*""")

    /**
     * Every game in [text]. Comments, NAGs and annotation glyphs are
     * skipped; variations are kept. A game with an illegal or unreadable
     * move fails with [PgnException] naming it.
     */
    fun read(text: String, ref: (Map<String, String>) -> GameRef? = { null }): List<PgnGame> {
        val games = mutableListOf<PgnGame>()
        var headers = linkedMapOf<String, String>()
        var tree: GameTree? = null
        var cur: Node? = null
        val stack = ArrayDeque<Node>()
        var inMoves = false

        fun treeFor(): GameTree {
            tree?.let { return it }
            val fen = headers["FEN"]?.takeIf { headers["SetUp"] != "0" } ?: START_FEN
            if (Position.fromFen(fen) == null) throw PgnException("bad FEN in game ${describe(headers)}: $fen")
            return GameTree(fen, headers.toMap(), ref(headers)).also { tree = it; cur = it.root }
        }

        fun finish() {
            if (headers.isNotEmpty() || tree != null) {
                val t = treeFor()
                games += PgnGame(t.headers, t)
            }
            headers = linkedMapOf()
            tree = null
            cur = null
            stack.clear()
            inMoves = false
        }

        var i = 0
        val n = text.length
        while (i < n) {
            val c = text[i]
            when {
                c.isWhitespace() -> i++
                c == '%' && (i == 0 || text[i - 1] == '\n') -> i = lineEnd(text, i)
                c == ';' -> i = lineEnd(text, i)
                c == '{' -> i = (text.indexOf('}', i).takeIf { it >= 0 } ?: (n - 1)) + 1
                c == '[' -> {
                    if (inMoves) finish()
                    val end = tagEnd(text, i)
                    parseTag(text.substring(i + 1, end))?.let { (k, v) -> headers[k] = v }
                    i = end + 1
                }
                c == '(' -> {
                    val t = treeFor()
                    inMoves = true
                    val node = cur ?: t.root
                    stack.addLast(node)
                    cur = node.parent ?: throw PgnException("variation before any move in ${describe(headers)}")
                    i++
                }
                c == ')' -> {
                    cur = stack.removeLastOrNull() ?: throw PgnException("unbalanced ')' in ${describe(headers)}")
                    i++
                }
                else -> {
                    var j = i
                    while (j < n && !text[j].isWhitespace() && text[j] !in "{}()[];") j++
                    val token = text.substring(i, j)
                    i = j
                    when {
                        token in RESULTS -> if (stack.isEmpty()) { treeFor(); finish() }
                        token.startsWith('$') -> {}
                        token.all { it in "!?" } -> {}
                        MOVE_NUMBER.matches(token) -> {}
                        else -> {
                            val t = treeFor()
                            inMoves = true
                            val stripped = token.replace(MOVE_PREFIX, "")
                            if (stripped.isEmpty()) continue
                            val node = cur ?: t.root
                            val move = node.position.moveFromSan(stripped)
                                ?: throw PgnException("illegal move '$token' in ${describe(headers)}")
                            cur = node.child(move)
                        }
                    }
                }
            }
        }
        if (tree != null || headers.isNotEmpty()) finish()
        return games
    }

    private val MOVE_PREFIX = Regex("""^\d+\.+""")

    /** The tree as PGN: headers, then the moves with variations in
     * parentheses, then the result. */
    fun write(tree: GameTree): String = buildString {
        // The Seven Tag Roster first, in the standard's order, with its
        // "unknown" values when the tree lacks one (an analysis tree has
        // none), as other programs expect; then the tree's other headers.
        val headers = LinkedHashMap<String, String>()
        for ((tag, unknown) in SEVEN_TAG_ROSTER) headers[tag] = tree.headers[tag] ?: unknown
        headers.putAll(tree.headers)
        val startFen = tree.root.position.fen
        if (startFen != START_FEN) {
            headers["SetUp"] = "1"
            headers["FEN"] = startFen
        }
        val result = headers["Result"] ?: "*"
        for ((k, v) in headers) append("[$k \"${v.replace("\\", "\\\\").replace("\"", "\\\"")}\"]\n")
        if (headers.isNotEmpty()) append('\n')
        val moves = mutableListOf<String>()
        writeFrom(tree.root, moves, forceNumber = true)
        moves += result
        append(moves.joinToString(" "))
        append('\n')
    }

    /** Movetext only, for display: variations in parentheses, no result. */
    fun movetext(tree: GameTree): String {
        val moves = mutableListOf<String>()
        writeFrom(tree.root, moves, forceNumber = true)
        return moves.joinToString(" ")
    }

    /** One piece of movetext for display: a numbered or bare move (with
     * its node), or a parenthesis (node null). */
    data class Token(val text: String, val node: Node?)

    /** The movetext as tokens, in the same order and numbering as [write]. */
    fun tokens(tree: GameTree): List<Token> {
        val out = mutableListOf<Token>()
        tokensFrom(tree.root, out, forceNumber = true)
        return out
    }

    private fun tokensFrom(node: Node, out: MutableList<Token>, forceNumber: Boolean) {
        val main = node.children.firstOrNull() ?: return
        out += Token(numbered(node.position, main.san!!, forceNumber), main)
        val variations = node.children.drop(1)
        for (v in variations) {
            out += Token("(", null)
            out += Token(numbered(node.position, v.san!!, true), v)
            tokensFrom(v, out, forceNumber = false)
            out += Token(")", null)
        }
        tokensFrom(main, out, forceNumber = variations.isNotEmpty())
    }

    private fun writeFrom(node: Node, out: MutableList<String>, forceNumber: Boolean) {
        val main = node.children.firstOrNull() ?: return
        out += numbered(node.position, main.san!!, forceNumber)
        val variations = node.children.drop(1)
        for (v in variations) {
            out += "(" + numbered(node.position, v.san!!, true)
            val inner = mutableListOf<String>()
            writeFrom(v, inner, forceNumber = false)
            if (inner.isNotEmpty()) out += inner
            out[out.lastIndex] = out.last() + ")"
        }
        writeFrom(main, out, forceNumber = variations.isNotEmpty())
    }

    private fun numbered(before: Position, san: String, force: Boolean): String = when {
        before.sideToMove == Color.WHITE -> "${before.fullmoveNumber}. $san"
        force -> "${before.fullmoveNumber}... $san"
        else -> san
    }

    private fun lineEnd(text: String, from: Int): Int = text.indexOf('\n', from).let { if (it < 0) text.length else it + 1 }

    private fun tagEnd(text: String, from: Int): Int {
        var i = from + 1
        var quoted = false
        while (i < text.length) {
            val c = text[i]
            if (quoted && c == '\\') { i += 2; continue }
            if (c == '"') quoted = !quoted
            if (c == ']' && !quoted) return i
            i++
        }
        return text.length - 1
    }

    private fun parseTag(body: String): Pair<String, String>? {
        val trimmed = body.trim()
        val space = trimmed.indexOfFirst { it.isWhitespace() }
        if (space <= 0) return null
        val key = trimmed.substring(0, space)
        val rest = trimmed.substring(space).trim()
        if (!rest.startsWith('"') || !rest.endsWith('"') || rest.length < 2) return null
        val value = rest.substring(1, rest.length - 1).replace("\\\"", "\"").replace("\\\\", "\\")
        return key to value
    }

    private val SEVEN_TAG_ROSTER = listOf(
        "Event" to "?", "Site" to "?", "Date" to "????.??.??", "Round" to "-",
        "White" to "?", "Black" to "?", "Result" to "*",
    )

    private fun describe(headers: Map<String, String>): String =
        listOfNotNull(headers["White"], headers["Black"]).joinToString(" - ").ifEmpty { "a game" }
}
