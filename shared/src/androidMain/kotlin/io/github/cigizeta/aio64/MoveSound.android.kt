package io.github.cigizeta.aio64

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.util.Log
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import kotlin.random.Random

// One thread, which alone uses what follows.
private val player = Executors.newSingleThreadScheduledExecutor { Thread(it, "move-sound").apply { isDaemon = true } }

/*
 * After a silence the phone's sound output rests, and a knock came out weaker
 * than one soon after another; another sound, played the same way, did too
 * (developer, 2026-12-31). So, as on the desktop, a faint noise, which nobody
 * can hear, keeps the output awake for a while after a board is shown and
 * after every move. Not longer, nor with the app out of sight: it would keep
 * the phone awake too.
 */

/** How long the output is kept awake each time, in seconds. */
private const val AWAKE_SECONDS = 60L

/** What a resting output is given to wake up, before a knock: to be tuned by
 * ear. */
private const val WAKING_MILLIS = 100L

/** The noise's loudest sample, of 32767. */
private const val FAINT = 16

/** The knock, ready to play again. */
private var ready: AudioTrack? = null

/** One second of noise, played over and over while [awake]. */
private var noise: AudioTrack? = null
private var awake = false

/** Since when the output is awake (System.nanoTime). */
private var awakeSince = 0L

/** The end of the noise, put off by every move. */
private var resting: ScheduledFuture<*>? = null

/** Wakes the sound output, or keeps it awake, for [AWAKE_SECONDS] from now: a
 * move may soon be made. */
fun keepSpeakerAwake() = player.execute { attempt { if (audible()) keepAwake() } }

/** No board is in sight, or the sounds are off: nothing plays any more. */
fun letSpeakerRest() = player.execute { attempt { rest() } }

// At the media volume. No audio focus is asked for, so music goes on.
actual fun playMoveSound() = player.execute {
    attempt {
        if (!audible()) {
            rest()
            return@attempt
        }
        keepAwake()
        val awakeMillis = (System.nanoTime() - awakeSince) / 1_000_000
        if (awakeMillis < WAKING_MILLIS) Thread.sleep(WAKING_MILLIS - awakeMillis)
        val track = ready ?: newTrack(moveSound).also { ready = it }
        // From its start, also when it is still playing.
        track.stop()
        track.reloadStaticData()
        track.play()
    }
}

/** The media volume knows nothing of silent and vibrate. */
private fun audible(): Boolean {
    val audio = AndroidPlatform.context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    return audio.ringerMode == AudioManager.RINGER_MODE_NORMAL
}

private fun keepAwake() {
    if (!awake) {
        val track = noise ?: newTrack(faintNoise()).also { noise = it }
        track.reloadStaticData()
        // Without end: rest() stops it.
        track.setLoopPoints(0, SOUND_RATE, -1)
        track.play()
        awake = true
        awakeSince = System.nanoTime()
    }
    resting?.cancel(false)
    resting = player.schedule({ attempt { rest() } }, AWAKE_SECONDS, TimeUnit.SECONDS)
}

private fun rest() {
    resting?.cancel(false)
    resting = null
    awake = false
    noise?.stop()
}

private fun faintNoise(): ShortArray {
    val random = Random(1)
    return ShortArray(SOUND_RATE) { random.nextInt(-FAINT, FAINT + 1).toShort() }
}

private fun newTrack(samples: ShortArray): AudioTrack {
    val track = AudioTrack.Builder()
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .setAudioFormat(
            AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(SOUND_RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build(),
        )
        .setTransferMode(AudioTrack.MODE_STATIC)
        .setBufferSizeInBytes(samples.size * 2)
        .build()
    track.write(samples, 0, samples.size)
    return track
}

private inline fun attempt(play: () -> Unit) {
    try {
        play()
    } catch (e: Exception) {
        // Not worth more than silence; the next one starts afresh.
        Log.w("Aio64", "Move sound not played", e)
        resting?.cancel(false)
        resting = null
        awake = false
        ready?.release()
        ready = null
        noise?.release()
        noise = null
    }
}
