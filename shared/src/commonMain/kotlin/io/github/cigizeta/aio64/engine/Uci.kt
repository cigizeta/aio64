package io.github.cigizeta.aio64.engine

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.Position
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

/** One `info` line with a principal variation. Scores are as UCI sends
 * them: from the side to move's point of view. */
data class InfoLine(
    val multipv: Int,
    val depth: Int,
    val cp: Int?,
    val mate: Int?,
    val pv: List<String>,
)

/** The best analysis known for a position: its depth and lines by rank. */
data class EngineResult(val depth: Int, val lines: List<InfoLine>)

/** Something that analyzes positions and reports through a callback given
 * at construction. */
interface Analyzer {
    /** The name the engine reports, e.g. "Stockfish 19". */
    val name: String

    /** False once the engine's process has ended, by itself or closed: it
     * answers nothing any more. */
    val alive: Boolean get() = true

    /** The last lines the engine wrote, oldest first: what it was doing when
     * something went wrong. */
    val lastLines: List<String> get() = emptyList()

    /** Analyzes [fen] until told otherwise, or until the depth limit; the
     * same FEN again (searching or finished) is a no-op. */
    fun analyze(fen: String)

    /** [analyze], but where the user set no depth limit, no deeper than
     * [infiniteDepth]. */
    fun analyze(fen: String, infiniteDepth: Int) = analyze(fen)
    fun stop()
    fun close()

    /** Freezes the engine where it is, its search included, to be continued
     * by [thaw]; false when not possible here (then nothing changed). */
    fun freeze(): Boolean = false

    /** Continues after [freeze]; nothing otherwise. */
    fun thaw() {}

    /** A game review's engine on this same process (one Stockfish at a
     * time), or null when this engine cannot review (the fake one). */
    fun reviewEngine(): io.github.cigizeta.aio64.review.ReviewEngine? = null
}

class EngineException(message: String) : Exception(message)

/**
 * Starts the app's engine: the one platform-specific piece of engine code.
 * Windows starts the bundled stockfish.exe; Android will start the
 * Stockfish shipped as a native library. Blocking: call off the UI thread.
 */
fun interface EngineLauncher {
    /** Starts the engine with [options], or fails with an [EngineException]
     * carrying a plain message. */
    fun start(
        options: io.github.cigizeta.aio64.settings.EngineOptions,
        onLines: (fen: String, lines: List<InfoLine>) -> Unit,
    ): Analyzer
}

object Uci {
    /** The `go` command: to a fixed depth, or until stopped when null; among
     * [searchmoves] only, if any. */
    fun goCommand(depth: Int?, searchmoves: List<String>? = null): String {
        val limit = if (depth == null) "infinite" else "depth $depth"
        // `searchmoves` takes every word after it, so it comes last.
        val restrict = if (searchmoves.isNullOrEmpty()) "" else " searchmoves ${searchmoves.joinToString(" ")}"
        return "go $limit$restrict"
    }

    /** The `info` line's PV data, or null for lines without a usable PV,
     * bound scores (lowerbound/upperbound), or `info string`. */
    fun parseInfo(line: String): InfoLine? {
        if (!line.startsWith("info ")) return null
        val t = line.split(' ').filter { it.isNotEmpty() }
        var depth: Int? = null
        var multipv = 1
        var cp: Int? = null
        var mate: Int? = null
        var pv: List<String>? = null
        var i = 1
        while (i < t.size) {
            when (t[i]) {
                "string" -> return null
                "depth" -> { depth = t.getOrNull(i + 1)?.toIntOrNull(); i += 2 }
                "multipv" -> { multipv = t.getOrNull(i + 1)?.toIntOrNull() ?: 1; i += 2 }
                "score" -> {
                    when (t.getOrNull(i + 1)) {
                        "cp" -> cp = t.getOrNull(i + 2)?.toIntOrNull()
                        "mate" -> mate = t.getOrNull(i + 2)?.toIntOrNull()
                    }
                    i += 3
                    if (t.getOrNull(i) == "lowerbound" || t.getOrNull(i) == "upperbound") return null
                }
                "pv" -> { pv = t.subList(i + 1, t.size); i = t.size }
                else -> i++
            }
        }
        if (depth == null || pv.isNullOrEmpty() || (cp == null && mate == null)) return null
        return InfoLine(multipv, depth, cp, mate, pv)
    }

    /** The score from White's point of view: "+0.42", "-1.30", "0.00",
     * "#3" (White mates in 3), "#-2" (Black mates in 2). */
    fun whiteScore(line: InfoLine, sideToMove: Color): String {
        val sign = if (sideToMove == Color.WHITE) 1 else -1
        line.mate?.let { m -> return "#${m * sign}" }
        val cp = (line.cp ?: 0) * sign
        val text = "${abs(cp) / 100}.${(abs(cp) % 100).toString().padStart(2, '0')}"
        return when {
            cp > 0 -> "+$text"
            cp < 0 -> "-$text"
            else -> text
        }
    }

    /** True when [line] is at least equal for White: centipawns >= 0, or
     * White mates. Mate 0 means the side to move is mated, so the other
     * side is ahead. */
    fun whiteAhead(line: InfoLine, sideToMove: Color): Boolean {
        val sign = if (sideToMove == Color.WHITE) 1 else -1
        line.mate?.let { m ->
            return if (m == 0) sideToMove == Color.BLACK else m * sign > 0
        }
        return (line.cp ?: 0) * sign >= 0
    }

    /** Elo's scale in base e: 1 / (1 + 10^(-cp / 400)) = 1 / (1 + e^(-cp / S)),
     * so +400 cp scores like a 400-point rating gap (odds of 10 to 1). */
    val ELO_SCALE_CP = 400.0 / ln(10.0)

    /** The expected score, 0 to 1, of the side [cp] centipawns ahead: Elo's
     * formula with the centipawns as the rating difference. The evaluation
     * bar and the game review share it. Not Stockfish's own win/draw/loss
     * figures: too steep (developer, 2026-12-25). */
    fun expectedScore(cp: Int): Double = 1.0 / (1.0 + exp(-cp / ELO_SCALE_CP))

    /** White's expected score for [line], 0 to 1 (see [expectedScore]). A
     * mate is 1 or 0. */
    fun whiteExpected(line: InfoLine, sideToMove: Color): Double {
        if (line.mate != null) return if (whiteAhead(line, sideToMove)) 1.0 else 0.0
        val sign = if (sideToMove == Color.WHITE) 1 else -1
        return expectedScore((line.cp ?: 0) * sign)
    }

    /** The PV in numbered SAN from [position] ("12... Nf6 13. Bd3"), at most
     * [maxPlies] moves; stops early at a move our rules reject. */
    fun pvSan(position: Position, pv: List<String>, maxPlies: Int = Int.MAX_VALUE): String {
        val out = mutableListOf<String>()
        var p = position
        for ((index, uci) in pv.take(maxPlies).withIndex()) {
            val move = p.moveFromUci(uci) ?: break
            val san = p.san(move)
            out += when {
                p.sideToMove == Color.WHITE -> "${p.fullmoveNumber}. $san"
                index == 0 -> "${p.fullmoveNumber}... $san"
                else -> san
            }
            p = p.play(move)
        }
        return out.joinToString(" ")
    }
}
