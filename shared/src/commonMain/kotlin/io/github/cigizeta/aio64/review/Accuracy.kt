package io.github.cigizeta.aio64.review

import kotlin.math.roundToInt

/**
 * The loss, in expected points (0 to 1), of a move whose accuracy is 50%: the
 * only choice in the formula, harsh on purpose, and where a move starts to
 * count as a mistake (developer, 2026-12-26). It never changes which of two
 * games is better, only how the number reads. Above 0, at most 0.5.
 */
const val HALF_LOSS = 0.1

/**
 * The accuracy, 0 to 1, of a move that gave away [loss] expected points, or
 * of a game whose moves gave away [loss] on average: the hyperbola that is 1
 * at 0, 0.5 at [halfLoss] and 0 at 1.
 */
fun accuracy(loss: Double, halfLoss: Double = HALF_LOSS): Double {
    val k = (1 - 2 * halfLoss) / halfLoss
    return (1 - loss) / (1 + k * loss)
}

/** Every ply's loss as the database stores it: in ten-thousandths of a
 * point, separated by spaces, [FORCED_LOSS] for a forced move. The losses are
 * kept, not the accuracy, so that a new [HALF_LOSS] applies to every review
 * already made. */
fun lossesOf(input: ReviewInput): String = (0 until input.plies).joinToString(" ") { i ->
    // From points out of 100 to ten-thousandths of one.
    if (input.forced[i]) FORCED_LOSS else (input.loss(i) * 100).roundToInt().toString()
}

private const val FORCED_LOSS = "-"
private const val LOSS_UNIT = 10_000.0

/**
 * White's accuracy, then Black's, 0 to 100, from a review's [losses] (see
 * [lossesOf]): that of the side's average move. The losses are averaged, not
 * the moves' accuracies: the same points lost in as many moves must give the
 * same number. Forced moves are left out: there was nothing to decide. Null
 * for a side with no other move, and for both without [losses] (a review made
 * before they were kept).
 */
fun accuracies(losses: String?, whiteFirst: Boolean = true): Pair<Double?, Double?> {
    val sum = DoubleArray(2)
    val count = IntArray(2)
    losses.orEmpty().split(' ').forEachIndexed { i, text ->
        val loss = text.toIntOrNull() ?: return@forEachIndexed
        val side = if ((i % 2 == 0) == whiteFirst) 0 else 1
        sum[side] += loss / LOSS_UNIT
        count[side]++
    }
    fun of(side: Int) = if (count[side] == 0) null else 100 * accuracy(sum[side] / count[side])
    return of(0) to of(1)
}
