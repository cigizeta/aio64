package io.github.cigizeta.aio64.prompt

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.Node
import io.github.cigizeta.aio64.chess.START_FEN
import io.github.cigizeta.aio64.chess.Status
import io.github.cigizeta.aio64.engine.EngineResult
import io.github.cigizeta.aio64.engine.Uci

/** The question for an AI app: the user's words and the facts. */
object Prompt {
    /** The engine's lines are sent from this depth on. Asked earlier, the
     * question waits and goes by itself (developer: 20 kept, the wait no
     * longer needing a second tap). */
    const val MIN_DEPTH = 20

    /** Asked when nothing is typed. No more than this: a frontier model
     * needs the facts, not instructions. */
    const val DEFAULT = "Explain this position."

    /** [question], or [DEFAULT] if blank, about the position of [node], with
     * the facts below it. */
    fun about(question: String, node: Node, engineName: String, result: EngineResult?): String =
        question.trim().ifEmpty { DEFAULT } + "\n\n" +
            "Moves: ${pgn(node)}\n" +
            "FEN: ${node.position.fen}\n" +
            analysis(node, engineName, result)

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
}
