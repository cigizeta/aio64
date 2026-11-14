package io.github.cigizeta.mentes.games

import io.github.cigizeta.mentes.settings.Account
import io.github.cigizeta.mentes.settings.DataDir
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Path

/** How many games reaching a position the Explorer lists. */
private const val EXPLORER_GAMES = 50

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

    override suspend fun explore(hash: Long): ExplorerResult = withContext(Dispatchers.IO) {
        val moves = linkedMapOf<String, MoveStat>()
        val games = mutableListOf<GameAt>()
        for (account in accounts()) {
            AccountDb(account, dir).use { db ->
                for (m in db.moveStats(hash)) {
                    val known = moves[m.uci]
                    moves[m.uci] = if (known == null) m else
                        MoveStat(m.uci, known.whiteWins + m.whiteWins, known.draws + m.draws, known.blackWins + m.blackWins)
                }
                games += db.gamesAt(hash, EXPLORER_GAMES)
            }
        }
        ExplorerResult(
            moves.values.sortedByDescending { it.games },
            games.sortedByDescending { it.game.endedAt }.take(EXPLORER_GAMES),
        )
    }

    /** Deletes an account's database (for the Settings danger zone). */
    fun delete(account: Account) = AccountDb.delete(account, dir)
}
