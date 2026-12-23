package io.github.cigizeta.aio64.review

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.PieceType
import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.engine.Wdl

/** The outcome, from W and L alone (D is left out on purpose): an even
 * chance or more to win, or to lose, or neither. 50% to win is what
 * Stockfish calls +1.00. */
val Wdl.band: Band get() = when {
    w >= ReviewRules.BAND_PER_MILLE -> Band.WINNING
    l >= ReviewRules.BAND_PER_MILLE -> Band.LOSING
    else -> Band.BALANCED
}

/** Worse to better, so bands compare with < and >. */
enum class Band { LOSING, BALANCED, WINNING }

/**
 * A move's class, with its one-character code in the database (`reviews`'
 * `classes`, one character per ply) and the symbol shown after the move;
 * best, excellent and good show none.
 */
enum class MoveClass(val code: Char, val symbol: String?) {
    BRILLIANT('B', "!!"),
    GREAT('G', "!"),
    BEST('b', null),
    EXCELLENT('e', null),
    GOOD('g', null),
    INACCURACY('i', "?!"),
    MISTAKE('m', "?"),
    BLUNDER('x', "??"),

    /** The opponent erred and the move let it go. The symbol is our own:
     * PGN has none for it, and Copy PGN strips annotations anyway. */
    MISS('s', "*"),
    ;

    companion object {
        /** The code of a forced move (one legal move): no class. */
        const val FORCED = '-'

        fun of(code: Char): MoveClass? = entries.firstOrNull { it.code == code }
    }
}

/**
 * Every constant of game review in one place. All are working values, to
 * be adjusted by dog-fooding: the cutoffs start from Lichess's (0.1, 0.2
 * and 0.3 of its winning chances on -1..1, that is 5, 10 and 15 points),
 * applied here to Stockfish's own WDL.
 */
object ReviewRules {
    // Loss cutoffs, in expected-score points (0 to 100).
    const val EXCELLENT = 2.0
    const val GOOD = 5.0
    const val INACCURACY = 10.0
    const val MISTAKE = 15.0
    // From here on a blunder: anything at or above MISTAKE.

    private val CUTOFFS = listOf(EXCELLENT, GOOD, INACCURACY, MISTAKE)

    /** A move whose provisional loss is this close to a cutoff is searched
     * again in pass 2. */
    const val MARGIN = 2.0

    /** W (or L) at least this, per mille, is a winning (or losing) band. */
    const val BAND_PER_MILLE = 500

    /** An expected score beyond these settles a position: more nodes would
     * not change its class. */
    const val DECISIVE_HIGH = 99.0
    const val DECISIVE_LOW = 1.0

    /** A sacrifice: along the best line after the move, for this many
     * plies, the mover ends at least [SACRIFICE_PAWNS] behind in material
     * against the position before the move. */
    const val SACRIFICE_PLIES = 6
    const val SACRIFICE_PAWNS = 3

    fun nearCutoff(loss: Double): Boolean = CUTOFFS.any { kotlin.math.abs(loss - it) <= MARGIN }

    fun isDecisive(wdl: Wdl): Boolean = wdl.expected > DECISIVE_HIGH || wdl.expected < DECISIVE_LOW
}

/**
 * What the engine found for one game's main line. Positions are counted
 * from 0 (before the first move) to `moves`; ply i is the move from
 * position i to position i + 1, made by position i's side to move.
 */
class ReviewInput(
    /** Every position's best play, from its own side to move's point of view. */
    val positions: List<Wdl>,
    /** Per ply: whether the played move is the engine's first choice. */
    val playedBest: List<Boolean>,
    /** Per ply: whether the position had one legal move. */
    val forced: List<Boolean>,
    /** Per ply: the second best (the best move excluded), from the mover's
     * point of view, where it was searched. */
    val second: List<Wdl?>,
    /** Per ply: whether the played move is a sacrifice (see [isSacrifice]). */
    val sacrifice: List<Boolean>,
) {
    val plies: Int get() = positions.size - 1

    init {
        require(positions.isNotEmpty())
        require(listOf(playedBest, forced, second, sacrifice).all { it.size == plies })
    }

    /** The mover's chances after ply [i], from the mover's point of view. */
    fun after(i: Int): Wdl = positions[i + 1].flip()

    /** How much ply [i] gave away against the best move, in expected-score
     * points, never below zero; zero for the best move itself. */
    fun loss(i: Int): Double =
        if (playedBest[i]) 0.0 else (positions[i].expected - after(i).expected).coerceAtLeast(0.0)
}

