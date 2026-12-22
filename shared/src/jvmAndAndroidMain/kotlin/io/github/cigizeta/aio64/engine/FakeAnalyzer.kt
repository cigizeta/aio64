package io.github.cigizeta.aio64.engine

import io.github.cigizeta.aio64.chess.Position

/**
 * "Fake Stockfish": [FakeSearch] one step every [periodMs], up to
 * [MAX_DEPTH], reported through [onLines] as the real engine's lines are.
 * For debug builds on the emulator, which cannot run the ARM Stockfish
 * (developer, 2026-12-22). Keeps the [Analyzer] contract: the same FEN
 * again is a no-op while searching or once finished, [stop] ends the
 * search, [freeze] and [thaw] pause and continue it.
 *
 * [autoTick] false: no thread, [tick] is called by hand (the tests).
 */
class FakeAnalyzer(
    private val lines: Int,
    private val onLines: (fen: String, lines: List<InfoLine>) -> Unit,
    private val periodMs: Long = 250,
    autoTick: Boolean = true,
) : Analyzer {
    override val name = "Fake Stockfish"

    private val lock = Any()
    private var fen: String? = null
    private var search: FakeSearch? = null
    private var depth = 0
    private var running = false
    @Volatile private var frozen = false
    @Volatile private var closed = false

    private val thread: Thread? = if (!autoTick) null else Thread({
        try {
            while (!closed) {
                Thread.sleep(periodMs)
                if (!frozen) tick()
            }
        } catch (_: InterruptedException) {
            // Closed.
        }
    }, "fake-engine").apply {
        isDaemon = true
        start()
    }

    override fun analyze(fen: String) {
        synchronized(lock) {
            if (fen == this.fen && (running || depth >= MAX_DEPTH)) return
            this.fen = fen
            search = Position.fromFen(fen)?.let { FakeSearch(it, lines) }
            depth = 0
            running = search != null
        }
    }

    override fun stop() {
        synchronized(lock) { running = false }
    }

    override fun freeze(): Boolean {
        frozen = true
        return true
    }

    override fun thaw() {
        frozen = false
    }

    override fun close() {
        closed = true
        thread?.interrupt()
    }

    /** One step of the running search, its lines reported; nothing when
     * none runs. */
    fun tick() {
        val (at, reported) = synchronized(lock) {
            val search = search
            val at = fen
            if (!running || search == null || at == null) return
            depth++
            if (depth >= MAX_DEPTH) running = false
            at to search.step(depth)
        }
        if (reported.isNotEmpty()) onLines(at, reported)
    }

    companion object {
        /** The most the depth chip shows. */
        const val MAX_DEPTH = 99
    }
}
