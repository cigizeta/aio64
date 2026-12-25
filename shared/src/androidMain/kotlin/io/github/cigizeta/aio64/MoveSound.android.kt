package io.github.cigizeta.aio64

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.util.Log
import java.util.concurrent.Executors

private val player = Executors.newSingleThreadExecutor { Thread(it, "move-sound").apply { isDaemon = true } }

/** Ready to play again; used on [player]'s thread only. */
private val tracks = mutableMapOf<MoveSound, AudioTrack>()

// At the media volume. No audio focus is asked for, so music goes on.
actual fun playMoveSound(sound: MoveSound) = player.execute {
    try {
        val audio = AndroidPlatform.context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        // The media volume knows nothing of silent and vibrate.
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return@execute
        val track = tracks.getOrPut(sound) { newTrack(sound.samples) }
        // From its start, also when it is still playing.
        track.stop()
        track.reloadStaticData()
        track.play()
    } catch (e: Exception) {
        // Not worth more than silence; the next one starts afresh.
        Log.w("Aio64", "Move sound not played", e)
        tracks.remove(sound)?.release()
    }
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
