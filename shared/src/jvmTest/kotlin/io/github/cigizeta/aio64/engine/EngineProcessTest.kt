package io.github.cigizeta.aio64.engine

import io.github.cigizeta.aio64.chess.START_FEN
import io.github.cigizeta.aio64.settings.EngineOptions
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Runs the real bundled Stockfish, fetched by the build (`fetchStockfish`)
 * and passed in the `aio64.stockfish` system property. Windows only: the
 * fetched binary is the Windows one.
 */
class EngineProcessTest {
    private val stockfish: File? = System.getProperty("aio64.stockfish")?.let(::File)
    private val windows = System.getProperty("os.name").startsWith("Windows")

    @Test
    fun reachesTheDepthLimitWithTheAskedLines() {
        if (!windows) return
        val exe = assertNotNullFile(stockfish)
        val lines = 2
        val depth = 20
        val reached = CountDownLatch(1)
        var last: List<InfoLine> = emptyList()
        val engine = EngineProcess.start(exe, EngineOptions(lines, depth, threads = 1)) { fen, info ->
            assertEquals(START_FEN, fen)
            last = info
            if (info.size == lines && info.all { it.depth == depth }) reached.countDown()
        }
        try {
            assertTrue(engine.name.startsWith("Stockfish 19"), "engine name: ${engine.name}")
            engine.analyze(START_FEN)
            assertTrue(reached.await(60, TimeUnit.SECONDS), "depth $depth with $lines lines not reached; last: $last")
        } finally {
            engine.close()
        }
    }

    @Test
    fun returningToAFinishedPositionSearchesNothing() {
        if (!windows) return
        val exe = assertNotNullFile(stockfish)
        val depth = 20
        val other = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1"
        val reached = CountDownLatch(1)
        val otherStarted = CountDownLatch(1)
        val startLines = AtomicInteger()
        val otherLines = AtomicInteger()
        val engine = EngineProcess.start(exe, EngineOptions(1, depth, threads = 1)) { fen, info ->
            if (fen == START_FEN) {
                startLines.incrementAndGet()
                if (info.all { it.depth == depth }) reached.countDown()
            } else {
                otherLines.incrementAndGet()
                otherStarted.countDown()
            }
        }
        try {
            engine.analyze(START_FEN)
            assertTrue(reached.await(60, TimeUnit.SECONDS), "depth $depth not reached")
            // The search ends (bestmove) just after its last line.
            Thread.sleep(500)
            val searched = startLines.get()
            engine.analyze(other)
            assertTrue(otherStarted.await(10, TimeUnit.SECONDS), "the other position was not searched")
            engine.analyze(START_FEN)
            Thread.sleep(500)
            val otherSearched = otherLines.get()
            Thread.sleep(500)
            assertEquals(searched, startLines.get(), "the finished position was searched again")
            assertEquals(otherSearched, otherLines.get(), "the other position's search went on")
        } finally {
            engine.close()
        }
    }

    @Test
    fun aReviewsSearchStopsAtItsDepthAndGivesTheBoardItsLinesBack() {
        if (!windows) return
        val exe = assertNotNullFile(stockfish)
        val twoLines = CountDownLatch(1)
        val engine = EngineProcess.start(exe, EngineOptions(lines = 2, depth = 20, threads = 1)) { _, info ->
            if (info.size == 2) twoLines.countDown()
        }
        try {
            val review = engine.reviewEngine()
            val shallow = review.search(START_FEN, depth = 8)
            // The depth binds the main thread; the line may be the other
            // one's, a little deeper.
            assertTrue(shallow != null && shallow.depth in 8..20, "the depth did not stop the search: $shallow")
            engine.analyze(START_FEN)
            assertTrue(twoLines.await(30, TimeUnit.SECONDS), "the board did not get its two lines back")
        } finally {
            engine.close()
        }
    }

    @Test
    fun onlyAnEngineThatEndsByItselfIsReportedDead() {
        if (!windows) return
        val exe = assertNotNullFile(stockfish)
        val before = ProcessHandle.current().children().map { it.pid() }.toList()
        val died = CountDownLatch(1)
        val engine = EngineProcess.start(exe, EngineOptions(1, 20, 1), onDied = { died.countDown() }) { _, _ -> }
        assertTrue(engine.alive)
        ProcessHandle.current().children().filter { it.pid() !in before }.forEach { it.destroyForcibly() }
        assertTrue(died.await(10, TimeUnit.SECONDS), "its end was not reported")
        assertFalse(engine.alive)
        assertNull(engine.reviewEngine().search(START_FEN, depth = 5))
        engine.close()

        val closed = CountDownLatch(1)
        EngineProcess.start(exe, EngineOptions(1, 20, 1), onDied = { closed.countDown() }) { _, _ -> }.close()
        assertFalse(closed.await(1, TimeUnit.SECONDS), "closed on purpose, reported dead")
    }

    @Test
    fun aReviewsSearchDoesNotWaitForASilentEngine() {
        if (!windows) return
        val exe = assertNotNullFile(stockfish)
        // Any real search is silent for a millisecond before depth 40.
        val engine = EngineProcess.start(exe, EngineOptions(1, 20, 1), silenceMs = 1) { _, _ -> }
        try {
            assertFailsWith<EngineException> { engine.reviewEngine().search(START_FEN, depth = 40) }
            assertTrue(engine.lastLines.size in 1..20, "last lines: ${engine.lastLines}")
        } finally {
            engine.close()
        }
    }

    @Test
    fun missingExecutableGivesAPlainMessage() {
        val e = assertFailsWith<EngineException> {
            EngineProcess.start(File("no-such-stockfish.exe"), EngineOptions(3, 20, 1)) { _, _ -> }
        }
        assertTrue(e.message!!.contains("reinstall Aio64"))
    }

    private fun assertNotNullFile(file: File?): File {
        assertTrue(file != null && file.isFile, "Stockfish not found; run through Gradle (aio64.stockfish = $file)")
        return file
    }
}
