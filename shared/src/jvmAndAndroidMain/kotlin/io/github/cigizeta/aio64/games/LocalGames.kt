package io.github.cigizeta.aio64.games

import io.github.cigizeta.aio64.lichess.OngoingGame
import io.github.cigizeta.aio64.lichess.OngoingStore
import io.github.cigizeta.aio64.localDateTime
import io.github.cigizeta.aio64.review.Eval
import io.github.cigizeta.aio64.review.EvalStore
import io.github.cigizeta.aio64.review.StoredReview
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.Site
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.nio.file.Path
import kotlin.coroutines.CoroutineContext

private const val OLD_LAST_SYNC = "last_sync"

private const val DAY_MILLIS = 24 * 60 * 60_000L

/** Whether an account last synced to the end at [syncedAt] (null: never) is
 * due for the daily sync. A time ahead of [now] (the clock was set back) is
 * due too, or it could wait for ever. */
internal fun isSyncDue(syncedAt: Long?, now: Long): Boolean = syncedAt == null || now - syncedAt !in 0 until DAY_MILLIS

/**
 * The games database [file] (the data folder's on the desktop, the app's
 * files on the phone), for the accounts in Settings (read through
 * [accounts] each time, so changes in Settings apply at once). Every list
 * is one query on the one file.
 */
