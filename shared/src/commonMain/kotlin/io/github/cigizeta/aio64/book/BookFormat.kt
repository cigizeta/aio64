package io.github.cigizeta.aio64.book

import io.github.cigizeta.aio64.chess.Move
import io.github.cigizeta.aio64.chess.PieceType

/**
 * One book move: from the position with Zobrist [key] (Aio64's
 * `Position.zobrist`), [move] leads to a position Stockfish evaluated at
 * [depth] as [eval], from White's side (as the engine panel shows scores).
 */
data class BookEntry(val key: Long, val move: Move, val eval: BookEval, val depth: Int)

/** An evaluation from White's side: centipawns, or mate in N (positive:
 * White mates; negative: Black mates; never 0: a book move that mates at
 * once is mate in 1 for the side that played it). */
sealed interface BookEval {
    data class Cp(val cp: Int) : BookEval
    data class Mate(val moves: Int) : BookEval
}

/** What a book says about itself. */
data class BookHeader(val bookVersion: Int, val depth: Int, val stockfish: String)

class BookFormatException(message: String) : Exception(message)

/**
 * Aio64's book file, an engine book (no game data): a header, then 16-byte
 * entries sorted by key then move. Little-endian.
 *
 * Header: magic "A64B" (4), format version (2), book version (2), depth
 * (1), reserved (3), Stockfish version as length (2) and UTF-8 bytes,
 * entry count (4).
 *
 * Entry: key (8), move (2: from 6 bits, to 6 bits, promotion 3 bits as
 * 0 none, 1 knight, 2 bishop, 3 rook, 4 queen), evaluation (2, signed:
 * centipawns within +-[MAX_CP], mates as +-([MATE] - N)), depth (1),
 * reserved (3).
 */
object BookFormat {
    const val FORMAT_VERSION = 1
    const val ENTRY_SIZE = 16
    const val MAX_CP = 30_000
    const val MATE = 32_000
    private val MAGIC = "A64B".encodeToByteArray()
    private val PROMOTIONS = listOf(null, PieceType.KNIGHT, PieceType.BISHOP, PieceType.ROOK, PieceType.QUEEN)

    fun write(header: BookHeader, entries: List<BookEntry>): ByteArray {
        val sorted = entries.sortedWith(compareBy<BookEntry> { it.key }.thenBy { encodeMove(it.move) })
        val sf = header.stockfish.encodeToByteArray()
        val out = Bytes(4 + 2 + 2 + 1 + 3 + 2 + sf.size + 4 + sorted.size * ENTRY_SIZE)
        out.bytes(MAGIC)
        out.u16(FORMAT_VERSION)
        out.u16(header.bookVersion)
        out.u8(header.depth)
        out.bytes(ByteArray(3))
        out.u16(sf.size)
        out.bytes(sf)
        out.i32(sorted.size)
        for (e in sorted) {
            out.i64(e.key)
            out.u16(encodeMove(e.move))
            out.u16(encodeEval(e.eval) and 0xFFFF)
            out.u8(e.depth)
            out.bytes(ByteArray(3))
        }
        return out.array
    }

    /** The header, and where the entries start and how many there are. */
    fun readHeader(data: ByteArray): Triple<BookHeader, Int, Int> {
        val r = Reader(data)
        if (data.size < 18 || !r.bytes(4).contentEquals(MAGIC)) throw BookFormatException("Not an Aio64 book.")
        val format = r.u16()
        if (format != FORMAT_VERSION) throw BookFormatException("Book format $format is not supported (expected $FORMAT_VERSION).")
        val bookVersion = r.u16()
        val depth = r.u8()
        r.skip(3)
        val sf = r.bytes(r.u16()).decodeToString()
        val count = r.i32()
        if (count < 0 || r.pos + count.toLong() * ENTRY_SIZE != data.size.toLong()) {
            throw BookFormatException("Book size does not match its entry count.")
        }
        return Triple(BookHeader(bookVersion, depth, sf), r.pos, count)
    }

    /** The [index]th entry of a book whose entries start at [start]. */
    fun entry(data: ByteArray, start: Int, index: Int): BookEntry {
        val r = Reader(data, start + index * ENTRY_SIZE)
        val key = r.i64()
        val move = decodeMove(r.u16())
        val raw = r.u16().toShort().toInt()
        val depth = r.u8()
        return BookEntry(key, move, decodeEval(raw), depth)
    }

    /** Just the key of the [index]th entry, for binary search. */
    fun key(data: ByteArray, start: Int, index: Int): Long = Reader(data, start + index * ENTRY_SIZE).i64()

    fun read(data: ByteArray): Pair<BookHeader, List<BookEntry>> {
        val (header, start, count) = readHeader(data)
        return header to List(count) { entry(data, start, it) }
    }

    fun encodeMove(move: Move): Int {
        val promo = PROMOTIONS.indexOf(move.promotion).also { require(it >= 0) { "bad promotion: $move" } }
        return move.from or (move.to shl 6) or (promo shl 12)
    }

    fun decodeMove(bits: Int): Move {
        val promo = (bits shr 12) and 7
        if (promo >= PROMOTIONS.size) throw BookFormatException("Bad promotion in a book move.")
        return Move(bits and 63, (bits shr 6) and 63, PROMOTIONS[promo])
    }

    fun encodeEval(eval: BookEval): Int = when (eval) {
        is BookEval.Cp -> eval.cp.coerceIn(-MAX_CP, MAX_CP)
        is BookEval.Mate -> {
            require(eval.moves != 0 && kotlin.math.abs(eval.moves) < MATE - MAX_CP) { "bad mate: ${eval.moves}" }
            if (eval.moves > 0) MATE - eval.moves else -MATE - eval.moves
        }
    }

    fun decodeEval(raw: Int): BookEval = when {
        raw > MAX_CP -> BookEval.Mate(MATE - raw)
        raw < -MAX_CP -> BookEval.Mate(-MATE - raw)
        else -> BookEval.Cp(raw)
    }

    private class Bytes(size: Int) {
        val array = ByteArray(size)
        private var pos = 0
        fun u8(v: Int) { array[pos++] = v.toByte() }
        fun u16(v: Int) { u8(v); u8(v shr 8) }
        fun i32(v: Int) { u16(v); u16(v shr 16) }
        fun i64(v: Long) { i32(v.toInt()); i32((v shr 32).toInt()) }
        fun bytes(b: ByteArray) { b.copyInto(array, pos); pos += b.size }
    }

    private class Reader(private val data: ByteArray, var pos: Int = 0) {
        fun u8(): Int {
            if (pos >= data.size) throw BookFormatException("Book ends too early.")
            return data[pos++].toInt() and 0xFF
        }
        fun u16(): Int = u8() or (u8() shl 8)
        fun i32(): Int = u16() or (u16() shl 16)
        fun i64(): Long = (i32().toLong() and 0xFFFFFFFFL) or (i32().toLong() shl 32)
        fun bytes(n: Int): ByteArray {
            if (pos + n > data.size) throw BookFormatException("Book ends too early.")
            return data.copyOfRange(pos, pos + n).also { pos += n }
        }
        fun skip(n: Int) { bytes(n) }
    }
}
