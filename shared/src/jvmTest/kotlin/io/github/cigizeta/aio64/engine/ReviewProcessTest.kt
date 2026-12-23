package io.github.cigizeta.aio64.engine

import io.github.cigizeta.aio64.chess.START_FEN
import java.io.File
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Runs the real bundled Stockfish, as EngineProcessTest does. Windows only. */
class ReviewProcessTest {
    private val stockfish: File? = System.getProperty("aio64.stockfish")?.let(::File)
    private val windows = System.getProperty("os.name").startsWith("Windows")

    private fun engine(): ReviewProcess {
        val exe = stockfish
        assertTrue(exe != null && exe.isFile, "Stockfish not found; run through Gradle (aio64.stockfish = $exe)")
        return ReviewProcess.start(exe)
    }

    @Test
    fun aSearchReturnsItsLineWithWdl() {
        if (!windows) return
        val e = engine()
        try {
            val line = assertNotNull(e.search(START_FEN, 100_000))
            val wdl = assertNotNull(line.wdl, "no WDL: $line")
            assertEquals(1000, wdl.w + wdl.d + wdl.l)
            assertTrue(line.pv.isNotEmpty())
        } finally {
            e.close()
        }
    }

    @Test
    fun searchmovesKeepsToTheGivenMoves() {
        if (!windows) return
        val e = engine()
        try {
            val line = assertNotNull(e.search(START_FEN, 50_000, listOf("a2a3", "h2h3")))
            assertTrue(line.pv.first() in setOf("a2a3", "h2h3"), "pv: ${line.pv}")
        } finally {
            e.close()
        }
    }

    @Test
    fun aMateIsAllWins() {
        if (!windows) return
        val e = engine()
        try {
            val line = assertNotNull(e.search("6k1/5ppp/8/8/8/8/8/R5K1 w - - 0 1", 50_000))
            assertEquals(1, line.mate)
            assertEquals(Wdl.WON, line.wdl)
        } finally {
            e.close()
        }
    }

    @Test
    fun cancelEndsTheSearchAndEveryLaterOne() {
        if (!windows) return
        val e = engine()
        try {
            thread {
                Thread.sleep(300)
                e.cancel()
            }
            val started = System.nanoTime()
            // Far more nodes than 300 ms allow.
            assertNull(e.search(START_FEN, 2_000_000_000))
            assertTrue(System.nanoTime() - started < 10_000_000_000, "cancel did not end the search")
            assertNull(e.search(START_FEN, 1_000))
        } finally {
            e.close()
        }
    }

    @Test
    fun missingExecutableGivesAPlainMessage() {
        val e = assertFailsWith<EngineException> { ReviewProcess.start(File("no-such-stockfish.exe")) }
        assertTrue(e.message!!.contains("reinstall Aio64"))
    }
}
