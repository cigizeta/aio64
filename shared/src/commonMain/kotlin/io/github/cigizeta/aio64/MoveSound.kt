package io.github.cigizeta.aio64

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Samples a second of [moveSound]. */
const val SOUND_RATE = 44_100

/** Each tone's pitch, as a multiple of the lowest, and its strength. */
private val TONES = listOf(1.0 to 1.0, 2.76 to 0.1)

/** The lowest tone, in hertz. */
private const val PITCH = 560.0

/** The loudest sample, of 1. Not more, nor a longer [DECAY]: on the desktop the
 * louder and longer the knock, the more it varied from one move to the next
 * (developer, 2026-12-31). */
private const val PEAK = 0.7

/** How fast the lowest tone dies, in seconds. */
private const val DECAY = 0.016

/** Above this, in hertz, the noise is softened. */
private const val NOISE_CUTOFF = 3_000.0

/**
 * The sound of a piece put down on a wooden board, one channel, 16 bits,
 * [SOUND_RATE] a second: a struck wooden bar, and a touch of noise. Computed,
 * not recorded: no sound files, and no licence to respect.
 *
 * The same for every move, and on every device: a capture and a check had
 * their own, dropped for simplicity. A much lower knock, from 240 Hz, was
 * hard to hear on a phone, and bad on the desktop once made strong enough for
 * the phone (developer, 2026-12-29). Stronger high tones sound high-pitched on
 * the desktop, while a phone softens them (developer, 2026-12-31).
 */
val moveSound: ShortArray by lazy {
    // The same noise every time.
    val random = Random(1)
    // A one-pole low-pass filter: each sample goes part of the way.
    val part = 1 - exp(-2 * PI * NOISE_CUTOFF / SOUND_RATE)
    var noise = 0.0
    // The silence that ends it keeps a device from cutting it short.
    val wave = DoubleArray((0.3 * SOUND_RATE).roundToInt()) { i ->
        val t = i.toDouble() / SOUND_RATE
        // The higher tones die sooner.
        val tones = TONES.sumOf { (ratio, strength) ->
            strength * sin(2 * PI * PITCH * ratio * t) * exp(-t * ratio / DECAY)
        }
        noise += part * (random.nextDouble() * 2 - 1 - noise)
        val touch = 0.12 * noise * exp(-t / 0.003)
        // Half a millisecond to begin, or it clicks.
        (tones + touch) * minOf(1.0, t / 0.0005)
    }
    val loudest = wave.maxOf { abs(it) }
    ShortArray(wave.size) { (wave[it] / loudest * PEAK * Short.MAX_VALUE).roundToInt().toShort() }
}
