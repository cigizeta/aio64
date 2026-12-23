package io.github.cigizeta.aio64.review

import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.engine.EngineException
import io.github.cigizeta.aio64.engine.Wdl

/**
 * How hard a review looks: nodes per position in pass 1 ([n1], every
 * position) and pass 2 ([n2], the moves whose class is at stake).
 * Standard doubles Fast; Deep is one and a half times Standard (developer,
 * 2026-12-23). Working values, like ReviewRules'.
 */
enum class ReviewLevel(val key: String, val title: String, val n1: Long, val n2: Long) {
    FAST("fast", "Fast", 500_000, 1_000_000),
    STANDARD("standard", "Standard", 1_000_000, 2_000_000),
    DEEP("deep", "Deep", 1_500_000, 3_000_000),
    ;

    companion object {
        fun of(key: String): ReviewLevel? = entries.firstOrNull { it.key == key }
    }
}

/** A finished game's saved review: its level, when, and one class code per
 * ply (see [classify]). */
data class StoredReview(val level: ReviewLevel, val reviewedAt: Long, val classes: String)

/** Searches done so far in [pass], of those it plans: pass 1 every position,
 * pass 2 the deeper ones, pass 3 the second bests. A pass with nothing to
 * search is skipped. */
data class ReviewProgress(val pass: Int, val done: Int, val planned: Int)

/**
 * Reviews one main line: [start] and its [moves] (UCI). Returns one class
 * code per ply (see [classify]), or null when cancelled through [engine].
 * Blocking: call off the UI thread. Fails with an EngineException when the
 * engine stops answering or sends no WDL.
 *
 * Pass 1 searches every position at N1; pass 2 searches again, at N2, the
 * positions around each move whose class is at stake; then, where the
 * played move is the best, a search without it gives the second best.
 */
fun review(
    start: Position,
    moves: List<String>,
    level: ReviewLevel,
    engine: ReviewEngine,
    onProgress: (ReviewProgress) -> Unit = {},
): String? {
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

    val wdl = arrayOfNulls<Wdl>(plies + 1)
    val pv = Array(plies + 1) { emptyList<String>() }
    val forced = BooleanArray(plies) { positions[it].legalMoves.size == 1 }
    var pass = 0
    var done = 0
    var planned = 0

    fun startPass(size: Int) {
        pass++
        done = 0
        planned = size
        if (size > 0) onProgress(ReviewProgress(pass, 0, planned))
    }

    /** A position that needs no search: the game is over there. */
    fun terminal(k: Int): Wdl? {
        val p = positions[k]
        if (p.legalMoves.isNotEmpty()) return null
        return if (p.inCheck) Wdl.LOST else Wdl.DRAWN
    }

    /** Searches position [k]; false when cancelled. */
    fun search(k: Int, nodes: Long): Boolean {
        val line = engine.search(positions[k].fen, nodes) ?: return false
        wdl[k] = line.wdl ?: throw EngineException("Stockfish sent no win/draw/loss figures.")
        pv[k] = line.pv
        onProgress(ReviewProgress(pass, ++done, planned))
        return true
    }

    // A forced move's position is not searched: it is worth what the
    // position after its one move is worth, seen from the other side.
    fun fillForced() {
        for (k in plies - 1 downTo 0) {
            if (forced[k]) {
                wdl[k] = wdl[k + 1]?.flip()
                pv[k] = listOf(positions[k].legalMoves.single().uci) + pv[k + 1]
            }
        }
    }

    // Pass 1.
    val toSearch = (0..last).filter { k -> terminal(k) == null && !(k < plies && forced[k]) }
    for (k in 0..last) terminal(k)?.let { wdl[k] = it }
    startPass(toSearch.size)
    for (k in toSearch) if (!search(k, level.n1)) return null
    fillForced()

    fun playedBest(i: Int) = pv[i].firstOrNull() == played[i]
    fun sacrifice(i: Int) = isSacrifice(positions[i], played[i], pv[i + 1])
    fun provisional() = ReviewInput(
        positions = wdl.map { it ?: Wdl.DRAWN },
        playedBest = List(plies) { playedBest(it) },
        forced = forced.toList(),
        second = List(plies) { null },
        sacrifice = List(plies) { sacrifice(it) },
    )

    // Pass 2: the moves whose class is at stake. A clear mistake far past
    // its cutoff stays as it is; a decisive position is settled.
    val first = provisional()
    val flagged = (0 until plies).filter { i ->
        if (forced[i]) return@filter false
        val previous = if (i >= 1) classOf(first, i - 1) else null
        ReviewRules.nearCutoff(first.loss(i)) || first.playedBest[i] || first.sacrifice[i] ||
            previous == MoveClass.MISTAKE || previous == MoveClass.BLUNDER
    }
    val again = flagged.flatMap { listOf(it, it + 1) }.distinct().sorted().filter { k ->
        k in toSearch && !ReviewRules.isDecisive(wdl[k]!!)
    }
    startPass(again.size)
    for (k in again) if (!search(k, level.n2)) return null
    fillForced()

    // The second best, where the played move is the best: the same
    // position searched without that move.
    val second = arrayOfNulls<Wdl>(plies)
    val needSecond = (0 until plies).filter { i ->
        !forced[i] && playedBest(i) && positions[i].legalMoves.size > 1 && !ReviewRules.isDecisive(wdl[i]!!)
    }
    startPass(needSecond.size)
    for (i in needSecond) {
        val others = positions[i].legalMoves.map { it.uci }.filter { it != played[i] }
        val line = engine.search(positions[i].fen, level.n2, others) ?: return null
        second[i] = line.wdl ?: throw EngineException("Stockfish sent no win/draw/loss figures.")
        onProgress(ReviewProgress(pass, ++done, planned))
    }

    return classify(
        ReviewInput(
            positions = wdl.map { it ?: Wdl.DRAWN },
            playedBest = List(plies) { playedBest(it) },
            forced = forced.toList(),
            second = second.toList(),
            sacrifice = List(plies) { sacrifice(it) },
        ),
    )
}
