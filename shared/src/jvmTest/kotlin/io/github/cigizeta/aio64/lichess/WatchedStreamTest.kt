package io.github.cigizeta.aio64.lichess

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.chess.START_FEN
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A watched game read from its stream. */
class WatchedStreamTest {
    private val players = """"players":{"white":{"user":{"name":"BotA","title":"BOT","id":"bota"},"rating":2900},""" +
        """"black":{"user":{"name":"BotB","title":"BOT","id":"botb"},"rating":2800}}"""
    private val first = """{"id":"g1","variant":{"key":"standard"},"speed":"bullet","rated":true,$players,"extra":1}"""
    private fun last(status: String, winner: String? = null) =
        """{"id":"g1","speed":"bullet","rated":true,"status":{"id":30,"name":"$status"},""" +
            (winner?.let { """"winner":"$it",""" } ?: "") + "$players}"

    /** The lines for the start and [moves], a second off the mover's clock
     * for each. */
    private fun steps(vararg moves: String): List<String> {
        var position = Position.fromFen(START_FEN)!!
        val clocks = intArrayOf(60, 60)
        val lines = mutableListOf("""{"fen":"${position.fen}","wc":60,"bc":60}""")
        for ((i, uci) in moves.withIndex()) {
            position = position.play(position.moveFromUci(uci)!!)
            clocks[i % 2]--
            lines += """{"fen":"${position.fen}","lm":"$uci","wc":${clocks[0]},"bc":${clocks[1]}}"""
        }
        return lines
    }

    private fun read(lines: List<String>) = WatchedReader("g1").also { r -> lines.forEach(r::read) }.state

    @Test
    fun aWholeGame() {
        val state = read(listOf(first) + steps("e2e4", "e7e5") + last("resign", "black"))
        assertEquals("Rated bullet game", state.event)
        assertTrue(state.betweenBots)
        assertEquals("BotA" to 2900, state.players?.white?.let { it.name to it.rating })
        assertEquals(listOf("e2e4", "e7e5"), state.moves)
        assertEquals(listOf(GameClocks(60, 60), GameClocks(59, 60), GameClocks(59, 59)), state.clocks)
        assertEquals(GameEnding("resign", Color.BLACK), state.ending)
        assertEquals(GameEnding("draw", null), read(steps("e2e4") + last("draw")).ending)
    }

    @Test
    fun theFirstLineDoesNotEndTheGame() {
        assertNull(read(listOf(first)).ending)
        assertNull(read(listOf(last("started")) + steps("e2e4")).ending)
        // Were it to carry the final status, the moves would still be read.
        assertEquals(listOf("e2e4"), read(listOf(last("draw")) + steps("e2e4")).moves)
    }

    @Test
    fun anAbortedGameEndsWithOrWithoutAMove() {
        val aborted = GameEnding("aborted", null)
        // No position at all, the start alone, one move.
        assertEquals(aborted, read(listOf(first, last("aborted"))).ending)
        assertEquals(aborted, read(listOf(first) + steps() + last("aborted")).ending)
        assertEquals(aborted, read(listOf(first) + steps("e2e4") + last("aborted")).ending)
    }

    @Test
    fun aGameAbortedBeforeAnyMoveIsNotWatchedAgain() = runBlocking {
        val api = StreamApi(listOf(FakeStream(listOf(first, last("aborted")), ends = true)))
        val states = mutableListOf<WatchedState>()
        withTimeout(5_000) { TvGames(api, Dispatchers.IO).watch("g1") { states += it } }
        assertEquals(1, api.opened.value)
        assertEquals("aborted", states.last().ending?.status)
    }

    @Test
    fun aSilentStreamIsGivenUpSoonerUntilBothHaveMoved() {
        val service = TvGames(StreamApi(emptyList()), Dispatchers.IO)
        assertEquals(60_000L, service.longestThinkMillis(WatchedState("g1", clocks = listOf(GameClocks(600, 600)))))
        assertEquals(60_000L, service.longestThinkMillis(read(steps("e2e4"))))
        // 60 seconds on the clocks at first, and a minute more.
        assertEquals(119_000L, service.longestThinkMillis(read(steps("e2e4", "e7e5"))))
    }

    @Test
    fun whatTellsNothingIsIgnored() {
        val reader = WatchedReader("g1")
        assertFalse(reader.read("{}"))
        assertFalse(reader.read("not JSON"))
        steps("e2e4").forEach(reader::read)
        // The last move told twice.
        assertFalse(reader.read(steps("e2e4").last()))
        assertEquals(listOf("e2e4"), reader.state.moves)
    }

