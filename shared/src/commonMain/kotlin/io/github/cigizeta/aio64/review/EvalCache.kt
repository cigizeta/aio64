package io.github.cigizeta.aio64.review

import io.github.cigizeta.aio64.engine.InfoLine
import io.github.cigizeta.aio64.engine.Wdl

/**
 * The engine's result for one searched position, kept for every review:
 * its win/draw/loss figures and the first plies of its line. Blocking: the
 * review runs off the UI thread.
 */
interface EvalStore {
    /** The result for [key] searched with [moves] (empty: all moves) at
     * [nodes] or more, or null. */
    fun eval(key: String, nodes: Long, moves: String): Eval?

    fun saveEval(key: String, nodes: Long, moves: String, eval: Eval)
}

data class Eval(val wdl: Wdl, val pv: List<String>)

/** A position's key in the store: its FEN without the move number, so the
 * same position reached in two games is one row. The halfmove clock stays:
 * it matters for the fifty-move rule. */
fun evalKey(fen: String): String = fen.trim().split(' ').let { if (it.size == 6) it.dropLast(1) else it }.joinToString(" ")

/**
 * A review engine that asks [store] first and saves every new result: a
 * review stopped halfway resumes with its searches answered from the store,
 * and positions shared by several games (the openings) are searched once.
 */
class CachedEngine(private val engine: ReviewEngine, private val store: EvalStore) : ReviewEngine {
    override val name: String get() = engine.name

    override fun search(fen: String, nodes: Long, searchmoves: List<String>?): InfoLine? {
        val key = evalKey(fen)
        val moves = searchmoves.orEmpty().sorted().joinToString(" ")
        store.eval(key, nodes, moves)?.let { return InfoLine(1, 0, null, null, it.pv, it.wdl) }
        val line = engine.search(fen, nodes, searchmoves) ?: return null
        val wdl = line.wdl ?: return line
        store.saveEval(key, nodes, moves, Eval(wdl, line.pv.take(PV_PLIES)))
        return line
    }

    override fun cancel() = engine.cancel()

    override fun close() = engine.close()

    companion object {
        /** Enough of the line for the sacrifice check (6 plies), and a little
         * more. */
        const val PV_PLIES = 8
    }
}
