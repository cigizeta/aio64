package io.github.cigizeta.aio64.settings

import kotlinx.serialization.Serializable

/**
 * The engine options in Settings > Engine. The stop rule is depth, as on
 * Chessable's analysis board, plus "infinite" (null); never below 20, the
 * depth Ask AI waits for (Prompt.MIN_DEPTH), so a question always goes.
 */
@Serializable
data class EngineOptions(
    /** How many best moves are shown (UCI MultiPV). */
    val lines: Int,
    /** The depth where analysis stops, or null for infinite. */
    val depth: Int?,
    val threads: Int,
    val hashMb: Int,
    /** While [depth] is infinite, the depth it had before, to return to;
     * null when unknown, and always while [depth] is a number. */
    val previousDepth: Int? = null,
) {
    /** Infinite depth on or off. Off returns to the depth there was before,
     * or to [default] when none is known. */
    fun toggleInfinite(default: Int): EngineOptions =
        if (depth != null) copy(depth = null, previousDepth = depth)
        else copy(depth = previousDepth ?: default, previousDepth = null)

    /** The same options brought into the allowed ranges, for [cores] cores
     * and a hash of at most [maxHashMb]. */
    fun normalized(cores: Int, maxHashMb: Int = HASH_MB.last()): EngineOptions = EngineOptions(
        lines = lines.coerceIn(LINES),
        depth = depth?.coerceIn(DEPTHS),
        threads = threads.coerceIn(1, cores.coerceAtLeast(1)),
        hashMb = HASH_MB.filter { it <= maxHashMb }.minBy { kotlin.math.abs(it - hashMb) },
        previousDepth = if (depth == null) previousDepth?.coerceIn(DEPTHS) else null,
    )

    companion object {
        /** At most three: the lines show above the board, one row each, and
         * a phone has room for three (developer, 2026-12-23). A saved 4 or 5
         * reads as 3 through [normalized]. */
        val LINES = 1..3
        val DEPTHS = 20..40
        val HASH_MB = listOf(16, 32, 64, 128, 256, 512, 1024)

        /** Windows defaults; the phone's are below. */
        fun desktopDefaults(cores: Int) = EngineOptions(
            lines = 3,
            depth = 30,
            threads = (cores / 2).coerceAtLeast(1),
            hashMb = 256,
        )

        /** Lighter than the desktop's (developer): a phone heats up and
         * drains its battery on long searches. One thread, whatever the
         * cores. */
        fun phoneDefaults() = EngineOptions(
            lines = 3,
            depth = 24,
            threads = 1,
            hashMb = 64,
        )
    }
}
