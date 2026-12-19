package io.github.cigizeta.aio64.explain

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.Node
import io.github.cigizeta.aio64.chess.START_FEN
import io.github.cigizeta.aio64.chess.Status
import io.github.cigizeta.aio64.engine.EngineResult
import io.github.cigizeta.aio64.engine.Uci
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class ExplainException(message: String) : Exception(message)

/** Something that answers one prompt, streaming the text. */
interface Explainer {
    val model: String

    /** Streams the answer through [onDelta] and, for reasoning models that
     * send it in a separate field, the reasoning through [onReasoning];
     * returns the finish reason ("stop", "length", ...) or null. Fails with
     * [ExplainException]. */
    suspend fun stream(
        system: String,
        user: String,
        onReasoning: (String) -> Unit,
        onDelta: (String) -> Unit,
    ): String?
}

object Explain {
    /** Explain waits for the engine to reach this depth. */
    const val MIN_DEPTH = 20

    const val SYSTEM_PROMPT =
        "You are a chess coach. Explain the position in plain English for a club player: the plans, " +
            "the threats, and why the engine's best move is best. Ground every claim in the engine lines " +
            "given; never invent variations or evaluations. Be concise."

    /** The move that led to [node], e.g. "12... Nf6"; null at the start. */
    fun move(node: Node): String? = node.parent?.let { parent ->
        val before = parent.position
        val number = if (before.sideToMove == Color.WHITE) "${before.fullmoveNumber}." else "${before.fullmoveNumber}..."
        "$number ${node.san}"
    }

    /**
     * The user message:
     * ```
     * Explain this position (after <move>).
     * Start: <fen>
     * Moves: 1. e4 e5 2. Nf3 ...
     * FEN: <fen>
     * <engine>, depth <n>
     * 1) +0.42  1. e4 e5 2. Nf3 ...
     * ```
     * The moves are those that led to [node], none after it; none at the
     * first position. Start only when the first position is not the usual.
     * When the game is over, the outcome replaces the engine block. Never
     * the board's name: for a played game it is the two players, and the
     * question may go to a server on the internet.
     */
    fun message(node: Node, engineName: String, result: EngineResult?): String {
        val position = node.position
        val head = "Explain this position (${move(node)?.let { "after $it" } ?: "the starting position"})."
        val engine = when (position.status) {
            Status.CHECKMATE -> if (position.sideToMove == Color.WHITE) "Checkmate: Black wins." else "Checkmate: White wins."
            Status.STALEMATE -> "Stalemate: draw."
            else -> buildString {
                val r = result ?: return@buildString
                append("$engineName, depth ${r.depth}")
                r.lines.sortedBy { it.multipv }.forEach { line ->
                    append('\n')
                    append("${line.multipv}) ${Uci.whiteScore(line, position.sideToMove)}  ${Uci.pvSan(position, line.pv, maxPlies = 20)}")
                }
            }
        }
        return listOf(head, history(node), "FEN: ${position.fen}", engine).filter { it.isNotEmpty() }.joinToString("\n")
    }

    /** The whole question as one text, for another app: the instructions,
     * then the [message]. */
    fun question(node: Node, engineName: String, result: EngineResult?): String =
        "$SYSTEM_PROMPT\n\n${message(node, engineName, result)}"

    /** The "Start:" and "Moves:" lines of [message]; empty without moves. */
    private fun history(node: Node): String {
        val path = node.path()
        val start = path.firstOrNull()?.parent?.position?.fen ?: return ""
        val moves = path.withIndex().joinToString(" ") { (index, n) ->
            // Black's moves have no number of their own, but for the first.
            val blackMoved = n.position.sideToMove == Color.WHITE
            if (blackMoved && index > 0) n.san.orEmpty() else move(n).orEmpty()
        }
        return (if (start == START_FEN) "" else "Start: $start\n") + "Moves: $moves"
    }

    /** Hides a leading <think>...</think> block (reasoning models); while
     * it is still open, nothing is shown yet. */
    fun stripThink(text: String): String = splitThink(text).second

    /** A leading <think>...</think> block split from the answer: (thinking,
     * answer). While the block is still open, all of it is thinking. */
    fun splitThink(text: String): Pair<String, String> {
        val t = text.trimStart()
        if (!t.startsWith("<think>")) return "" to text
        val end = t.indexOf("</think>")
        if (end < 0) return t.removePrefix("<think>").trimStart() to ""
        return t.substring("<think>".length, end).trim() to t.substring(end + "</think>".length).trimStart()
    }
}

/** One parsed server-sent-events line of a chat completions stream. */
sealed interface SseEvent {
    data object Done : SseEvent
    data class Delta(val text: String?, val finishReason: String?, val reasoning: String? = null) : SseEvent
}

object Sse {
    private val json = Json { ignoreUnknownKeys = true }

    /** A `data:` line's content, or null for other lines (comments, blank
     * lines, unparsable data). Reasoning comes in `reasoning_content`
     * (DeepSeek style) or `reasoning` (Ollama, OpenRouter). An error
     * object in the stream fails with [ExplainException]. */
    fun parse(line: String): SseEvent? {
        if (!line.startsWith("data:")) return null
        val data = line.removePrefix("data:").trim()
        if (data == "[DONE]") return SseEvent.Done
        val obj = runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull() ?: return null
        (obj["error"] as? JsonObject)?.let { error ->
            throw ExplainException((error["message"] as? JsonPrimitive)?.content ?: "The server reported an error.")
        }
        val choice = (obj["choices"]?.jsonArray?.firstOrNull() as? JsonObject) ?: return null
        val delta = choice["delta"] as? JsonObject
        val text = (delta?.get("content") as? JsonPrimitive)?.takeIf { it.isString }?.content
        val finish = (choice["finish_reason"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        val reasoning = listOf("reasoning_content", "reasoning")
            .firstNotNullOfOrNull { (delta?.get(it) as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
        return SseEvent.Delta(text, finish, reasoning)
    }

    /** The server's error message from a JSON error body, or the body. */
    fun serverMessage(body: String): String {
        val message = runCatching {
            val obj = json.parseToJsonElement(body).jsonObject
            val error = obj["error"]
            (error as? JsonObject)?.get("message")?.jsonPrimitive?.content ?: (error as? JsonPrimitive)?.content
        }.getOrNull()
        return (message ?: body).trim().take(300)
    }
}
