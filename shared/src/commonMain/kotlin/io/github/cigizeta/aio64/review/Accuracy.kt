package io.github.cigizeta.aio64.review

/**
 * A stand-in for accuracy, until the real one is designed (developer,
 * 2026-12-23: two numbers on a reviewed game's row): for each side, the
 * share of its classified moves that are good or better, times 100.
 * Forced moves are not classified, so they do not count. Null for a side
 * with no classified move. Returns White's, then Black's.
 */
fun dummyAccuracy(classes: String, whiteFirst: Boolean = true): Pair<Double?, Double?> {
    val good = IntArray(2)
    val all = IntArray(2)
    classes.forEachIndexed { i, code ->
        val c = MoveClass.of(code) ?: return@forEachIndexed
        val side = if ((i % 2 == 0) == whiteFirst) 0 else 1
        all[side]++
        if (c in GOOD_OR_BETTER) good[side]++
    }
    fun share(side: Int) = if (all[side] == 0) null else 100.0 * good[side] / all[side]
    return share(0) to share(1)
}

private val GOOD_OR_BETTER = setOf(MoveClass.BRILLIANT, MoveClass.GREAT, MoveClass.BEST, MoveClass.EXCELLENT, MoveClass.GOOD)
