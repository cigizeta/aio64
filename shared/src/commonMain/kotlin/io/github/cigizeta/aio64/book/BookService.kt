package io.github.cigizeta.aio64.book

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.Move

/** A book move as the Explorer shows it. */
data class BookMove(val move: Move, val eval: BookEval, val depth: Int)

/** The engine book, as the UI sees it. */
interface BookService {
    /** False when this build carries no book (built without the book
     * folder): the Explorer then has no Book source to show. */
    val available: Boolean

    /** The book moves from the position with [hash], best first for
     * [sideToMove]; empty when the position is not in the book. */
    fun moves(hash: Long, sideToMove: Color): List<BookMove>
}

/** Sorting value from White's side: mates beyond every centipawn score,
 * a shorter mate better than a longer one. */
fun BookEval.whiteValue(): Int = when (this) {
    is BookEval.Cp -> cp
    is BookEval.Mate -> if (moves > 0) BookFormat.MATE - moves else -BookFormat.MATE - moves
}

/** The evaluation as the engine panel writes scores: "+0.31", "-1.05",
 * "0.00", "#3" (White mates in 3), "#-2" (Black mates in 2). */
fun BookEval.text(): String = when (this) {
    is BookEval.Mate -> "#$moves"
    is BookEval.Cp -> {
        val a = kotlin.math.abs(cp)
        val t = "${a / 100}.${(a % 100).toString().padStart(2, '0')}"
        when {
            cp > 0 -> "+$t"
            cp < 0 -> "-$t"
            else -> t
        }
    }
}

/** Best first for [side]: highest value for White, lowest for Black. */
fun List<BookMove>.bestFirst(side: Color): List<BookMove> =
    if (side == Color.WHITE) sortedByDescending { it.eval.whiteValue() } else sortedBy { it.eval.whiteValue() }

/** A book read from [data] (a whole book file), looked up by binary search. */
class BytesBook(private val data: ByteArray) : BookService {
    private val start: Int
    private val count: Int
    val header: BookHeader

    init {
        val (h, s, c) = BookFormat.readHeader(data)
        header = h
        start = s
        count = c
    }

    override val available: Boolean get() = true

    override fun moves(hash: Long, sideToMove: Color): List<BookMove> {
        // The first entry with this key (entries are sorted by key, then move).
        var lo = 0
        var hi = count
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (BookFormat.key(data, start, mid) < hash) lo = mid + 1 else hi = mid
        }
        val out = mutableListOf<BookMove>()
        var i = lo
        while (i < count && BookFormat.key(data, start, i) == hash) {
            val e = BookFormat.entry(data, start, i)
            out += BookMove(e.move, e.eval, e.depth)
            i++
        }
        return out.bestFirst(sideToMove)
    }
}

/** No book in this build. */
object NoBook : BookService {
    override val available: Boolean get() = false
    override fun moves(hash: Long, sideToMove: Color): List<BookMove> = emptyList()
}
