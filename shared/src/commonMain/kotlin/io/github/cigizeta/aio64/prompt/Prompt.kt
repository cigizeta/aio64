package io.github.cigizeta.aio64.prompt

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.Node
import io.github.cigizeta.aio64.chess.START_FEN
import io.github.cigizeta.aio64.chess.Status
import io.github.cigizeta.aio64.engine.EngineResult
import io.github.cigizeta.aio64.engine.Uci

/** What a prompt may hold in braces, filled in when it is sent. [label] is
 * how the menu calls it: nobody has to remember or type the braces. */
enum class Placeholder(val word: String, val label: String) {
    Fen("fen", "Position (FEN)"),
    Pgn("pgn", "Moves so far (PGN)"),
    Stockfish("stockfish", "Stockfish's analysis");

    val text: String get() = "{$word}"

    companion object {
        fun of(word: String): Placeholder? = entries.firstOrNull { it.word.equals(word, ignoreCase = true) }
    }
}

/** A text and where its cursor is. */
data class Edited(val text: String, val cursor: Int)

/** The question written by the user for an AI app. */
object Prompt {
    /** A prompt with Stockfish's analysis waits for this depth. */
    const val MIN_DEPTH = 20

    /** The default until the user writes another in Settings. No more than
     * this: a frontier model needs the facts, not instructions. */
    const val ORIGINAL =
        "Explain this position.\n\n" +
            "Moves: {pgn}\n" +
            "FEN: {fen}\n" +
            "{stockfish}"

    /** One word in braces; any other use of braces is plain text. */
    private val IN_BRACES = Regex("""\{(\w+)\}""")

    private fun MatchResult.placeholder() = Placeholder.of(groupValues[1])

    /** Where the placeholders stand in [prompt]. */
    fun placeholders(prompt: String): List<IntRange> =
        IN_BRACES.findAll(prompt).filter { it.placeholder() != null }.map { it.range }.toList()

    /** The words in braces that are no placeholder, braces included. */
    fun unknown(prompt: String): List<String> =
        IN_BRACES.findAll(prompt).filter { it.placeholder() == null }.map { it.value }.distinct().toList()

    fun needsEngine(prompt: String): Boolean =
        IN_BRACES.findAll(prompt).any { it.placeholder() == Placeholder.Stockfish }

    /** A typed question as a prompt: the facts it does not already hold are
     * added below it, so that a few words are enough. */
    fun about(question: String): String {
        val held = IN_BRACES.findAll(question).mapNotNull { it.placeholder() }.toSet()
        val facts = listOf(Placeholder.Pgn to "Moves: {pgn}", Placeholder.Fen to "FEN: {fen}", Placeholder.Stockfish to "{stockfish}")
            .filter { it.first !in held }
            .map { it.second }
        return if (facts.isEmpty()) question.trim() else question.trim() + "\n\n" + facts.joinToString("\n")
    }

    /** [prompt] on the position of [node], ready to send. In one pass: what
     * is filled in is not searched for placeholders. */
    fun fill(prompt: String, node: Node, engineName: String, result: EngineResult?): String =
        IN_BRACES.replace(prompt) { match ->
            when (match.placeholder()) {
                Placeholder.Fen -> node.position.fen
                Placeholder.Pgn -> pgn(node)
                Placeholder.Stockfish -> analysis(node, engineName, result)
                null -> match.value
            }
        }

    /** The moves that led to [node], a variation's too, and nothing else:
     * it goes to a service on the internet, so never the players' names.
     * The first position only when it is not the usual one. */
    private fun pgn(node: Node): String {
        val path = node.path()
        val start = path.firstOrNull()?.parent?.position?.fen ?: return "none"
        val moves = path.withIndex().joinToString(" ") { (index, n) ->
            val before = n.parent!!.position
            when {
                before.sideToMove == Color.WHITE -> "${before.fullmoveNumber}. ${n.san}"
                // Black's moves have no number of their own, but for the first.
                index == 0 -> "${before.fullmoveNumber}... ${n.san}"
                else -> n.san.orEmpty()
            }
        }
        return (if (start == START_FEN) "" else "[SetUp \"1\"]\n[FEN \"$start\"]\n\n") + moves
    }

    /** The engine's lines, or how the game ended. */
    private fun analysis(node: Node, engineName: String, result: EngineResult?): String {
        val position = node.position
        return when (position.status) {
            Status.CHECKMATE -> if (position.sideToMove == Color.WHITE) "Checkmate: Black wins." else "Checkmate: White wins."
            Status.STALEMATE -> "Stalemate: draw."
            else -> {
                val r = result ?: return ""
                val lines = r.lines.sortedBy { it.multipv }.map { line ->
                    "${line.multipv}) ${Uci.whiteScore(line, position.sideToMove)}  ${Uci.pvSan(position, line.pv, maxPlies = 20)}"
                }
                (listOf("$engineName, depth ${r.depth}") + lines).joinToString("\n")
            }
        }
    }

    /** Puts [placeholder] in place of the selection from [start] to [end]
     * (the cursor, when equal), apart from the words around it. */
    fun insert(text: String, start: Int, end: Int, placeholder: Placeholder): Edited {
        val before = text.substring(0, start)
        val after = text.substring(end)
        val gapBefore = if (before.isEmpty() || before.last().isWhitespace() || before.last() == '(') "" else " "
        val gapAfter = if (after.firstOrNull()?.let { it.isLetterOrDigit() || it == '{' } == true) " " else ""
        val head = before + gapBefore + placeholder.text
        return Edited(head + gapAfter + after, head.length)
    }

    /** When [new] is [old] after a backspace at [cursor] that broke a
     * placeholder's last brace: [old] without that placeholder, whole. Null
     * for any other edit. */
    fun backspace(old: String, cursor: Int, new: String): Edited? {
        if (cursor < 1 || new.length != old.length - 1) return null
        val broken = placeholders(old).firstOrNull { it.last == cursor - 1 } ?: return null
        if (old.removeRange(cursor - 1, cursor) != new) return null
        return Edited(old.removeRange(broken), broken.first)
    }
}
