package io.github.cigizeta.aio64

import java.util.concurrent.Executors
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip
import javax.sound.sampled.LineEvent
import kotlin.random.Random

// One thread, which alone uses what follows.
private val player = Executors.newSingleThreadExecutor { Thread(it, "move-sound").apply { isDaemon = true } }

/*
 * Many speakers sleep while nothing plays, and a move's sound was over before
 * they woke: it was heard only with music playing (developer, 2026-12-29). So
 * a faint noise, which nobody can hear, keeps them awake for a while after a
 * board is shown and after every move. Not longer: Aio64 lives in the tray,
 * and something always playing would keep the computer awake too.
 */

/** How long the speaker is kept awake each time, in seconds. */
private const val AWAKE_SECONDS = 60

/** What a sleeping speaker is given to wake up, before a move's sound: to be
 * tuned by ear. */
private const val WAKING_MILLIS = 500L

/** The faint noise's loudest sample, of 32767. By ear, better than 1
 * (developer, 2026-12-29); still too faint to be heard. */
private const val FAINT = 16

/** One second, played over and over. Not pure silence, which some devices
 * take for nothing playing. */
private val faintNoise: ByteArray by lazy {
    val random = Random(1)
    bytesOf(ShortArray(SOUND_RATE) { random.nextInt(-FAINT, FAINT + 1).toShort() })
}

private var keeper: Clip? = null

/** Since when, and until when, the speaker is kept awake (System.nanoTime). */
private var awakeSince = 0L
private var awakeUntil = 0L

/** Wakes the speaker, or keeps it awake, for [AWAKE_SECONDS] from now: a move
 * may soon be made. */
fun keepSpeakerAwake() = player.execute { attempt { keepAwake() } }

// A new clip each time: one kept open would stay on the device it was opened
// on after headphones are plugged in.
actual fun playMoveSound() = player.execute {
    attempt {
        keepAwake()
        val awakeMillis = (System.nanoTime() - awakeSince) / 1_000_000
        val lead = (WAKING_MILLIS - awakeMillis).coerceIn(0, WAKING_MILLIS)
        // Two bytes a sample.
        val silence = ByteArray((lead * SOUND_RATE / 1000).toInt() * 2)
        clip(silence + bytesOf(moveSound)).start()
    }
}

private fun keepAwake() {
    val now = System.nanoTime()
    val old = keeper
    val asleep = old == null || now - awakeUntil >= 0
    // The new one starts before the old one stops: no gap to fall asleep in.
    val new = clip(faintNoise)
    new.loop(AWAKE_SECONDS - 1)
    old?.close()
    keeper = new
    if (asleep) awakeSince = now
    awakeUntil = now + AWAKE_SECONDS * 1_000_000_000L
}

/** A clip ready to play [bytes], which closes itself at the end. */
private fun clip(bytes: ByteArray): Clip {
    val clip = AudioSystem.getClip()
    clip.addLineListener { if (it.type == LineEvent.Type.STOP) clip.close() }
    clip.open(AudioFormat(SOUND_RATE.toFloat(), 16, 1, true, false), bytes, 0, bytes.size)
    return clip
}

private fun bytesOf(samples: ShortArray): ByteArray {
    val bytes = ByteArray(samples.size * 2)
    samples.forEachIndexed { i, sample ->
        bytes[i * 2] = sample.toInt().toByte()
        bytes[i * 2 + 1] = (sample.toInt() shr 8).toByte()
    }
    return bytes
}

private fun attempt(play: () -> Unit) {
    try {
        play()
    } catch (e: Exception) {
        // No sound device, or a busy one: silence.
        System.err.println("Move sound not played: $e")
    }
}
