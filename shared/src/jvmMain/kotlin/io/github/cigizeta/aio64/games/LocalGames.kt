package io.github.cigizeta.aio64.games

import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.DataDir
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Path

/**
 * The account databases in the data folder's accounts/, for the accounts
 * in Settings (read through [accounts] each time, so changes in Settings
 * apply at once).
 */
class LocalGames(
    private val accounts: () -> List<Account>,
    val dir: Path = DataDir.path.resolve("accounts"),
) : GamesService {

    override suspend fun summaries(): List<AccountSummary> = withContext(Dispatchers.IO) {
        accounts().map { account -> AccountDb(account, dir).use { AccountSummary(account, it.countGames()) } }
    }

    override suspend fun syncAll(progress: (String) -> Unit): String = withContext(Dispatchers.IO) {
        val list = accounts()
        if (list.isEmpty()) return@withContext "No accounts: add your usernames in Settings (⚙)."
        val parts = mutableListOf<String>()
        val failures = mutableListOf<String>()
        for (account in list) {
            try {
                val counts = AccountDb(account, dir).use { Sync.sync(it, progress) }
                parts += "${account.label}: ${counts.added} new" +
                    (if (counts.rejected > 0) ", ${counts.rejected} unreadable" else "")
            } catch (e: SyncException) {
                failures += "${account.label}: ${e.message}"
            }
        }
        (parts + failures).joinToString("\n")
    }

    override suspend fun games(filter: GameFilter, offset: Int, limit: Int): List<GameSummary> = withContext(Dispatchers.IO) {
        // Each account's newest offset + limit, merged; enough for any page.
        accounts()
            .filter { filter.account == null || it == filter.account }
            .flatMap { account -> AccountDb(account, dir).use { it.games(filter, offset + limit) } }
            .sortedByDescending { it.endedAt }
            .drop(offset)
            .take(limit)
    }

    override suspend fun game(account: Account, siteId: String): GameRecord? = withContext(Dispatchers.IO) {
        AccountDb(account, dir).use { it.game(siteId) }
    }

    override suspend fun gamesAt(hash: Long, limit: Int): List<GameAt> = withContext(Dispatchers.IO) {
        accounts()
            .flatMap { account -> AccountDb(account, dir).use { it.gamesAt(hash, limit) } }
            .sortedByDescending { it.game.endedAt }
            .take(limit)
    }

    /** Deletes an account's database (for the Settings danger zone). */
    fun delete(account: Account) = AccountDb.delete(account, dir)
}
