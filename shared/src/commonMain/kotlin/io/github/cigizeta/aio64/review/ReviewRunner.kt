package io.github.cigizeta.aio64.review

import io.github.cigizeta.aio64.chess.Position

/**
 * How hard a review looks, one level only (developer, 2026-12-23: reviews
 * run in the background, so they can afford it): pass 1 on every position,
 * pass 2 on the few moves whose symbol is at stake. A depth alone ends a
 * search, no node budget (developer, 2026-12-25): every position gets the
 * same, and no search is cut in the middle of a depth, its work lost. Pass
 * 2's depth is above pass 1's: at the same depth, searching again would add
 * nothing.
 */
object ReviewDepths {
    const val PASS1 = 16
    const val PASS2 = 20
}

/** What a review finds: one class code per ply (see [classify]), and every
 * ply's loss (see [lossesOf]). */
data class ReviewResult(val classes: String, val losses: String)

/** A finished game's saved review: when, one class code per ply (see
 * [classify]), the [ReviewRules.VERSION] it was made with, and every ply's
 * loss (see [lossesOf]), null in a review made before they were kept. */
data class StoredReview(
    val reviewedAt: Long,
    val classes: String,
    val rules: Int = ReviewRules.VERSION,
    val losses: String? = null,
)

/** The terminations (GameRecord's) that make the final position a draw,
 * whatever the engine thinks of it. Not an agreement: no rule ended the game.
 * Stalemate shows on the board. */
val DRAWN_BY_RULE = setOf("repetition", "fifty-move", "insufficient")

/** Positions done so far in [pass], of those it plans: pass 1 all of them,
 * pass 2 the ones at stake. A pass with nothing to search is skipped. */
data class ReviewProgress(val pass: Int, val done: Int, val planned: Int) {
    /** How much of the game's review is done, 0 to 100: half for each pass
     * (developer, 2026-12-25), since only pass 1's end tells how long pass 2
     * is. It never goes back. */
    val percent: Int get() = (pass - 1) * 50 + if (planned == 0) 0 else 50 * done / planned
}

/**
 * Reviews one main line: [start] and its [moves] (UCI). Returns null when
 * cancelled through [engine] or when the engine's process ended. Blocking:
 * call off the UI thread. Fails with an EngineException when the engine gives
 * no result.
 *
 * [drawnByRule]: the last move ended the game in a draw (see
 * [DRAWN_BY_RULE]). The engine, given one position at a time, cannot know of
 * a repetition: the final position is then worth an even game, and the last
 * move is judged by what it lost even if it is the engine's first choice.
 *
 * Pass 1 searches every position; pass 2 searches again, deeper, the
 * positions around each move whose symbol is at stake and, where a best move
 * may be great or brilliant, searches its position once more without it, for
 * the second best. Whether a move is best, excellent or good, none of which
 * shows a symbol, is left to pass 1.
 */
