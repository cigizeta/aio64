package io.github.cigizeta.aio64.engine

import io.github.cigizeta.aio64.settings.EngineOptions
import java.io.BufferedWriter
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * The bundled Stockfish run as a child process from its executable (never
 * through a shell), with the user's [EngineOptions]: lines, threads, hash,
 * and `go depth N` or `go infinite`. Changing position sends `stop` and
 * waits for `bestmove` before the next `go`, so every `info` line is
 * reported under the FEN it belongs to. Plain JVM code: Android runs it too.
 */
class EngineProcess private constructor(
    private val process: Process,
    private val depth: Int?,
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

    /** The FENs whose search reached the depth limit by itself: asking for
     * one again does not search it again. */
    private val finished = mutableSetOf<String>()
    private val current = sortedMapOf<Int, InfoLine>()

    @Volatile override var name: String = "Stockfish"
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
                // A search that ended without `stop` reached its depth.
                if (!stopping) searching?.let { finished += it }
                searching = null
                stopping = false
                if (pending != null) startPending()
            }
            line.startsWith("info ") -> {
                val info = Uci.parseInfo(line) ?: return
                val (fen, lines) = synchronized(lock) {
                    // After `stop`, Stockfish reports the depth it was in the
                    // middle of: an unfinished one. Ignored, so a pause (or a
                    // move) never shows a deeper result than really completed.
                    if (stopping) return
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
        send(Uci.goCommand(depth))
    }

    override fun analyze(fen: String) {
        synchronized(lock) {
            if (fen in finished) {
                // Nothing left to search: only the other position's search,
                // if any, ends.
                stop()
                return
            }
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
        /**
         * Starts the engine at [executable] with [options] and completes the
         * UCI handshake, or fails with a plain message.
         */
        fun start(
            executable: File,
            options: EngineOptions,
            onLines: (fen: String, lines: List<InfoLine>) -> Unit,
        ): EngineProcess {
            if (!executable.isFile) {
                throw EngineException("Stockfish is missing from this installation; reinstall Aio64.")
            }
            val process = try {
                ProcessBuilder(executable.absolutePath).redirectErrorStream(true).start()
            } catch (e: IOException) {
                throw EngineException("Stockfish could not start: ${e.message}")
            }
            val engine = EngineProcess(process, options.depth, onLines)
            engine.send("uci")
            if (!engine.uciOk.await(5, TimeUnit.SECONDS)) {
                process.destroy()
                throw EngineException("Stockfish did not answer.")
            }
            engine.send("setoption name Threads value ${options.threads}")
            engine.send("setoption name Hash value ${options.hashMb}")
            engine.send("setoption name MultiPV value ${options.lines}")
            engine.send("isready")
            if (!engine.readyOk.await(10, TimeUnit.SECONDS)) {
                process.destroy()
                throw EngineException("Stockfish did not get ready.")
            }
            engine.send("ucinewgame")
            return engine
        }

        /** The launcher for an engine at [executable], resolved at each start. */
        fun launcher(executable: () -> File) = EngineLauncher { options, onLines ->
            start(executable(), options, onLines)
        }
    }
}
