package io.github.cigizeta.aio64.review

import io.github.cigizeta.aio64.engine.InfoLine

/**
 * The engine a review runs on: the board's own Stockfish, borrowed (one
 * Stockfish at a time), with two threads and one line whatever the user's
 * options (developer, 2026-12-25). Blocking: call off the UI thread.
 * Positions are searched one after another, the hash kept between them.
 */
interface ReviewEngine {
    /** The name the engine reports, e.g. "Stockfish 19". */
    val name: String

    /**
     * Searches [fen] to [depth], among [searchmoves] only when given
     * (UCI moves), and returns its final line. Null when [cancel] was
     * called, or when the engine's process ended. Fails with an
     * EngineException when the engine sent no usable line, or went silent.
     */
    fun search(fen: String, depth: Int,searchmoves: List<String>? = null): InfoLine?

    /** Ends the search under way, if any; every later [search] returns
     * null at once. Callable from any thread. */
    fun cancel()

    fun close()
}
