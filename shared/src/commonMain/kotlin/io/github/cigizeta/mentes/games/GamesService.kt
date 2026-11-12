package io.github.cigizeta.mentes.games

import io.github.cigizeta.mentes.settings.Account

/** One configured account and how many games it holds locally. */
data class AccountSummary(val account: Account, val games: Int)

/** The local game databases, as the UI sees them. */
interface GamesService {
    /** Every configured account with its game count. */
    suspend fun summaries(): List<AccountSummary>

    /** Syncs every account in turn; returns a one-line summary. Progress
     * lines come through [progress]. */
    suspend fun syncAll(progress: (String) -> Unit): String

    /** Games matching [filter] across accounts, newest first: [limit] of
     * them after skipping [offset]. */
    suspend fun games(filter: GameFilter, offset: Int, limit: Int): List<GameSummary>

    /** The stored game, to open in a tree; null if it is gone. */
    suspend fun game(account: Account, siteId: String): GameRecord?
}
