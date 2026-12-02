package io.github.cigizeta.aio64.settings

import kotlinx.serialization.Serializable

/**
 * The engine options in Settings > Engine. The stop rule is depth, as on
 * Chessable's analysis board, plus "infinite" (null); never below 20, the
 * depth Explain waits for, so Explain always gets its answer.
 */
@Serializable
data class EngineOptions(
    /** How many best moves are shown (UCI MultiPV). */
    val lines: Int,
    /** The depth where analysis stops, or null for infinite. */
    val depth: Int?,
    val threads: Int,
    val hashMb: Int,
) {
    /** The same options brought into the allowed ranges, for [cores] cores. */
    fun normalized(cores: Int): EngineOptions = EngineOptions(
        lines = lines.coerceIn(LINES),
        depth = depth?.coerceIn(DEPTHS),
        threads = threads.coerceIn(1, cores.coerceAtLeast(1)),
        hashMb = HASH_MB.minBy { kotlin.math.abs(it - hashMb) },
    )

    companion object {
        val LINES = 1..5
        val DEPTHS = 20..40
        val HASH_MB = listOf(16, 32, 64, 128, 256, 512, 1024)

        /** Windows defaults; the phone's (3, 22, 2, 64) come with Android. */
        fun desktopDefaults(cores: Int) = EngineOptions(
            lines = 3,
            depth = 30,
            threads = (cores / 2).coerceAtLeast(1),
            hashMb = 256,
        )

        /** Lighter than the desktop's (developer): a phone heats up and
         * drains its battery on long searches. */
        fun phoneDefaults(cores: Int) = EngineOptions(
            lines = 3,
            depth = 24,
            threads = (cores / 2).coerceIn(1, 2),
            hashMb = 64,
        )
    }
}
