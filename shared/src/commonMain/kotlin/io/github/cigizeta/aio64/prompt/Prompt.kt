package io.github.cigizeta.aio64.prompt

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.Node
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
            // The moves that led here are left out (developer): the position
            // and the engine's lines are the facts, and a long game would
            // only lengthen the question. Never the players' names either:
            // it goes to a service on the internet.
            "FEN: ${node.position.fen}\n" +
            analysis(node, engineName, result)

    /** Asks for the English mistakes of [note], on the position [fen]. No
     * engine's lines, and no explanation of what proofreading is: a frontier
     * model knows (developer, 2026-12-29). It says what to answer, though:
     * asked to "proofread without rewriting", ChatGPT gave the whole note
     * back, a title put in italics; asked for the mistakes alone, it filled
     * the list with matters of style, and took them back the next time. */
    fun proofread(note: String, fen: String): String =
        "List only the definite English mistakes in this chess note, not matters of style. " +
            "If there are none, just say so. Do not repeat the note.\n\n" +
            "Position (FEN): $fen\n\n${note.trim()}"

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