/** The class of every ply, as the database stores them: one code per ply. */
fun classify(input: ReviewInput): String = buildString {
    for (i in 0 until input.plies) append(classOf(input, i)?.code ?: MoveClass.FORCED)
}

/** Ply [i]'s class, or null for a forced move. */
fun classOf(input: ReviewInput, i: Int): MoveClass? {
    if (input.forced[i]) return null
    val loss = input.loss(i)
    val after = input.after(i).band
    // The mover's band two plies before, before the opponent's last move.
    val before = if (i >= 1) input.positions[i - 1].flip().band else null

    // Brilliant, on its own (not a kind of great): best or nearly; a real
    // sacrifice; not losing after it; and not winning anyway without it.
    val alternative = if (input.playedBest[i]) input.second[i] else input.positions[i]
    if (loss < ReviewRules.EXCELLENT && input.sacrifice[i] && after != Band.LOSING &&
        alternative != null && alternative.band != Band.WINNING
    ) {
        return MoveClass.BRILLIANT
    }
    if (before != null) {
        // Great: the opponent erred, and this is the only move that makes it
        // count. A best move cannot change the outcome against the position
        // just before it, so the comparison is with two plies before: an
        // even recapture changes nothing there, and is no great move.
        val second = input.second[i]
        if (input.playedBest[i] && after > before && second != null && second.band < after) {
            return MoveClass.GREAT
        }
        // Miss, great's mirror: the opponent erred, and the move let it go.
        if (!input.playedBest[i] && input.positions[i].band > before && after <= before) {
            return MoveClass.MISS
        }
    }
    return when {
        input.playedBest[i] -> MoveClass.BEST
        loss < ReviewRules.EXCELLENT -> MoveClass.EXCELLENT
        loss < ReviewRules.GOOD -> MoveClass.GOOD
        loss < ReviewRules.INACCURACY -> MoveClass.INACCURACY
        loss < ReviewRules.MISTAKE -> MoveClass.MISTAKE
        else -> MoveClass.BLUNDER
    }
}

/** Material in pawns (1, 3, 3, 5, 9), the kings left out. */
fun material(position: Position, color: Color): Int {
    var sum = 0
    for (square in 0 until 64) {
        val piece = position[square] ?: continue
        if (piece.color != color) continue
        sum += when (piece.type) {
            PieceType.PAWN -> 1
            PieceType.KNIGHT, PieceType.BISHOP -> 3
            PieceType.ROOK -> 5
            PieceType.QUEEN -> 9
            PieceType.KING -> 0
        }
    }
    return sum
}

/**
 * Whether [move] (UCI) from [before] is a sacrifice: after it and the best
 * line [pv] that follows, up to [ReviewRules.SACRIFICE_PLIES] plies, the
 * mover ends at least [ReviewRules.SACRIFICE_PAWNS] behind in material
 * against [before]. Material given and taken straight back is no sacrifice.
 */
fun isSacrifice(before: Position, move: String, pv: List<String>): Boolean {
    val mover = before.sideToMove
    fun balance(p: Position) = material(p, mover) - material(p, mover.opposite)
    val start = balance(before)
    var p = before.play(before.moveFromUci(move) ?: return false)
    for (uci in pv.take(ReviewRules.SACRIFICE_PLIES)) {
        p = p.play(p.moveFromUci(uci) ?: break)
    }
    return balance(p) <= start - ReviewRules.SACRIFICE_PAWNS
}
