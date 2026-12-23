package io.github.cigizeta.aio64.engine

import io.github.cigizeta.aio64.review.ReviewEngine
import io.github.cigizeta.aio64.review.ReviewEngineLauncher
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.IOException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * The bundled Stockfish as a review's engine: started for one review and
 * closed after it, while the board's engine is closed (one Stockfish at a
 * time, developer 2026-12-23). Four threads (fewer on a machine with fewer
 * cores), one 16 MB hash never cleared between positions, one line, and WDL
 * (`UCI_ShowWDL`), which the review's measure is made of.
 */
class ReviewProcess private constructor(
    private val process: Process,
    private val output: BufferedReader,
) : ReviewEngine {
    private val writer: BufferedWriter = process.outputStream.bufferedWriter()

    /** Every line the engine prints, in order; a [END] marker when it ends. */
    private val lines = LinkedBlockingQueue<String>()

    @Volatile private var cancelled = false

    @Volatile override var name: String = "Stockfish"
        private set

    init {
        thread(isDaemon = true, name = "review-reader") {
            try {
                output.forEachLine { lines.put(it) }
            } catch (_: IOException) {
                // Process ended.
            }
            lines.put(END)
        }
    }

    private fun send(command: String) {
        try {
            writer.write(command)
            writer.newLine()
            writer.flush()
        } catch (_: IOException) {
            // The process is gone: the next read sees END.
        }
    }

    /** Reads until a line passes [until]; false if the engine ended or did
     * not answer within [seconds]. */
    private fun await(seconds: Long, until: (String) -> Boolean): Boolean {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds)
        while (true) {
            val left = deadline - System.nanoTime()
            if (left <= 0) return false
            val line = lines.poll(left, TimeUnit.NANOSECONDS) ?: return false
            if (line == END) return false
            if (line.startsWith("id name ")) name = line.removePrefix("id name ").trim()
            if (until(line)) return true
        }
    }

    override fun search(fen: String, nodes: Long, searchmoves: List<String>?): InfoLine? {
        if (cancelled) return null
        send("position fen $fen")
        val restrict = if (searchmoves.isNullOrEmpty()) "" else " searchmoves ${searchmoves.joinToString(" ")}"
        send("go nodes $nodes$restrict")
        var last: InfoLine? = null
        while (true) {
            val line = lines.take()
            if (line == END) return null
            if (line.startsWith("bestmove")) break
            // Only the main line: with MultiPV 1 every info line is it.
            Uci.parseInfo(line)?.takeIf { it.multipv == 1 }?.let { last = it }
        }
        // After a stop, the last line may be a depth left half done.
        return if (cancelled) null else last
    }

    override fun cancel() {
        cancelled = true
        send("stop")
    }

    override fun close() {
        send("stop")
        send("quit")
        if (!process.waitFor(1, TimeUnit.SECONDS)) process.destroy()
    }

    companion object {
        private const val END = "\u0000end"
        const val HASH_MB = 16
        private const val MAX_THREADS = 4

        /** Four threads, or as many as the machine has cores. */
        val threads: Int get() = minOf(MAX_THREADS, Runtime.getRuntime().availableProcessors()).coerceAtLeast(1)

        /** Starts the engine at [executable] for a review and completes the
         * UCI handshake, or fails with a plain message. */
        fun start(executable: File): ReviewProcess {
            if (!executable.isFile) {
                throw EngineException("Stockfish is missing from this installation; reinstall Aio64.")
            }
            val process = try {
                ProcessBuilder(executable.absolutePath).redirectErrorStream(true).start()
            } catch (e: IOException) {
                throw EngineException("Stockfish could not start: ${e.message}")
            }
            val engine = ReviewProcess(process, process.inputStream.bufferedReader())
            engine.send("uci")
            if (!engine.await(5) { it == "uciok" }) {
                process.destroy()
                throw EngineException("Stockfish did not answer.")
            }
            engine.send("setoption name Threads value $threads")
            engine.send("setoption name Hash value $HASH_MB")
            engine.send("setoption name MultiPV value 1")
            engine.send("setoption name UCI_ShowWDL value true")
            engine.send("isready")
            if (!engine.await(10) { it == "readyok" }) {
                process.destroy()
                throw EngineException("Stockfish did not get ready.")
            }
            engine.send("ucinewgame")
            return engine
        }

        /** The launcher for an engine at [executable], resolved at each start. */
        fun launcher(executable: () -> File) = ReviewEngineLauncher { start(executable()) }
    }
}
