package io.github.cigizeta.aio64.engine

import io.github.cigizeta.aio64.chess.Position
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class FakeAnalyzerTest {
    private val start = Position.start().fen

    // White mates at once: Qh5xf7 (the scholar's mate).
    private val scholar = "r1bqkbnr/pppp1ppp/2n5/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4"

    private class Recorder {
        val reports = mutableListOf<Pair<String, List<InfoLine>>>()
        fun record(fen: String, lines: List<InfoLine>) {
            reports += fen to lines
        }
        val last get() = reports.last().second
    }

    private fun analyzer(lines: Int = 3, recorder: Recorder = Recorder()) =
        FakeAnalyzer(lines, recorder::record, autoTick = false) to recorder

    @Test
    fun theSamePositionGivesTheSameLines() {
        val a = FakeSearch(Position.start(), 3)
        val b = FakeSearch(Position.start(), 3)
        repeat(5) { assertEquals(a.step(it + 1), b.step(it + 1)) }
    }

    @Test
    fun asManyLinesAsAskedForAndLegal() {
        for (n in 3..5) {
            val lines = FakeSearch(Position.start(), n).step(1)
            assertEquals(n, lines.size)
            assertEquals((1..n).toList(), lines.map { it.multipv })
            for (line in lines) {
                var p = Position.start()
                for (uci in line.pv) p = p.play(assertNotNull(p.moveFromUci(uci), "$uci is legal"))
            }
        }
    }

    @Test
    fun theDepthRisesOnePerTickAndStopsAt99() {
        val (engine, recorder) = analyzer()
        engine.analyze(start)
        repeat(120) { engine.tick() }
        assertEquals((1..99).toList(), recorder.reports.map { it.second.first().depth })
        // Finished: the same position again does nothing.
        engine.analyze(start)
        engine.tick()
        assertEquals(99, recorder.reports.size)
    }

    @Test
    fun mateInOneIsReported() {
        val lines = FakeSearch(Position.fromFen(scholar)!!, 99).step(1)
        assertEquals(1, lines.first().mate)
        assertEquals("h5f7", lines.first().pv.first())
    }

    @Test
    fun stopEndsTheSearchAndAnalyzeStartsItAgain() {
        val (engine, recorder) = analyzer()
        engine.analyze(start)
        engine.tick()
        engine.stop()
        engine.tick()
        assertEquals(1, recorder.reports.size)
        engine.analyze(start)
        engine.tick()
        assertEquals(1, recorder.last.first().depth, "a stopped search starts again")
    }

    @Test
    fun anotherPositionStartsFromDepthOne() {
        val (engine, recorder) = analyzer()
        engine.analyze(start)
        repeat(3) { engine.tick() }
        engine.analyze(scholar)
        engine.tick()
        assertEquals(scholar, recorder.reports.last().first)
        assertEquals(1, recorder.last.first().depth)
    }

    @Test
    fun freezePausesTheThread() {
        val recorder = Recorder()
        val engine = FakeAnalyzer(3, recorder::record, periodMs = 5)
        try {
            assertTrue(engine.freeze())
            engine.analyze(start)
            Thread.sleep(60)
            assertTrue(recorder.reports.isEmpty(), "frozen: no step")
            engine.thaw()
            Thread.sleep(200)
            assertTrue(recorder.reports.isNotEmpty(), "thawed: it goes on")
        } finally {
            engine.close()
        }
    }
}
