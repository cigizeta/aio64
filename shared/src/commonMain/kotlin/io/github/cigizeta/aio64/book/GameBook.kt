package io.github.cigizeta.aio64.book

import io.github.cigizeta.aio64.chess.Move
import io.github.cigizeta.aio64.chess.Position

/**
 * How people played one move from one position. [key] and [move] are
 * Polyglot's ([Polyglot.key], [Polyglot.encodeMove]). [games] counts every
 * game; [white], [draws] and [black] only those with a result.
 */
data class MoveCounts(
    val key: Long,
    val move: Int,
    val games: Int,
    val white: Int,
    val draws: Int,
    val black: Int,
) {
    /** White's wins, draws and Black's wins in percent of the games with a
     * result, adding up to exactly 100; empty when no game has one. */
    fun percents(): List<Int> {
        val results = listOf(white, draws, black)
        val total = results.sumOf { it.toLong() }
        if (total == 0L) return emptyList()
        // Rounded down, then what is missing to 100 goes to the largest remainders.
        val percents = results.map { (it * 100L / total).toInt() }.toMutableList()
        results.indices.sortedByDescending { results[it] * 100L % total }
            .take(100 - percents.sum())
            .forEach { percents[it]++ }
        return percents
    }
}

/** The sum of a position's moves, in the shape of one ([MoveCounts.move] is
 * meaningless). */
fun List<MoveCounts>.total() = MoveCounts(
    key = firstOrNull()?.key ?: 0,
    move = 0,
    games = sumOf { it.games },
    white = sumOf { it.white },
    draws = sumOf { it.draws },
    black = sumOf { it.black },
)

/** "863,790". */
fun grouped(number: Int): String = number.toString().reversed().chunked(3).joinToString(",").reversed()

class BookFormatException(message: String) : Exception(message)

/** The order of both books: by key (unsigned, as Polyglot's readers expect),
 * then the most played move first. */
val BOOK_ORDER: Comparator<MoveCounts> =
    compareBy<MoveCounts> { it.key.toULong() }.thenByDescending { it.games }.thenBy { it.move }

/** The size of a book file, or an exception when it would not fit in memory. */
internal fun bookSize(header: Int, entries: Int, entrySize: Int): Int {
    val size = header + entries.toLong() * entrySize
    require(size <= Int.MAX_VALUE - 8) { "The book has too many moves ($entries): raise the minimum of games." }
    return size.toInt()
}

/**
 * Aio64's own book of games, read from [data] (a whole file). The same moves
 * as the Polyglot book made with it, with results.
 *
 * Little-endian. Header: magic "A64B" (4), format version (2), reserved (2),
 * minimum of games for a move to enter (4), games counted (4), number of
 * entries (4). Entry, in [BOOK_ORDER]: key (8), move (2), games (4), White's
 * wins (4), draws (4), Black's wins (4).
 */
class GameBook(private val data: ByteArray) {
    private val entries: Int
    val minGames: Int
    val games: Int

    init {
        if (data.size < HEADER_SIZE || !data.copyOf(MAGIC.size).contentEquals(MAGIC)) {
            throw BookFormatException("Not an Aio64 book.")
        }
        val version = number(4, 2).toInt()
        if (version != FORMAT_VERSION) {
            throw BookFormatException("Book format $version is not supported (expected $FORMAT_VERSION).")
        }
        minGames = number(8, 4).toInt()
        games = number(12, 4).toInt()
        entries = number(16, 4).toInt()
        if (entries < 0 || HEADER_SIZE + entries.toLong() * ENTRY_SIZE != data.size.toLong()) {
            throw BookFormatException("Book size does not match its entry count.")
        }
    }

    /** The moves people played from [position], the most played first; empty
     * when it is not in the book. */
    fun moves(position: Position): List<Pair<Move, MoveCounts>> {
        val key = Polyglot.key(position)
        var low = 0
        var high = entries
        while (low < high) {
            val middle = (low + high) ushr 1
            if (keyAt(middle).toULong() < key.toULong()) low = middle + 1 else high = middle
        }
        if (low == entries || keyAt(low) != key) return emptyList()
        val legal = position.legalMoves.associateBy { Polyglot.encodeMove(position, it) }
        val found = mutableListOf<Pair<Move, MoveCounts>>()
        while (low < entries && keyAt(low) == key) {
            val counts = entry(low++)
            legal[counts.move]?.let { found += it to counts }
        }
        return found
    }

    private fun keyAt(index: Int): Long = number(HEADER_SIZE + index * ENTRY_SIZE, 8)

    private fun entry(index: Int): MoveCounts {
        val at = HEADER_SIZE + index * ENTRY_SIZE
        fun int(offset: Int, bytes: Int = 4) = number(at + offset, bytes).toInt()
        return MoveCounts(
            key = keyAt(index),
            move = int(8, 2),
            games = int(10),
            white = int(14),
            draws = int(18),
            black = int(22),
        )
    }

    private fun number(at: Int, bytes: Int): Long {
        var value = 0L
        for (i in bytes - 1 downTo 0) value = (value shl 8) or (data[at + i].toLong() and 0xFF)
        return value
    }

    companion object {
        /** 1 was the engine book's, 2 had the players' average rating. */
        const val FORMAT_VERSION = 3
        private const val HEADER_SIZE = 20
        private const val ENTRY_SIZE = 26
        private val MAGIC = "A64B".encodeToByteArray()

        /** The file's bytes. [moves] must be in [BOOK_ORDER]. */
        fun write(minGames: Int, games: Int, moves: List<MoveCounts>): ByteArray {
            val out = ByteArray(bookSize(HEADER_SIZE, moves.size, ENTRY_SIZE))
            var pos = MAGIC.size
            fun put(value: Long, bytes: Int) {
                for (i in 0 until bytes) out[pos++] = (value shr (8 * i)).toByte()
            }
            fun int(value: Int) = put(value.toLong(), 4)
            MAGIC.copyInto(out)
            put(FORMAT_VERSION.toLong(), 2)
            put(0, 2)
            int(minGames)
            int(games)
            int(moves.size)
            for (m in moves) {
                put(m.key, 8)
                put(m.move.toLong(), 2)
                int(m.games)
                int(m.white)
                int(m.draws)
                int(m.black)
            }
            return out
        }
    }
}
