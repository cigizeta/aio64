package io.github.cigizeta.mentes.engine

import java.io.BufferedWriter
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class EngineException(message: String) : Exception(message)

/**
 * A UCI engine run as a child process from its executable path (never
 * through a shell). Infinite analysis with three lines. Changing position
 * sends `stop` and waits for `bestmove` before the next `go`, so every
 * `info` line is reported under the FEN it belongs to.
 */
class EngineProcess private constructor(
    private val process: Process,
    private val onLines: (fen: String, lines: List<InfoLine>) -> Unit,
) : Analyzer {
    private val writer: BufferedWriter = process.outputStream.bufferedWriter()
    private val uciOk = CountDownLatch(1)
    private val readyOk = CountDownLatch(1)
    private val lock = Any()

    /** The FEN being searched, until its `bestmove` arrives. */
    private var searching: String? = null
    private var stopping = false
    private var pending: String? = null
    private val current = sortedMapOf<Int, InfoLine>()

    @Volatile override var name: String = "engine"
        private set

    init {
        thread(isDaemon = true, name = "uci-reader") {
            try {
                process.inputStream.bufferedReader().forEachLine(::handle)
            } catch (_: IOException) {
                // Process ended.
            }
        }
    }

    private fun handle(line: String) {
        when {
            line.startsWith("id name ") -> name = line.removePrefix("id name ").trim()
            line == "uciok" -> uciOk.countDown()
            line == "readyok" -> readyOk.countDown()
            line.startsWith("bestmove") -> synchronized(lock) {
                searching = null
                stopping = false
                if (pending != null) startPending()
            }
            line.startsWith("info ") -> {
                val info = Uci.parseInfo(line) ?: return
                val (fen, lines) = synchronized(lock) {
                    val fen = searching ?: return
                    current[info.multipv] = info
                    fen to current.values.toList()
                }
                onLines(fen, lines)
            }
        }
    }

    private fun send(command: String) {
        try {
            writer.write(command)
            writer.newLine()
            writer.flush()
        } catch (_: IOException) {
            // The process is gone; nothing to do.
        }
    }

    /** Called with [lock] held. */
    private fun startPending() {
        val fen = pending ?: return
        pending = null
        searching = fen
        current.clear()
        send("position fen $fen")
        send("go infinite")
    }

    override fun analyze(fen: String) {
        synchronized(lock) {
            if (searching == fen && !stopping) {
                pending = null
                return
            }
            pending = fen
            when {
                searching == null -> startPending()
                !stopping -> {
                    stopping = true
                    send("stop")
                }
            }
        }
    }

    override fun stop() {
        synchronized(lock) {
            pending = null
            if (searching != null && !stopping) {
                stopping = true
                send("stop")
            }
        }
    }

    override fun close() {
        send("stop")
        send("quit")
        if (!process.waitFor(1, TimeUnit.SECONDS)) process.destroy()
    }

    companion object {
        private const val HASH_MB = 64

        /**
         * Starts the engine at [path] and completes the UCI handshake, or
         * fails with a plain message.
         */
        fun start(path: String, onLines: (fen: String, lines: List<InfoLine>) -> Unit): EngineProcess {
            val file = File(path)
            if (!file.isFile) throw EngineException("No file at this path.")
            if (path.endsWith(".zip", ignoreCase = true)) {
                throw EngineException("This is a zip archive: extract it and choose the .exe inside.")
            }
            val process = try {
                ProcessBuilder(file.absolutePath).redirectErrorStream(true).start()
            } catch (e: IOException) {
                throw EngineException("Could not start it: ${e.message}")
            }
            val engine = EngineProcess(process, onLines)
            engine.send("uci")
            if (!engine.uciOk.await(5, TimeUnit.SECONDS)) {
                process.destroy()
                throw EngineException(
                    if (process.isAlive) "Not a UCI engine: no answer to \"uci\"." else "It stopped right after starting.",
                )
            }
            val threads = (Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(1)
            engine.send("setoption name Threads value $threads")
            engine.send("setoption name Hash value $HASH_MB")
            engine.send("setoption name MultiPV value 3")
            engine.send("isready")
            if (!engine.readyOk.await(10, TimeUnit.SECONDS)) {
                process.destroy()
                throw EngineException("The engine did not get ready.")
            }
            engine.send("ucinewgame")
            return engine
        }
    }
}
