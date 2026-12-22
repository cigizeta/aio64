package io.github.cigizeta.aio64

import java.io.File
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.channels.FileLock
import kotlin.concurrent.thread

/**
 * One Aio64 window at a time per data folder, as Alfiere's. The first holds a lock on
 * `instance.lock` and listens on a loopback port written to `instance.port`. Others send it one
 * line of text there and exit: [RAISE] from a second start, `open <game> <ended>` from a toast
 * click, [UPDATE] from the background check, which takes an answer as "a window is open, it
 * notifies" and does nothing more.
 */
class Instance private constructor(private val lock: FileLock, private val server: ServerSocket) {
    /** Calls [onMessage] on a background thread with each line another Aio64 sends. */
    fun listen(onMessage: (String) -> Unit) {
        thread(isDaemon = true, name = "aio64-instance") {
            while (!server.isClosed) {
                runCatching {
                    server.accept().use { socket ->
                        socket.soTimeout = 2_000
                        socket.getInputStream().bufferedReader().readLine()?.let(onMessage)
                    }
                }
            }
        }
    }

    fun close() {
        runCatching { server.close() }
        runCatching { lock.release() }
    }

    companion object {
        /** Bring the window to the front. */
        const val RAISE = "raise"

        /** The background check's probe: is a window open? */
        const val UPDATE = "update"

        /** The lock if this is the first window; otherwise [first] goes to the open one and
         * null is returned. */
        fun acquire(dir: File, first: String = RAISE): Instance? {
            dir.mkdirs()
            val channel = RandomAccessFile(File(dir, "instance.lock"), "rw").channel
            val lock = runCatching { channel.tryLock() }.getOrNull()
            if (lock == null) {
                channel.close()
                send(dir, first)
                return null
            }
            val server = ServerSocket(0, 4, InetAddress.getLoopbackAddress())
            File(dir, "instance.port").writeText(server.localPort.toString())
            return Instance(lock, server)
        }

        /** Sends [message] to the open window; false when none answers. */
        fun send(dir: File, message: String): Boolean =
            runCatching {
                val port = File(dir, "instance.port").readText().trim().toInt()
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(InetAddress.getLoopbackAddress(), port), 2_000)
                    socket.getOutputStream().write((message + "\n").toByteArray())
                }
                true
            }.getOrDefault(false)
    }
}