class LocalGames(
    private val accounts: () -> List<Account>,
    val file: Path,
) : GamesService, OngoingStore {
    override val ownAccounts: List<Account> get() = accounts()

    private fun <T> db(work: (GamesDb) -> T): T = GamesDb(file).use(work)

    override suspend fun summaries(): List<AccountSummary> = withContext(Dispatchers.IO) {
        db { db -> accounts().inOrder().map { AccountSummary(it, db.countGames(it)) } }
    }

    /** One sync at a time, the daily one or ☰'s: the second waits. Deleting
     * an account waits too, or the sync would go on writing its games. */
    private val syncing = Mutex()

    override suspend fun syncAll(added: (Account) -> Unit, progress: (String) -> Unit): String = withContext(Dispatchers.IO) {
        syncing.withLock {
            val list = accounts()
            if (list.isEmpty()) "No monitored accounts: add them in Settings." else sync(list, coroutineContext, added, progress)
        }
    }

    /**
     * The desktop's daily sync: the accounts whose last complete sync is a
     * day old or more (or that never had one). Returns whether there were
     * any, so that the lists are read again. An account that fails stays
     * due: its site's line keeps the older time.
     */
    suspend fun syncDue(): Boolean = withContext(Dispatchers.IO) {
        syncing.withLock {
            val now = System.currentTimeMillis()
            val due = db { db -> accounts().filter { isSyncDue(db.syncedAt(it), now) } }
            if (due.isNotEmpty()) sync(due, coroutineContext, {}, {})
            due.isNotEmpty()
        }
    }

    /** Syncs [list] in turn, in the accounts' usual order; blocks, until done or [context] is cancelled. */
    private fun sync(
        list: List<Account>,
        context: CoroutineContext,
        added: (Account) -> Unit,
        progress: (String) -> Unit,
    ): String {
        // Only what needs attention is returned: the totals and the times are
        // shown elsewhere, from summaries() and lastSyncs().
        val problems = mutableListOf<String>()
        // Cancelling (the dialog's Stop) stops at the next game: its batch
        // is rolled back with the cursor or month it would have advanced, so
        // the next sync goes on from the last batch stored.
        val step: (String) -> Unit = { context.ensureActive(); progress(it) }
        db { db ->
            // One time for all accounts, which moved on failures too: replaced
            // by each account's own.
            db.deleteMeta(OLD_LAST_SYNC)
            // Those synced to the end so far.
            val synced = mutableListOf<Account>()
            // In the order they are listed everywhere, Chess.com first
            // (developer, 2026-12-25).
            for (account in list.inOrder()) {
                context.ensureActive()
                val stored: () -> Unit = { context.ensureActive(); added(account) }
                try {
                    val counts = Sync.sync(db.of(account), step, stored)
                    // Reached only when it ran to the end. Unreadable games do
                    // not hold it back: syncing again does not mend them.
                    // The time is the end (developer, 2026-12-25), the site's:
                    // its accounts synced before this one move on to it, as
                    // the oldest is the one shown.
                    synced += account
                    val end = System.currentTimeMillis()
                    db.transaction { synced.filter { it.site == account.site }.forEach { db.setSyncedAt(it, end) } }
                    if (counts.rejected > 0) {
                        problems += "${account.label}: ${counts.rejected} games unreadable"
                        // Which, and why: one line each.
                        counts.unreadable.forEach { problems += "  $it" }
                    }
                } catch (e: SyncException) {
                    problems += "${account.label}: ${e.message}"
                }
                // Also after a failed sync: the batches stored before it count.
                db.transaction { db.keepMostRecent(account, MAX_GAMES_PER_ACCOUNT) }
            }
        }
        return problems.joinToString("\n")
    }

    override suspend fun lastSyncs(): List<SiteSync> = withContext(Dispatchers.IO) {
        val list = accounts()
        db { db ->
            Site.entries.sortedBy { it.title.lowercase() }.map { site ->
                val times = list.filter { it.site == site }.map(db::syncedAt)
                val oldest = if (null in times) null else times.filterNotNull().minOrNull()
                SiteSync(site, hasAccounts = times.isNotEmpty(), at = oldest?.let(::localDateTime))
            }
        }
    }

    override suspend fun games(filter: GameFilter, offset: Int, limit: Int): List<GameSummary> = withContext(Dispatchers.IO) {
        db { it.games(filter, accounts(), offset, limit) }
    }

    override suspend fun game(account: Account, siteId: String): GameRecord? = withContext(Dispatchers.IO) {
        db { it.game(account, siteId) }
    }

    override suspend fun review(site: Site, siteId: String): StoredReview? = withContext(Dispatchers.IO) {
        db { it.review(site, siteId) }
    }

    override suspend fun saveReview(site: Site, siteId: String, review: StoredReview): Boolean = withContext(Dispatchers.IO) {
        db { it.saveReview(site, siteId, review) }
    }

    override suspend fun game(site: Site, siteId: String): GameRecord? = withContext(Dispatchers.IO) {
        db { it.game(site, siteId) }
    }

    override suspend fun enqueue(site: Site, siteId: String): Boolean = withContext(Dispatchers.IO) {
        db { it.enqueue(site, siteId, System.currentTimeMillis()) }
    }

    override suspend fun dequeue(site: Site, siteId: String) = withContext(Dispatchers.IO) {
        db { it.dequeue(site, siteId) }
    }

    override suspend fun queue(): List<Pair<Site, String>> = withContext(Dispatchers.IO) {
        db { it.queue() }
    }

    override suspend fun setStudied(site: Site, siteId: String, studied: Boolean) = withContext(Dispatchers.IO) {
        db { it.setStudied(site, siteId, studied, System.currentTimeMillis()) }
    }

    override suspend fun studied(): Set<Pair<Site, String>> = withContext(Dispatchers.IO) {
        db { it.studied() }
    }

    // Blocking, like the review that calls it (off the UI thread).
    override val evals: EvalStore = object : EvalStore {
        override fun eval(key: String, depth: Int, moves: String): Eval? = db { it.eval(key, depth, moves) }
        override fun saveEval(key: String, depth: Int, moves: String, eval: Eval) = db { it.saveEval(key, depth, moves, eval) }
    }

    override suspend fun opponents(text: String, limit: Int): List<OpponentSuggestion> = withContext(Dispatchers.IO) {
        db { it.opponents(text, accounts(), limit) }
    }

    override suspend fun gamesAt(hash: Long, limit: Int): List<GameAt> = withContext(Dispatchers.IO) {
        db { it.gamesAt(hash, accounts(), limit) }
    }

    /** Deletes an account's games and sync state (Settings, after its
     * confirmation). Off the UI thread: the file is compacted afterwards,
     * which can take seconds. */
    suspend fun delete(account: Account) = withContext(Dispatchers.IO) {
        syncing.withLock { db { it.deleteAccount(account) } }
    }

    // --- Ongoing Lichess correspondence games (OngoingStore) ---

    override suspend fun ongoing(owner: Account): List<OngoingGame> = withContext(Dispatchers.IO) {
        db { it.of(owner).ongoing() }
    }

    override suspend fun saveOngoing(owner: Account, games: List<OngoingGame>) = withContext(Dispatchers.IO) {
        db { db ->
            val mine = db.of(owner)
            mine.transaction {
                games.forEach(mine::saveOngoing)
                // Also marks the list as read once (listedOngoing).
                mine.ongoingReadAt = System.currentTimeMillis()
            }
        }
    }

    override suspend fun readAt(owner: Account): Long? = withContext(Dispatchers.IO) {
        db { it.of(owner).ongoingReadAt }
    }

    override suspend fun listedBefore(owner: Account): Boolean = withContext(Dispatchers.IO) {
        db { it.of(owner).listedOngoing }
    }

    override suspend fun deleteOngoing(owner: Account, gameId: String) = withContext(Dispatchers.IO) {
        db { it.of(owner).deleteOngoing(gameId) }
    }

    override suspend fun finish(owner: Account, record: GameRecord) = withContext(Dispatchers.IO) {
        db { it.of(owner).finish(record) }
        Unit
    }
}
