package io.github.cigizeta.aio64.review

import io.github.cigizeta.aio64.engine.InfoLine
import io.github.cigizeta.aio64.engine.Wdl
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CachedEngineTest {
    private class CountingEngine : ReviewEngine {
        var searches = 0
        var cancelled = false
        override val name = "Counting"
        override fun search(fen: String, nodes: Long, searchmoves: List<String>?): InfoLine? {
            searches++
            if (cancelled) return null
            return InfoLine(1, 20, 0, null, List(12) { "a2a3" }, Wdl(300, 600, 100))
        }
        override fun cancel() { cancelled = true }
        override fun close() {}
    }

    /** A store in memory, answering as the database does. */
    private class MemoryStore : EvalStore {
        val rows = mutableMapOf<Triple<String, String, Long>, Eval>()
        override fun eval(key: String, nodes: Long, moves: String) =
            rows.filterKeys { it.first == key && it.second == moves && it.third >= nodes }.maxByOrNull { it.key.third }?.value
        override fun saveEval(key: String, nodes: Long, moves: String, eval: Eval) { rows[Triple(key, moves, nodes)] = eval }
    }

    private val fen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

    @Test
    fun aPositionIsSearchedOnce() {
        val engine = CountingEngine()
        val store = MemoryStore()
        val cached = CachedEngine(engine, store)
        val first = cached.search(fen, 2_000_000, null)
        // The same position at another move number, a smaller budget.
        val again = cached.search(fen.replace(" 0 1", " 0 7"), 1_000_000, null)
        assertEquals(1, engine.searches)
        assertEquals(first?.wdl, again?.wdl)
        assertEquals(CachedEngine.PV_PLIES, again?.pv?.size)
        // A larger budget, or other moves, search again.
        cached.search(fen, 4_000_000, null)
        cached.search(fen, 1_000_000, listOf("e2e4", "d2d4"))
        assertEquals(3, engine.searches)
        // The moves' order does not matter.
        cached.search(fen, 1_000_000, listOf("d2d4", "e2e4"))
        assertEquals(3, engine.searches)
    }

    @Test
    fun aCancelledSearchIsNotSaved() {
        val engine = CountingEngine()
        val store = MemoryStore()
        val cached = CachedEngine(engine, store)
        cached.cancel()
        assertNull(cached.search(fen, 2_000_000, null))
        assertEquals(0, store.rows.size)
    }
}
