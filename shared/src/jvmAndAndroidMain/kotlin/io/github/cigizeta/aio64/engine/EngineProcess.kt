package io.github.cigizeta.aio64.engine

import io.github.cigizeta.aio64.settings.EngineOptions
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.IOException
import io.github.cigizeta.aio64.review.ReviewEngine
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** How the platform freezes and continues a process by its id (Android:
 * `SIGSTOP` and `SIGCONT`). */
interface Signals {
    fun freeze(pid: Int)
    fun thaw(pid: Int)
}

/**
 * The bundled Stockfish run as a child process from its executable, with
 * the user's [EngineOptions]: lines, threads, hash, and `go depth N` or
 * `go infinite`. Changing position sends `stop` and waits for `bestmove`
 * before the next `go`, so every `info` line is reported under the FEN it
 * belongs to. Plain JVM code: Android runs it too. With [signals] and the
 * process's [pid], it can be frozen and thawed.
 */
class EngineProcess private constructor(
    private val process: Process,
    private val output: BufferedReader,
    private val pid: Int?,
    private val signals: Signals?,
    private val depth: Int?,
    private val lines: Int,
    private val onLines: (fen: String, lines: List<InfoLine>) -> Unit,
) : Analyzer {
    private val writer: BufferedWriter = process.outputStream.bufferedWriter()
    private val uciOk = CountDownLatch(1)
    private val readyOk = CountDownLatch(1)
    private val lock = Any()

    /** The MultiPV the engine is set to: the user's lines, or 1 after a
     * review's search. */
    private var multiPv = lines

    /** While a review's search runs: where its output goes, instead of the
     * board's. */
    private var reviewLines: LinkedBlockingQueue<String>? = null

    /** A position to search, to [depth] (null: until stopped). */
    private data class Search(val fen: String, val depth: Int?)

    /** What is being searched, until its `bestmove` arrives. */
    private var searching: Search? = null
    private var stopping = false
    private var pending: Search? = null

    /** The searches that reached their depth limit by themselves: asking for
     * one again does not search it again. */
    private val finished = mutableSetOf<Search>()
    private val current = sortedMapOf<Int, InfoLine>()

    @Volatile override var name: String = "Stockfish"
        private set

    init {
        thread(isDaemon = true, name = "uci-reader") {
            try {
                output.forEachLine(::handle)
            } catch (_: IOException) {
                // Process ended.
            }
            synchronized(lock) { reviewLines?.put(END) }
        }
    }

    private fun handle(line: String) {
        // A review's search: all of its output is the review's.
        synchronized(lock) { reviewLines }?.let {
            it.put(line)
            return
        }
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
                    val fen = searching?.fen ?: return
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
        if (reviewLines != null) return // after the review's search
        val next = pending ?: return
        pending = null
        searching = next
        current.clear()
        // Back to the user's lines after a review's search.
        if (multiPv != lines) {
            send("setoption name MultiPV value $lines")
            multiPv = lines
        }
        send("position fen ${next.fen}")
        send(Uci.goCommand(next.depth))
    }

    /**
     * One search for a game review, on this same process (one Stockfish at a
     * time, developer 2026-12-23): ends the board's search if one runs, sets
     * MultiPV 1 (more lines would spread the node budget), searches [fen]
     * for [nodes], and returns the last main line, or null when [cancelled]
     * or the engine ended. Blocking. The board asks nothing while a review
     * runs; a board position asked meanwhile is searched afterwards.
     */
    private fun reviewSearch(fen: String, nodes: Long, searchmoves: List<String>?, cancelled: () -> Boolean): InfoLine? {
        val queue = LinkedBlockingQueue<String>()
        // Options change only between searches: the board's ends first.
        while (true) {
            if (cancelled() || !process.isAlive) return null
            val started = synchronized(lock) {
                if (searching == null) {
                    if (multiPv != 1) {
                        send("setoption name MultiPV value 1")
                        multiPv = 1
                    }
                    reviewLines = queue
                    send("position fen $fen")
                    val restrict = if (searchmoves.isNullOrEmpty()) "" else " searchmoves ${searchmoves.joinToString(" ")}"
                    send("go nodes $nodes$restrict")
                    true
                } else {
                    // The board's search ends, and nothing follows it.
                    pending = null
                    if (!stopping) {
                        stopping = true
                        send("stop")
                    }
                    false
                }
            }
            if (started) break
            Thread.sleep(10)
        }
        var last: InfoLine? = null
        try {
            while (true) {
                val line = queue.take()
                if (line == END) return null
                if (line.startsWith("bestmove")) break
                Uci.parseInfo(line)?.takeIf { it.multipv == 1 }?.let { last = it }
            }
        } finally {
            synchronized(lock) {
                reviewLines = null
                if (pending != null) startPending()
            }
        }
        // After a stop, the last line may be a depth left half done.
        return if (cancelled()) null else last
    }

    /** A review's engine on this process: [ReviewEngine.close] leaves the
     * process to the board; [ReviewEngine.cancel] ends the search under way
     * and refuses any later one. */
    override fun reviewEngine(): ReviewEngine = object : ReviewEngine {
        @Volatile private var cancelled = false
        override val name: String get() = this@EngineProcess.name
        override fun search(fen: String, nodes: Long, searchmoves: List<String>?): InfoLine? =
            if (cancelled) null else reviewSearch(fen, nodes, searchmoves) { cancelled }
        override fun cancel() {
            cancelled = true
            synchronized(lock) { if (reviewLines != null) send("stop") }
        }
        override fun close() {}
    }

    override fun analyze(fen: String) = analyze(Search(fen, depth))

    override fun analyze(fen: String, infiniteDepth: Int) = analyze(Search(fen, depth ?: infiniteDepth))

    private fun analyze(search: Search) {
        synchronized(lock) {
            if (search in finished) {
                // Nothing left to search: only the other position's search,
                // if any, ends.
                stop()
                return
            }
            if (searching == search && !stopping) {
                pending = null
                return
            }
            pending = search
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

    @Volatile private var frozen = false

    override fun freeze(): Boolean {
        val pid = pid ?: return false
        val signals = signals ?: return false
        if (!process.isAlive) return false
        // A review's search goes on in the background (developer).
        if (synchronized(lock) { reviewLines != null }) return false
        signals.freeze(pid)
        frozen = true
        return true
    }

    override fun thaw() {
        if (!frozen) return
        frozen = false
        pid?.let { signals?.thaw(it) }
    }

    override fun close() {
        // A frozen process could neither read `quit` nor end.
        thaw()
        send("stop")
        send("quit")
        if (!process.waitFor(1, TimeUnit.SECONDS)) process.destroy()
    }

    companion object {
        private const val END = "\u0000end"

        /**
         * Starts the engine at [executable] with [options] and completes the
         * UCI handshake, or fails with a plain message. With [signals]
         * (Android), it is started through the shell, which prints its
         * process id and then becomes Stockfish with that same id: the id
         * to freeze it by, on every Android version. Without one, directly.
         */
        fun start(
            executable: File,
            options: EngineOptions,
            signals: Signals? = null,
            onLines: (fen: String, lines: List<InfoLine>) -> Unit,
        ): EngineProcess {
            if (!executable.isFile) {
                throw EngineException("Stockfish is missing from this installation; reinstall Aio64.")
            }
            val command = if (signals == null) {
                listOf(executable.absolutePath)
            } else {
                listOf("/system/bin/sh", "-c", "echo \$\$; exec \"\$0\"", executable.absolutePath)
            }
            val process = try {
                ProcessBuilder(command).redirectErrorStream(true).start()
            } catch (e: IOException) {
                throw EngineException("Stockfish could not start: ${e.message}")
            }
            val output = process.inputStream.bufferedReader()
            // No id read: Stockfish still runs, only never frozen.
            val pid = if (signals == null) null else try {
                output.readLine()?.trim()?.toIntOrNull()
            } catch (_: IOException) {
                null
            }
            val engine = EngineProcess(process, output, pid, signals, options.depth, options.lines, onLines)
            engine.send("uci")
            if (!engine.uciOk.await(5, TimeUnit.SECONDS)) {
                process.destroy()
                throw EngineException("Stockfish did not answer.")
            }
            engine.send("setoption name Threads value ${options.threads}")
            engine.send("setoption name Hash value ${options.hashMb}")
            engine.send("setoption name MultiPV value ${options.lines}")
            // A game review reads them; the board ignores them.
            engine.send("setoption name UCI_ShowWDL value true")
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
            start(executable(), options, onLines = onLines)
        }
    }
}
