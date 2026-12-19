package io.github.cigizeta.aio64.bookgen

import io.github.cigizeta.aio64.book.BOOK_ORDER
import io.github.cigizeta.aio64.book.MoveCounts
import io.github.cigizeta.aio64.book.Polyglot
import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.chess.moveFromSan
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicIntegerArray
import java.util.concurrent.atomic.AtomicReference

/** The moves at least the minimum of games played, in the books' order, and
 * what happened to the collection's games. */
class Counted(
    val moves: List<MoveCounts>,
    /** Games counted, whole or up to an unreadable move ([cut]). */
    val games: Int,
    val cut: Int,
    val otherStart: Int,
    val variants: Int,
)

/**
 * Counts the moves of a collection. A large one has far more different moves
 * than fit in memory, nearly all played once or twice, so it is read twice.
 * First every move increments a small counter in a table of fixed size;
 * different moves may share a counter, which can then only say too much.
 * Then the moves whose counter reached the minimum are counted exactly, and
 * those below it dropped: the result is exact, whatever the table's size.
 *
 * A game counts once for a move from a position, however often the position
 * repeats in it.
 *
 * @param games calls its argument with every game, in the same way each time.
 * @param tableBits the table has 2^tableBits counters of one byte.
 * @param progress called now and then with the pass (1 or 2) and the games read so far.
 * @param finished called at the end of each pass (1 and 2) with the games read.
 */
fun count(
    minGames: Int,
    tableBits: Int = 28,
    progress: (Int, Int) -> Unit = { _, _ -> },
    finished: (Int, Int) -> Unit = { _, _ -> },
    games: ((RawGame) -> Unit) -> Unit,
): Counted {
    val table = SmallCounters(tableBits)
    val read = inParallel(games, { progress(1, it) }) { game ->
        if (!game.isVariant && !game.isOtherStart) follow(game) { move, _ -> table.add(move.hash) }
    }
    finished(1, read)

    val enough = minGames.coerceAtMost(SmallCounters.MAX)
    val tallies = ConcurrentHashMap<PlayedMove, Tally>()
    val counted = AtomicInteger()
    val cut = AtomicInteger()
    val otherStart = AtomicInteger()
    val variants = AtomicInteger()
    val readAgain = inParallel(games, { progress(2, it) }) { game ->
        when {
            game.isVariant -> variants.incrementAndGet()
            game.isOtherStart -> otherStart.incrementAndGet()
            else -> {
                counted.incrementAndGet()
                val whole = follow(game) { move, mover ->
                    if (table[move.hash] >= enough) {
                        tallies.computeIfAbsent(move) { Tally() }
                            .add(game.result, if (mover == Color.WHITE) game.whiteElo else game.blackElo)
                    }
                }
                if (!whole) cut.incrementAndGet()
            }
        }
    }
    finished(2, readAgain)
    val moves = tallies.entries.filter { it.value.games >= minGames }.map { (move, tally) -> tally.of(move) }
    return Counted(moves.sortedWith(BOOK_ORDER), counted.get(), cut.get(), otherStart.get(), variants.get())
}

/** A move from a position, both as Polyglot writes them. */
private data class PlayedMove(val key: Long, val move: Int) {
    /** Both mixed, so that a position's moves spread over the whole table. */
    val hash: Long
        get() {
            val h = (key xor move * -0x61c8864680b583ebL) * -0x4b47d0c5a7e4c3a3L
            return h xor (h ushr 32)
        }
}

private class Tally {
    var games = 0
        private set
    private var white = 0
    private var draws = 0
    private var black = 0
    private var rated = 0
    private var ratings = 0L

    @Synchronized
    fun add(result: Result?, rating: Int?) {
        games++
        when (result) {
            Result.WHITE -> white++
            Result.DRAW -> draws++
            Result.BLACK -> black++
            null -> {}
        }
        if (rating != null) {
            rated++
            ratings += rating
        }
    }

    fun of(move: PlayedMove) = MoveCounts(
        move.key, move.move, games, white, draws, black, rated,
        rating = if (rated == 0) 0 else ((ratings + rated / 2) / rated).toInt(),
    )
}

/** Byte-sized counters that stop at [MAX], safe to increment from several
 * threads. Four share an integer, the smallest the JVM updates atomically. */
private class SmallCounters(bits: Int) {
    private val mask = (1L shl bits) - 1
    private val cells = AtomicIntegerArray(1 shl (bits - 2))

    operator fun get(hash: Long): Int {
        val index = hash and mask
        return (cells.get((index shr 2).toInt()) ushr shift(index)) and MAX
    }

    fun add(hash: Long) {
        val index = hash and mask
        val cell = (index shr 2).toInt()
        val shift = shift(index)
        while (true) {
            val old = cells.get(cell)
            if ((old ushr shift) and MAX == MAX) return
            if (cells.compareAndSet(cell, old, old + (1 shl shift))) return
        }
    }

    private fun shift(index: Long) = (index and 3).toInt() * 8

    companion object {
        const val MAX = 255
    }
}

/** Plays the game, calling [visit] once for each different move from each
 * position, with the side that played it. False when it stopped at a move
 * that cannot be read or is illegal. */
private fun follow(game: RawGame, visit: (PlayedMove, Color) -> Unit): Boolean {
    val seen = HashSet<PlayedMove>()
    var position = START
    for (san in game.moves) {
        val move = position.moveFromSan(san) ?: return false
        val played = PlayedMove(Polyglot.key(position), Polyglot.encodeMove(position, move))
        if (seen.add(played)) visit(played, position.sideToMove)
        position = position.play(move)
    }
    return true
}

private val START = Position.start()
private const val BATCH = 250

/** One thread reads the games, all the processor's cores [work] on them.
 * Returns how many there were. */
private fun inParallel(games: ((RawGame) -> Unit) -> Unit, progress: (Int) -> Unit, work: (RawGame) -> Unit): Int {
    val cores = Runtime.getRuntime().availableProcessors()
    val pool = Executors.newFixedThreadPool(cores)
    // Reading waits here when it gets too far ahead, or the whole file would pile up in memory.
    val room = Semaphore(cores * 4)
    val failure = AtomicReference<Throwable?>()
    var batch = ArrayList<RawGame>(BATCH)
    var read = 0

    fun send() {
        failure.get()?.let { throw it }
        val mine = batch
        batch = ArrayList(BATCH)
        room.acquire()
        pool.execute {
            try {
                mine.forEach(work)
            } catch (e: Throwable) {
                failure.compareAndSet(null, e)
            } finally {
                room.release()
            }
        }
        read += mine.size
        progress(read)
    }

    try {
        games { game ->
            batch.add(game)
            if (batch.size == BATCH) send()
        }
        if (batch.isNotEmpty()) send()
    } finally {
        pool.shutdown()
        pool.awaitTermination(Long.MAX_VALUE, TimeUnit.NANOSECONDS)
    }
    failure.get()?.let { throw it }
    return read
}
