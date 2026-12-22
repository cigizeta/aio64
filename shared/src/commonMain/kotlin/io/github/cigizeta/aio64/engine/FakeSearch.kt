package io.github.cigizeta.aio64.engine

import io.github.cigizeta.aio64.chess.Move
import io.github.cigizeta.aio64.chess.PieceType
import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.chess.Status
import kotlin.random.Random

/**
 * The fake engine's search on one position: no search at all, but output
 * shaped like an engine's, that changes as the depth rises (the emulator
 * cannot run the ARM Stockfish; its screens are tried with this).
 *
 * [lines] candidate moves, picked pseudo-randomly from the position (the
 * same position, the same candidates). Each [step] gives every candidate
 * one more random playout of [PLAYOUT_PLIES]; a candidate's score is its
 * playouts' average reward, its line itself plus its best playout so far.
 * The reward: material only, from the root's side to move, or a mate or a
 * stalemate where a playout ends in one (developer, 2026-12-22). A
 * candidate that mates at once is mate in 1.
 */
class FakeSearch(private val root: Position, lines: Int) {
    private val seed = root.zobrist

    private class Candidate(val move: Move, val matesAtOnce: Boolean) {
        var total = 0L
        var count = 0
        var best: List<Move> = emptyList()
        var bestReward = Long.MIN_VALUE
        val score: Long get() = if (count == 0) 0 else total / count
    }

    private val candidates: List<Candidate> = root.legalMoves
        .shuffled(Random(seed))
        .take(lines.coerceAtLeast(1))
        .map { Candidate(it, root.play(it).status == Status.CHECKMATE) }

    /** One more playout for every candidate, then the lines at [depth],
     * best first. Empty when the position has no legal move. */
    fun step(depth: Int): List<InfoLine> {
        val random = Random(seed xor (depth.toLong() * 0x9E3779B97F4A7C15uL.toLong()))
        for (c in candidates) {
            if (c.matesAtOnce) continue
            val playout = mutableListOf<Move>()
            var p = root.play(c.move)
            repeat(PLAYOUT_PLIES) {
                val moves = p.legalMoves
                if (moves.isEmpty()) return@repeat
                val move = moves[random.nextInt(moves.size)]
                playout += move
                p = p.play(move)
            }
            val reward = reward(p)
            c.total += reward
            c.count++
            if (reward > c.bestReward) {
                c.bestReward = reward
                c.best = playout
            }
        }
        val ranked = candidates.sortedWith(
            compareByDescending<Candidate> { it.matesAtOnce }.thenByDescending { it.score },
        )
        return ranked.mapIndexed { i, c ->
            InfoLine(
                multipv = i + 1,
                depth = depth,
                cp = if (c.matesAtOnce) null else c.score.toInt(),
                mate = if (c.matesAtOnce) 1 else null,
                pv = listOf(c.move.uci) + c.best.map { it.uci },
            )
        }
    }

    /** [end]'s worth to the root's side to move, in centipawns. */
    private fun reward(end: Position): Long {
        if (end.legalMoves.isEmpty()) {
            if (!end.inCheck) return 0
            // The side to move there is mated.
            return if (end.sideToMove == root.sideToMove) -MATE_CP else MATE_CP
        }
        var balance = 0L
        for (square in 0 until 64) {
            val piece = end[square] ?: continue
            val value = VALUES[piece.type] ?: 0
            balance += if (piece.color == root.sideToMove) value else -value
        }
        return balance
    }

    companion object {
        const val PLAYOUT_PLIES = 4
        const val MATE_CP = 2000L
        private val VALUES = mapOf(
            PieceType.PAWN to 100L,
            PieceType.KNIGHT to 300L,
            PieceType.BISHOP to 300L,
            PieceType.ROOK to 500L,
            PieceType.QUEEN to 900L,
        )
    }
}
