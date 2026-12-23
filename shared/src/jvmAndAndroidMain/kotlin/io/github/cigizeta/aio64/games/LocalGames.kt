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
import kotlinx.coroutines.withContext
import java.nio.file.Path

private const val LAST_SYNC = "last_sync"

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

    private fun <T> db(work: (GamesDb) -> T): T = GamesDb(file).use(work)

    override suspend fun summaries(): List<AccountSummary> = withContext(Dispatchers.IO) {
        db { db -> accounts().inOrder().map { AccountSummary(it, db.countGames(it)) } }
    }

    override suspend fun syncAll(added: (Account) -> Unit, progress: (String) -> Unit): String = withContext(Dispatchers.IO) {
        val list = accounts()
        if (list.isEmpty()) return@withContext "No accounts: add them in Settings."
        // Only what needs attention is returned: the totals and the time are
        // shown elsewhere, from summaries() and lastSync().
        val problems = mutableListOf<String>()
        // Cancelling (the dialog's Stop) stops at the next game: its batch
        // is rolled back with the cursor or month it would have advanced, so
        // the next sync goes on from the last batch stored.
        val context = coroutineContext
        val step: (String) -> Unit = { context.ensureActive(); progress(it) }
        db { db ->
            for (account in list) {
                context.ensureActive()
                val stored: () -> Unit = { context.ensureActive(); added(account) }
                try {
                    val counts = Sync.sync(db.of(account), step, stored)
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
        // Remembered across restarts.
        db { it.setMeta(LAST_SYNC, System.currentTimeMillis().toString()) }
        problems.joinToString("\n")
    }

    override suspend fun lastSync(): String? = withContext(Dispatchers.IO) {
        db { it.meta(LAST_SYNC) }?.toLongOrNull()?.let(::localDateTime)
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

    // Blocking, like the review that calls it (off the UI thread).
    override val evals: EvalStore = object : EvalStore {
        override fun eval(key: String, nodes: Long, moves: String): Eval? = db { it.eval(key, nodes, moves) }
        override fun saveEval(key: String, nodes: Long, moves: String, eval: Eval) = db { it.saveEval(key, nodes, moves, eval) }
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
    suspend fun delete(account: Account) = withContext(Dispatchers.IO) { db { it.deleteAccount(account) } }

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
