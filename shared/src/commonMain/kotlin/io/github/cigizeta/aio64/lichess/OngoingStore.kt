package io.github.cigizeta.aio64.lichess

import io.github.cigizeta.aio64.games.GameRecord
import io.github.cigizeta.aio64.settings.Account

/** Where the ongoing correspondence games are kept: the games database's
 * `ongoing` table, apart from the finished games. */
interface OngoingStore {
    /** The [owner]'s ongoing games as last seen. */
    suspend fun ongoing(owner: Account): List<OngoingGame>

    /** Adds or updates each of [games], the [owner]'s whole ongoing list as
     * just read, and records that the list has been read once. */
    suspend fun saveOngoing(owner: Account, games: List<OngoingGame>)

    /** Whether the [owner]'s ongoing list was ever saved: an empty list then
     * means no games, not "never read". */
    suspend fun listedBefore(owner: Account): Boolean

    /** When the [owner]'s ongoing list was last saved after a read, in
     * epoch milliseconds, by the app or the phone's background job; null
     * if never known. */
    suspend fun readAt(owner: Account): Long? = null

    /** Forgets a game that will not be stored (aborted, unplayable). */
    suspend fun deleteOngoing(owner: Account, gameId: String)

    /** The game has ended: [record] goes to the finished games and leaves
     * the ongoing ones. */
    suspend fun finish(owner: Account, record: GameRecord)
}
