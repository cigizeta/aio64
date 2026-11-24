package io.github.cigizeta.aio64.games

import io.github.cigizeta.aio64.settings.Account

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

    /** The [limit] most recent games, across accounts, that reached the
     * position with [hash] (see Position.zobrist), newest first. Exact: the
     * newest [limit] overall are among each account's newest [limit]. */
    suspend fun gamesAt(hash: Long, limit: Int): List<GameAt>
}

/** A game that reached a position, at [ply]. */
data class GameAt(val game: GameSummary, val ply: Int)

/** Opening names by position. */
interface OpeningBook {
    /** ECO code and name of the position with [hash], or null. */
    fun name(hash: Long): Pair<String, String>?
}
