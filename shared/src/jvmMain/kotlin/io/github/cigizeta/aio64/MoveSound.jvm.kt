package io.github.cigizeta.aio64

import java.util.concurrent.Executors
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.LineEvent

private val player = Executors.newSingleThreadExecutor { Thread(it, "move-sound").apply { isDaemon = true } }

// A new clip each time: one kept open would stay on the device it was opened
// on after headphones are plugged in.
actual fun playMoveSound(sound: MoveSound) = player.execute {
    try {
        val bytes = ByteArray(sound.samples.size * 2)
        sound.samples.forEachIndexed { i, sample ->
            bytes[i * 2] = sample.toInt().toByte()
            bytes[i * 2 + 1] = (sample.toInt() shr 8).toByte()
        }
        val clip = AudioSystem.getClip()
        clip.addLineListener { if (it.type == LineEvent.Type.STOP) clip.close() }
        clip.open(AudioFormat(SOUND_RATE.toFloat(), 16, 1, true, false), bytes, 0, bytes.size)
        clip.start()
    } catch (e: Exception) {
        // No sound device, or a busy one: silence.
        System.err.println("Move sound not played: $e")
    }
}
