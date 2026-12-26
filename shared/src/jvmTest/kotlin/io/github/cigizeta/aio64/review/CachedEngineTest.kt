package io.github.cigizeta.aio64.review

import io.github.cigizeta.aio64.engine.InfoLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CachedEngineTest {
    private class CountingEngine : ReviewEngine {
        var searches = 0
        var cancelled = false
        override val name = "Counting"
        override fun search(fen: String, depth: Int, searchmoves: List<String>?): InfoLine? {
            searches++
            if (cancelled) return null
            return InfoLine(1, 20, 35, null, List(12) { "a2a3" })
        }
        override fun cancel() { cancelled = true }
        override fun close() {}
    }

    /** A store in memory, answering as the database does. */
    private class MemoryStore : EvalStore {
        val rows = mutableMapOf<Triple<String, String, Int>, Eval>()
        override fun eval(key: String, depth: Int, moves: String) =
            rows.filterKeys { it.first == key && it.second == moves && it.third >= depth }.maxByOrNull { it.key.third }?.value
        override fun saveEval(key: String, depth: Int, moves: String, eval: Eval) { rows[Triple(key, moves, depth)] = eval }
    }

    private val fen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

    @Test
    fun aPositionIsSearchedOnce() {
        val engine = CountingEngine()
        val store = MemoryStore()
        val cached = CachedEngine(engine, store)
        val shallow = 12
        val first = cached.search(fen, 16, null)
        // The same position at another move number, less deep.
        val again = cached.search(fen.replace(" 0 1", " 0 7"), shallow, null)
        assertEquals(1, engine.searches)
        assertEquals(35, again?.cp)
        assertEquals(first?.mate, again?.mate)
        assertEquals(CachedEngine.PV_PLIES, again?.pv?.size)
        // Deeper, or among other moves, it is searched again.
        cached.search(fen, 20, null)
        cached.search(fen, shallow, listOf("e2e4", "d2d4"))
        assertEquals(3, engine.searches)
        // The moves' order does not matter.
        cached.search(fen, shallow, listOf("d2d4", "e2e4"))
        assertEquals(3, engine.searches)
    }

    @Test
    fun aCancelledSearchIsNotSaved() {
        val engine = CountingEngine()
        val store = MemoryStore()
        val cached = CachedEngine(engine, store)
        cached.cancel()
        assertNull(cached.search(fen, 16, null))
        assertEquals(0, store.rows.size)
    }
}