fun review(
    start: Position,
    moves: List<String>,
    engine: ReviewEngine,
    drawnByRule: Boolean = false,
    onProgress: (ReviewProgress) -> Unit = {},
): ReviewResult? {
    // Every position of the line, and the moves in our own UCI spelling
    // (castling as the king's two-square step, as Stockfish writes it).
    val positions = ArrayList<Position>(moves.size + 1).apply { add(start) }
    val played = ArrayList<String>(moves.size)
    for (uci in moves) {
        val p = positions.last()
        val move = p.moveFromUci(uci) ?: break
        played += move.uci
        positions += p.play(move)
    }
    val plies = played.size
    val last = plies // index of the final position
    // Not when a move could not be read: the game's end is not on the line.
    val drawn = drawnByRule && plies == moves.size

    val worth = arrayOfNulls<Worth>(plies + 1)
    val pv = Array(plies + 1) { emptyList<String>() }
    val second = arrayOfNulls<Worth>(plies)
    val forced = BooleanArray(plies) { positions[it].legalMoves.size == 1 }

    /** A position that needs no search: the game is over there. */
    fun terminal(k: Int): Worth? {
        if (drawn && k == last) return Worth.EVEN
        val p = positions[k]
        if (p.legalMoves.isNotEmpty()) return null
        return if (p.inCheck) Worth.LOST else Worth.EVEN
    }

    /** Searches position [k]; false when cancelled. */
    fun search(k: Int, depth: Int): Boolean {
        val line = engine.search(positions[k].fen, depth) ?: return false
        worth[k] = Worth.of(line)
        pv[k] = line.pv
        return true
    }

    // A forced move's position is not searched: it is worth what the
    // position after its one move is worth, seen from the other side.
    fun fillForced() {
        for (k in plies - 1 downTo 0) {
            if (forced[k]) {
                worth[k] = worth[k + 1]?.flip()
                pv[k] = listOf(positions[k].legalMoves.single().uci) + pv[k + 1]
            }
        }
    }

    fun playedBest(i: Int) = pv[i].firstOrNull() == played[i] && !(drawn && i == last - 1)

    /** Whether the opponent's last move, before ply [i], let the outcome
     * shift the mover's way: only then can ply [i] be great, or a miss. */
    fun chance(i: Int): Boolean = i >= 1 && worth[i]!!.band > worth[i - 1]!!.flip().band

    /** The second best at position [k], where the played move is the best:
     * the same position searched without that move. False when cancelled. */
    fun searchSecond(k: Int): Boolean {
        val others = positions[k].legalMoves.map { it.uci }.filter { it != played[k] }
        val line = engine.search(positions[k].fen, ReviewDepths.PASS2, others) ?: return false
        second[k] = Worth.of(line)
        return true
    }

    /** Runs [step] on each of [targets], as pass [number]; false when
     * cancelled. */
    fun pass(number: Int, targets: List<Int>, step: (Int) -> Boolean): Boolean {
        if (targets.isEmpty()) return true
        onProgress(ReviewProgress(number, 0, targets.size))
        targets.forEachIndexed { index, k ->
            if (!step(k)) return false
            onProgress(ReviewProgress(number, index + 1, targets.size))
        }
        return true
    }

    fun input() = ReviewInput(
        positions = worth.map { it ?: Worth.EVEN },
        playedBest = List(plies) { playedBest(it) },
        forced = forced.toList(),
        second = second.toList(),
        sacrifice = List(plies) { isSacrifice(positions[it], played[it], pv[it + 1]) },
    )

    val toSearch = (0..last).filter { k -> terminal(k) == null && !(k < plies && forced[k]) }
    for (k in 0..last) terminal(k)?.let { worth[k] = it }
    if (!pass(1, toSearch) { k -> search(k, ReviewDepths.PASS1) }) return null
    fillForced()

    // Pass 2: the moves whose symbol is at stake, a few in most games. An
    // error far past its cutoff stays as it is; a decisive position is
    // settled.
    val first = input()
    val flagged = (0 until plies).filter { i ->
        val loss = first.loss(i)
        !forced[i] && (
            // ?!, ? or ??, or none.
            ReviewRules.nearCutoff(loss) ||
                // Brilliant: a sacrifice that is best, or nearly.
                (first.sacrifice[i] && loss < ReviewRules.EXCELLENT + ReviewRules.MARGIN) ||
                // Great, or a miss. Not after every error: one that leaves
                // the outcome as it was makes neither possible.
                chance(i)
            )
    }
    val again = flagged.flatMap { listOf(it, it + 1) }.distinct().sorted().filter { k ->
        k in toSearch && !ReviewRules.isDecisive(worth[k]!!)
    }
    // The second best tells only a great or a brilliant move from a best one.
    fun needsSecond(k: Int) = k < last && playedBest(k) && !ReviewRules.isDecisive(worth[k]!!) &&
        (chance(k) || isSacrifice(positions[k], played[k], pv[k + 1]))
    val finished = pass(2, again) { k ->
        search(k, ReviewDepths.PASS2) && (!needsSecond(k) || searchSecond(k))
    }
    if (!finished) return null
    fillForced()

    val final = input()
    return ReviewResult(classify(final), lossesOf(final))
}
