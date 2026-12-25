package io.github.cigizeta.aio64

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Samples a second of [MoveSound.samples]. */
const val SOUND_RATE = 44_100

/**
 * The sound of a piece put down on a wooden board. Its parts add up: a knock
 * for a move, a second one, no louder, when it captures, then a higher ting
 * when it gives check or mate (developer, 2026-12-25). Computed, not
 * recorded: no sound files, and no licence to respect.
 */
enum class MoveSound(private val captures: Boolean, private val checks: Boolean) {
    Move(captures = false, checks = false),
    Capture(captures = true, checks = false),
    Check(captures = false, checks = true),
    CaptureCheck(captures = true, checks = true);

    /** One channel, 16 bits, [SOUND_RATE] a second. */
    val samples: ShortArray by lazy {
        val parts = buildList {
            add(KNOCK)
            if (captures) add(KNOCK)
            if (checks) add(TING)
        }
        val gap = (GAP * SOUND_RATE).roundToInt()
        val wave = DoubleArray(gap * (parts.size - 1) + parts.last().size)
        parts.forEachIndexed { n, part ->
            part.forEachIndexed { i, value -> if (n * gap + i < wave.size) wave[n * gap + i] += value }
        }
        ShortArray(wave.size) { (wave[it].coerceIn(-1.0, 1.0) * Short.MAX_VALUE).roundToInt().toShort() }
    }

    companion object {
        /** The sound of the move written [san]. */
        fun of(san: String): MoveSound {
            val captures = 'x' in san
            val checks = san.any { it == '+' || it == '#' }
            return entries.first { it.captures == captures && it.checks == checks }
        }
    }
}

/** From one part to the next, in seconds. */
private const val GAP = 0.09

/** Each tone's pitch, as a multiple of the lowest, and its strength. */
private val TONES = listOf(1.0 to 1.0, 2.76 to 0.45, 5.4 to 0.2)

private val KNOCK: DoubleArray by lazy { struck(pitch = 680.0, decay = 0.016, noise = 0.35, loudness = 0.7, seconds = 0.15) }

private val TING: DoubleArray by lazy { struck(pitch = 1360.0, decay = 0.045, noise = 0.0, loudness = 0.42, seconds = 0.4) }

/**
 * A struck bar: its lowest tone at [pitch] hertz, dying in about [decay]
 * seconds, with some [noise], the touch of wood on wood. [loudness] is that
 * of its loudest sample, 1 being the most there is. The silence that ends it
 * keeps a device from cutting it short.
 */
private fun struck(pitch: Double, decay: Double, noise: Double, loudness: Double, seconds: Double): DoubleArray {
    // The same noise every time.
    val random = Random(1)
    val wave = DoubleArray((seconds * SOUND_RATE).roundToInt()) { i ->
        val t = i.toDouble() / SOUND_RATE
        // The higher tones die sooner.
        val tones = TONES.sumOf { (ratio, strength) ->
            strength * sin(2 * PI * pitch * ratio * t) * exp(-t * ratio / decay)
        }
        val touch = noise * (random.nextDouble() * 2 - 1) * exp(-t / 0.003)
        // Half a millisecond to begin, or it clicks.
        (tones + touch) * minOf(1.0, t / 0.0005)
    }
    val peak = wave.maxOf { abs(it) }
    return DoubleArray(wave.size) { wave[it] / peak * loudness }
}
