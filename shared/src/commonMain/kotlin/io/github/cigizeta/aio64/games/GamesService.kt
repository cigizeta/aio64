package io.github.cigizeta.aio64.games

import io.github.cigizeta.aio64.review.EvalStore
import io.github.cigizeta.aio64.review.StoredReview
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.Site

/** At most this many accounts in Settings. */
const val MAX_ACCOUNTS = 10

/** Each account keeps at most its this many most recent games (older ones
 * are removed after a sync): about 3 to 4 KB a game with its positions, so
 * under 20 MB an account and under 200 MB for [MAX_ACCOUNTS], acceptable
 * on a phone too. */
const val MAX_GAMES_PER_ACCOUNT = 5_000

/** One configured account and how many games it holds locally. */
data class AccountSummary(val account: Account, val games: Int)

/**
 * How far [site] is synced. [at]: when its last sync that ran to the end
 * ended, in local time ("2026-11-24 15:42:07"); with several accounts, the
 * oldest of their times; null while one of them has never been
 * synced to the end. Newer games may be stored too: a Lichess correspondence
 * game comes by itself when it ends.
 */
data class SiteSync(val site: Site, val hasAccounts: Boolean, val at: String?) {
    /** The line above the finished games. */
    val line: String get() = when {
        !hasAccounts -> "${site.title}: no monitored account"
        at == null -> "${site.title}: not fully synced yet"
        else -> "${site.title} last synced at $at"
    }
}

/** The local game databases, as the UI sees them. */
interface GamesService {
    /** The accounts in Settings, as they are now. */
    val ownAccounts: List<Account> get() = emptyList()

    /** Every configured account with its game count. */
    suspend fun summaries(): List<AccountSummary>

    /** Syncs every account in turn; returns what needs attention (errors,
     * unreadable games), one per line, or "". Progress lines come through
     * [progress]; [added] hears of each new game, by account, as it is
     * stored. */
    suspend fun syncAll(added: (Account) -> Unit = {}, progress: (String) -> Unit): String

    /** How far each site is synced: every site, in alphabetical order, also
     * one without accounts. */
    suspend fun lastSyncs(): List<SiteSync>

    /** Games matching [filter] across accounts, newest first: [limit] of
     * them after skipping [offset]. */
    suspend fun games(filter: GameFilter, offset: Int, limit: Int): List<GameSummary>

    /** The stored game, to open in a tree; null if it is gone. */
    suspend fun game(account: Account, siteId: String): GameRecord?

    /** Up to [limit] opponents whose name contains [text] (ignoring case),
     * one per name and site, most-played first; never your own accounts. */
    suspend fun opponents(text: String, limit: Int): List<OpponentSuggestion>

    /** The [limit] most recent games, across accounts, that reached the
     * position with [hash] (see Position.zobrist), newest first. Exact: the
     * newest [limit] overall are among each account's newest [limit]. No
     * screen uses it yet: it is for a filter in Finished games. */
    suspend fun gamesAt(hash: Long, limit: Int): List<GameAt>

    /** The stored game [siteId]'s saved review, or null. */
    suspend fun review(site: Site, siteId: String): StoredReview? = null

    /** Saves [review] with the stored game [siteId]; false when that game
     * is not stored. */
    suspend fun saveReview(site: Site, siteId: String, review: StoredReview): Boolean = false

    /** The stored game [siteId] on [site], whichever account's copy; null
     * if it is gone. */
    suspend fun game(site: Site, siteId: String): GameRecord? = null

    /** Queues the stored game for a review; false when it is not stored or
     * already queued. */
    suspend fun enqueue(site: Site, siteId: String): Boolean = false

    suspend fun dequeue(site: Site, siteId: String) {}

    /** The games waiting for a review, oldest request first. */
    suspend fun queue(): List<Pair<Site, String>> = emptyList()

    /** Marks the game as studied by the user, or no longer so. */
    suspend fun setStudied(site: Site, siteId: String, studied: Boolean) {}

    /** The games marked as studied; some may no longer be stored. */
    suspend fun studied(): Set<Pair<Site, String>> = emptySet()

    /** The engine's results per position, for the reviews; null: none kept. */
    val evals: EvalStore? get() = null
}

/** A game that reached a position, at [ply]. */
data class GameAt(val game: GameSummary, val ply: Int)

/** Opening names by position. */
interface OpeningBook {
    /** ECO code and name of the position with [hash], or null. */
    fun name(hash: Long): Pair<String, String>?
}
