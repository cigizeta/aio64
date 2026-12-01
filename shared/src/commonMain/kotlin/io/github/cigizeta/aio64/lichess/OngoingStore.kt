package io.github.cigizeta.aio64.lichess

import io.github.cigizeta.aio64.games.GameRecord
import io.github.cigizeta.aio64.settings.Account

/** Where the ongoing correspondence games are kept: the games database's
 * `ongoing` table, apart from the finished games. */
interface OngoingStore {
    /** The [owner]'s ongoing games as last seen. */
    suspend fun ongoing(owner: Account): List<OngoingGame>

    /** Adds or updates each of [games]. */
    suspend fun saveOngoing(owner: Account, games: List<OngoingGame>)

    /** Forgets a game that will not be stored (aborted, unplayable). */
    suspend fun deleteOngoing(owner: Account, gameId: String)

    /** The game has ended: [record] goes to the finished games and leaves
     * the ongoing ones. */
    suspend fun finish(owner: Account, record: GameRecord)
}
