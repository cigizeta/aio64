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
 * the user's [EngineOptions]: lines, threads, and `go depth N` or
 * `go infinite`; the hash is fixed ([HASH_MB]). Changing position sends
 * `stop` and waits for `bestmove` before the next `go`, so every `info`
 * line is reported under the FEN it belongs to. Plain JVM code: Android
 * runs it too. With [signals] and the process's [pid], it can be frozen and
 * thawed. [onDied] is called, from the reader's thread, if the process ends
 * without [close] (Android may kill it).
 */
class EngineProcess private constructor(
    private val process: Process,
    private val output: BufferedReader,
    private val pid: Int?,
    private val signals: Signals?,
    private val depth: Int?,
    private val lines: Int,
    private val threads: Int,
    private val silenceMs: Long,
    private val onDied: (Analyzer) -> Unit,
    private val onLines: (fen: String, lines: List<InfoLine>) -> Unit,
) : Analyzer {
    private val writer: BufferedWriter = process.outputStream.bufferedWriter()
    private val uciOk = CountDownLatch(1)
    private val readyOk = CountDownLatch(1)
    private val lock = Any()

    /** The MultiPV and Threads the engine is set to: the user's, or 1 and
     * [REVIEW_THREADS] after a review's search. */
    private var multiPv = lines
    private var threadsSet = threads

    /** Set by [close]: the end of the output is then no surprise. */
    @Volatile private var closing = false

    /** The output has ended: nothing will answer any more. */
    @Volatile private var ended = false

    override val alive: Boolean get() = !ended && process.isAlive

    /** The last [LAST_LINES] lines received. */
    private val recent = ArrayDeque<String>()

    override val lastLines: List<String> get() = synchronized(lock) { recent.toList() }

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
            // Under the lock, so that a review's search either sees the end
            // before it starts, or is told of it here.
            synchronized(lock) {
                ended = true
                reviewLines?.put(END)
            }
            if (!closing) onDied(this)
        }
    }

    /** Sets MultiPV and Threads where they differ. Called with [lock] held,
     * between searches. */
    private fun setOptions(multiPv: Int, threads: Int) {
        if (this.multiPv != multiPv) {
            send("setoption name MultiPV value $multiPv")
            this.multiPv = multiPv
        }
        // It clears the hash, so only when it changes.
        if (threadsSet != threads) {
            send("setoption name Threads value $threads")
            threadsSet = threads
        }
    }

    private fun handle(line: String) {
        // A review's search: all of its output is the review's.
        synchronized(lock) {
            if (recent.size == LAST_LINES) recent.removeFirst()
            recent.addLast(line)
            reviewLines
        }?.let {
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
        // Back to the user's options after a review's search.
        setOptions(lines, threads)
        send("position fen ${next.fen}")
        send(Uci.goCommand(next.depth))
    }

    /**
     * One search for a game review, on this same process (one Stockfish at a
     * time, developer 2026-12-23): ends the board's search if one runs, sets
     * MultiPV 1 (more lines would take longer) and [REVIEW_THREADS],
     * searches [fen] to [depth], and returns the last main line, or null
     * when [cancelled] or the engine ended. Blocking. The board asks nothing
     * while a review runs; a board position asked meanwhile is searched
     * afterwards. Fails when Stockfish writes nothing for [silenceMs]: the
     * silence is limited, not the search, since a deep one on a slow phone
     * may rightly be long.
     */
    private fun reviewSearch(fen: String, depth: Int,searchmoves: List<String>?, cancelled: () -> Boolean): InfoLine? {
        val queue = LinkedBlockingQueue<String>()
        val asked = System.nanoTime()
        // Options change only between searches: the board's ends first.
        while (true) {
            if (cancelled()) return null
            val started = synchronized(lock) {
                if (!alive) return null
                if (searching == null) {
                    setOptions(multiPv = 1, threads = REVIEW_THREADS)
                    reviewLines = queue
                    send("position fen $fen")
                    send(Uci.goCommand(depth, searchmoves))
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
            if (System.nanoTime() - asked > TimeUnit.MILLISECONDS.toNanos(silenceMs)) throw EngineException(SILENT)
            Thread.sleep(10)
        }
        var last: InfoLine? = null
        try {
            while (true) {
                val line = queue.poll(silenceMs, TimeUnit.MILLISECONDS) ?: throw EngineException(SILENT)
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
        // After a stop, which closing sends too, the last line may be a depth
        // left half done.
        if (cancelled() || closing) return null
        // Not null, which would have the same search tried again forever.
        return last ?: throw EngineException("Stockfish gave no result for a position of the game.")
    }

    /** A review's engine on this process: [ReviewEngine.close] leaves the
     * process to the board; [ReviewEngine.cancel] ends the search under way
     * and refuses any later one. */
    override fun reviewEngine(): ReviewEngine = object : ReviewEngine {
        @Volatile private var cancelled = false
        override val name: String get() = this@EngineProcess.name
        override fun search(fen: String, depth: Int, searchmoves: List<String>?): InfoLine? =
            if (cancelled) null else reviewSearch(fen, depth, searchmoves) { cancelled }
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
        closing = true
        // A frozen process could neither read `quit` nor end.
        thaw()
        send("stop")
        send("quit")
        if (!process.waitFor(1, TimeUnit.SECONDS)) process.destroy()
    }

    companion object {
        private const val END = "\u0000end"

        private const val SILENT = "Stockfish went silent."

        /** How long Stockfish may write nothing during a review's search
         * before it is taken for stuck: it normally writes at every depth. */
        private const val SILENCE_MS = 2 * 60_000L

        /** Enough to see the search something went wrong in. */
        private const val LAST_LINES = 20

        /** The hash, the same everywhere and for board and reviews alike
         * (developer, 2026-12-25). UCI's megabytes are MiB. */
        private const val HASH_MB = 64

        /** A review's threads, the same on every device whatever the user's
         * option (developer, 2026-12-25). Two: even a cheap phone has two
         * fast cores, and more threads would land on its slow ones. They
         * share the hash, so a depth comes sooner for little more memory. */
        private const val REVIEW_THREADS = 2

        /**
         * Starts the engine at [executable] with [options] and completes the
         * UCI handshake, or fails with a plain message. [onDied] is told of
         * an engine that ended by itself. With [signals]
         * (Android), it is started through the shell, which prints its
         * process id and then becomes Stockfish with that same id: the id
         * to freeze it by, on every Android version. Without one, directly.
         * A review's search fails after [silenceMs] without a line.
         */
        fun start(
            executable: File,
            options: EngineOptions,
            signals: Signals? = null,
            onDied: (Analyzer) -> Unit = {},
            silenceMs: Long = SILENCE_MS,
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
            val engine = EngineProcess(process, output, pid, signals, options.depth, options.lines, options.threads, silenceMs, onDied, onLines)
            engine.send("uci")
            if (!engine.uciOk.await(5, TimeUnit.SECONDS)) {
                process.destroy()
                throw EngineException("Stockfish did not answer.")
            }
            engine.send("setoption name Threads value ${options.threads}")
            engine.send("setoption name Hash value $HASH_MB")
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
        fun launcher(executable: () -> File, onDied: (Analyzer) -> Unit) = EngineLauncher { options, onLines ->
            start(executable(), options, onDied = onDied, onLines = onLines)
        }
    }
}
