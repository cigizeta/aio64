package io.github.cigizeta.aio64.games

import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.DataDir
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Path

/**
 * The games database in the data folder, for the accounts in Settings
 * (read through [accounts] each time, so changes in Settings apply at
 * once). Every list is one query on the one file.
 */
class LocalGames(
    private val accounts: () -> List<Account>,
    val file: Path = DataDir.path.resolve(GamesDb.FILE_NAME),
) : GamesService {

    private fun <T> db(work: (GamesDb) -> T): T = GamesDb(file).use(work)

    override suspend fun summaries(): List<AccountSummary> = withContext(Dispatchers.IO) {
        db { db -> accounts().map { AccountSummary(it, db.countGames(it)) } }
    }

    override suspend fun syncAll(progress: (String) -> Unit): String = withContext(Dispatchers.IO) {
        val list = accounts()
        if (list.isEmpty()) return@withContext "No accounts: add your usernames in Settings (⚙)."
        val parts = mutableListOf<String>()
        val failures = mutableListOf<String>()
        db { db ->
            for (account in list) {
                try {
                    val counts = Sync.sync(db.of(account), progress)
                    parts += "${account.label}: ${counts.added} new" +
                        (if (counts.rejected > 0) ", ${counts.rejected} unreadable" else "")
                } catch (e: SyncException) {
                    failures += "${account.label}: ${e.message}"
                }
            }
        }
        (parts + failures).joinToString("\n")
    }

    override suspend fun games(filter: GameFilter, offset: Int, limit: Int): List<GameSummary> = withContext(Dispatchers.IO) {
        db { it.games(filter, accounts(), offset, limit) }
    }

    override suspend fun game(account: Account, siteId: String): GameRecord? = withContext(Dispatchers.IO) {
        db { it.game(account, siteId) }
    }

    override suspend fun gamesAt(hash: Long, limit: Int): List<GameAt> = withContext(Dispatchers.IO) {
        db { it.gamesAt(hash, accounts(), limit) }
    }

    /** Deletes an account's games and sync state (Settings, after its
     * confirmation). Off the UI thread: the file is compacted afterwards,
     * which can take seconds. */
    suspend fun delete(account: Account) = withContext(Dispatchers.IO) { db { it.deleteAccount(account) } }
}
