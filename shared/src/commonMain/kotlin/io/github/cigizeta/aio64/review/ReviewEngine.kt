package io.github.cigizeta.aio64.review

import io.github.cigizeta.aio64.engine.InfoLine

/**
 * The engine a review runs on: its own process, apart from the board's,
 * with one thread, 16 MB of hash, one line and WDL. Blocking: call off the
 * UI thread. Positions are searched one after another, the hash kept
 * between them.
 */
interface ReviewEngine {
    /** The name the engine reports, e.g. "Stockfish 19". */
    val name: String

    /**
     * Searches [fen] for [nodes] nodes, among [searchmoves] only when given
     * (UCI moves), and returns its final line, which carries the WDL. Null
     * when [cancel] was called, or when the engine sent no usable line.
     */
    fun search(fen: String, nodes: Long, searchmoves: List<String>? = null): InfoLine?

    /** Ends the search under way, if any; every later [search] returns
     * null at once. Callable from any thread. */
    fun cancel()

    fun close()
}

/** Starts a [ReviewEngine], or fails with an EngineException carrying a
 * plain message. Blocking. */
fun interface ReviewEngineLauncher {
    fun start(): ReviewEngine
}
