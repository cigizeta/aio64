package io.github.cigizeta.aio64.wikibook

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.cigizeta.aio64.chess.Position
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** A page as the list of pages knows it: its [revision] grows at each edit;
 * [moves] and [key] are its title's ([WikiLine]). */
@Serializable
data class WikiEntry(
    val id: Long,
    val title: String,
    val revision: Long,
    val length: Int,
    val moves: String,
    val key: Long,
)

/** All the book's pages that stand for a position, [fetched] at a time in
 * epoch milliseconds. */
@Serializable
class WikiList(val fetched: Long, val entries: List<WikiEntry>) {
    private val byPosition by lazy { entries.groupBy { it.key } }

    /** The page for [position]: the one about the board's own [moves], or
     * else, by another order of moves, the longest. */
    fun page(position: Position, moves: String): WikiEntry? {
        val pages = byPosition[position.zobrist] ?: return null
        return pages.firstOrNull { it.moves == moves } ?: pages.maxBy { it.length }
    }
}

/** A page as Wikibooks gave it, in its simplified HTML: not to be shown
 * before [Wikibook.read]. */
@Serializable
class WikiPage(val id: Long, val revision: Long, val html: String)

/** Wikibooks could not be read: not reached at all ([offline]), or it did not
 * give a usable answer. */
class WikiException(val offline: Boolean, message: String) : Exception(message)

/** Wikibooks' "Chess Opening Theory", read online and stored. */
interface Wikibook {
    /** The stored list, however old; null when there is none. */
    suspend fun list(): WikiList?

    fun isOld(list: WikiList): Boolean

    /** The stored list unless it is old, else a new one from Wikibooks;
     * fails with a [WikiException]. */
    suspend fun freshList(): WikiList

    /** The stored page, whatever its revision; null when there is none. */
    suspend fun stored(entry: WikiEntry): WikiPage?

    /** The stored page unless it is older than [entry], else from Wikibooks;
     * null when it is no longer there. Fails with a [WikiException]. */
    suspend fun page(entry: WikiEntry): WikiPage?

    /** All of [page]'s text, safe to show. */
    suspend fun read(page: WikiPage): List<WikiBlock>
}

/** What the Wikibook's tab shows: a page, or what is going on. */
sealed interface WikiShown {
    data object Loading : WikiShown
    data object NoPage : WikiShown
    data class Failed(val message: String) : WikiShown

    /** [otherOrder]: the page reaches the position by other moves than the board's. */
    data class Page(val entry: WikiEntry, val blocks: List<WikiBlock>, val otherOrder: Boolean) : WikiShown
}

/** Works out what the tab shows, position by position. [rest] is how long a
 * position stays on the board before anything is asked for it: stepping
 * through a game does not fetch every page on the way. */
class WikiReader(private val book: Wikibook, private val rest: Duration = 500.milliseconds) {
    /** Null until the first position is read. */
    var shown by mutableStateOf<WikiShown?>(null)
        private set

    /** When a new list could not be had: not asked for again at every move. */
    private var listFailed: TimeMark? = null

    /** Shows the page of [position], reached by [moves]. To be cancelled when
     * the board moves on, or the tab closes. */
    suspend fun read(position: Position, moves: String) {
        val known = book.list()
        if (known == null) {
            shown = WikiShown.Loading
            val first = try {
                book.freshList()
            } catch (e: WikiException) {
                shown = failed(e, "No connection: the Wikibook has not been read yet.")
                return
            }
            show(first.page(position, moves), moves)
            return
        }
        val entry = known.page(position, moves)
        show(entry, moves)
        // Once a week, behind what is shown.
        val failedLately = listFailed?.let { it.elapsedNow() < 1.hours } ?: false
        if (!book.isOld(known) || failedLately) return
        delay(rest)
        val fresh = try {
            book.freshList()
        } catch (_: WikiException) {
            listFailed = TimeSource.Monotonic.markNow()
            return
        }
        val now = fresh.page(position, moves)
        if (now != entry) show(now, moves)
    }

    private suspend fun show(entry: WikiEntry?, moves: String) {
        if (entry == null) {
            shown = WikiShown.NoPage
            return
        }
        suspend fun shownPage(page: WikiPage) = WikiShown.Page(entry, worthReading(book.read(page)), otherOrder = entry.moves != moves)
        val stored = book.stored(entry)
        shown = if (stored == null) WikiShown.Loading else shownPage(stored)
        if (stored != null && stored.revision >= entry.revision) return
        delay(rest)
        val page = try {
            book.page(entry)
        } catch (e: WikiException) {
            // An older text is better than a message.
            if (stored == null) shown = failed(e, "No connection: this page is not stored yet.")
            return
        }
        shown = if (page == null) WikiShown.NoPage else shownPage(page)
    }

    private fun failed(e: WikiException, offline: String) =
        WikiShown.Failed(if (e.offline) offline else "Wikibooks did not answer.")
}