    @Test
    fun aLostMoveIsNoticed() {
        val lines = steps("e2e4", "e7e5", "g1f3")
        assertFailsWith<LichessException> { read(lines - lines[2]) }
        // Legal by itself, but the position shows that two were lost.
        val longer = steps("e2e4", "e7e5", "g1f3", "b8c6", "d2d4")
        assertFailsWith<LichessException> { read(longer - longer[3] - longer[4]) }
    }

    @Test
    fun aPromotionWithoutItsPieceIsTakenFromThePosition() {
        val moves = arrayOf("a2a4", "b7b5", "a4b5", "a7a6", "b5a6", "c8b7", "a6b7", "h7h6", "b7a8n")
        val lines = steps(*moves).map { it.replace("b7a8n", "b7a8") }
        assertEquals(moves.toList(), read(lines).moves)
    }

    /** Sends [lines], then stays silent until closed, or ends. */
    private class FakeStream(lines: List<String>, private val ends: Boolean) : LineStream {
        private val rest = LinkedBlockingQueue(lines)
        private val closed = CountDownLatch(1)
        val isClosed get() = closed.count == 0L
        override fun next(): String? = rest.poll() ?: run {
            if (!ends) closed.await()
            null
        }
        override fun close() = closed.countDown()
    }

    private class StreamApi(private val streams: List<FakeStream>) : TvApi {
        val opened = MutableStateFlow(0)
        override fun user(username: String) = error("not asked")
        override fun nowPlaying(usernames: List<String>) = error("not asked")
        override fun gamePlayers(gameIds: List<String>) = error("not asked")
        override fun watchStream(gameId: String): LineStream = streams[opened.value].also { opened.value++ }
    }

    @Test
    fun aStreamThatStopsIsOpenedAgainUntilLichessSaysItIsOver() = runBlocking {
        val api = StreamApi(
            listOf(
                FakeStream(listOf(first) + steps("e2e4", "e7e5"), ends = true),
                FakeStream(listOf(first) + steps("e2e4", "e7e5", "g1f3") + last("resign", "white"), ends = false),
            ),
        )
        val states = mutableListOf<WatchedState>()
        // Longer than the 5 seconds before a stream is opened again.
        withTimeout(20_000) { TvGames(api, Dispatchers.IO).watch("g1") { states += it } }
        assertEquals(2, api.opened.value)
        assertEquals(listOf("e2e4", "e7e5", "g1f3"), states.last().moves)
        assertEquals(GameEnding("resign", Color.WHITE), states.last().ending)
        assertEquals(1, states.count { it.ending != null })
    }

    @Test
    fun leavingTheBoardClosesTheStream() = runBlocking {
        val stream = FakeStream(listOf(first) + steps("e2e4"), ends = false)
        val moves = MutableStateFlow(0)
        val watching = launch { TvGames(StreamApi(listOf(stream)), Dispatchers.IO).watch("g1") { moves.value = it.moves.size } }
        withTimeout(5_000) {
            moves.first { it == 1 }
            assertFalse(stream.isClosed)
            watching.cancelAndJoin()
        }
        assertTrue(stream.isClosed)
    }

    @Test
    fun aStreamThatOnlyKeepsAliveIsGivenUp() = runBlocking {
        // Keep-alive lines without end, never a position.
        val closed = CountDownLatch(1)
        val stream = object : LineStream {
            override fun next(): String? {
                Thread.sleep(5)
                return if (closed.count == 0L) null else ""
            }
            override fun close() = closed.countDown()
        }
        val opened = System.nanoTime()
        fun age() = (System.nanoTime() - opened) / 1_000_000
        var drops = 0
        val following = launch {
            followStream(
                io = Dispatchers.IO,
                now = ::age,
                silenceMillis = 100,
                open = { stream },
                isDead = { age() > 300 },
                onDrop = { drops++ },
                wait = { throw CancellationException("seen enough") },
            ) { false }
        }
        withTimeout(5_000) { following.join() }
        assertEquals(1, drops)
        assertEquals(0L, closed.count)
    }

    @Test
    fun theWaitsGrowUntilAStreamIsOfUse() = runBlocking {
        val waits = mutableListOf<Long>()
        val useful = ArrayDeque(listOf(true, false, false, true))
        launch {
            followStream(
                io = Dispatchers.IO,
                now = { 0L },
                silenceMillis = 60_000,
                open = { ListLineStream(emptyList()) },
                wasUseful = { useful.removeFirst() },
                wait = {
                    waits += it
                    if (useful.isEmpty()) throw CancellationException("seen enough")
                    delay(1)
                },
            ) { false }
        }.join()
        assertEquals(listOf(5_000L, 10_000L, 20_000L, 5_000L), waits)
    }
}
