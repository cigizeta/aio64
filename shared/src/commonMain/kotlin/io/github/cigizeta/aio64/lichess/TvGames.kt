package io.github.cigizeta.aio64.lichess

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Lichess's title for bot accounts. */
const val BOT_TITLE = "BOT"

/** As many as Lichess answers for in one status request, so that a read is
 * always one request (developer, 2026-12-24). */
const val MAX_WATCHED_ACCOUNTS = 100

/** A Lichess player's name, as Lichess writes it, and title. */
data class LichessUser(val username: String, val title: String?)

/** What a player is playing now (`/api/users/status`). [clock] as Lichess
 * writes it, "3+2", null for correspondence; [variant] is Lichess's key,
 * null for standard chess. */
data class NowPlaying(val username: String, val gameId: String, val clock: String?, val variant: String?)

/** Who plays a game. */
data class GamePlayers(val white: Player, val black: Player) {
    /** Lichess says that both are bots. */
    val betweenBots: Boolean get() = white.title == BOT_TITLE && black.title == BOT_TITLE
}

/** A real-time game of the watched account [account], a person's or a bot's.
 * [players] is null until Lichess has told who they are. */
data class TvGame(
    val gameId: String,
    val account: String,
    val clock: String,
    val variant: String?,
    val players: GamePlayers?,
) {
    /** Both players are known to be bots. A player without a title counts
     * as a human, and so does one not known yet: the human could be the
     * user, playing this game elsewhere. */
    val betweenBots: Boolean
        get() = players != null && players.betweenBots
}

/** The Lichess endpoints behind the TV page: public data, asked without the
 * token. They block: run them off the UI thread. */
interface TvApi {
    /** The player named [username]; an exception when there is none. */
    fun user(username: String): LichessUser

    /** The games [usernames] (at most [MAX_WATCHED_ACCOUNTS]) are playing,
     * one each at most: Lichess tells only the last game played in. */
    fun nowPlaying(usernames: List<String>): List<NowPlaying>

    /** Who plays each of [gameIds]; a game Lichess does not give is missing. */
    fun gamePlayers(gameIds: List<String>): Map<String, GamePlayers>

    /** Game [gameId] as it is played, 3 moves late: who plays, every move
     * from the start, and how it ends. Lichess allows 8 at once per IP
     * address. */
    fun watchStream(gameId: String): LineStream
}

/**
 * TV: the watched accounts (listed in Settings, at most
 * [MAX_WATCHED_ACCOUNTS]) and the real-time games they are playing.
 * Independent of the monitored accounts; nothing goes into the database.
 * Lichess is asked only while [poll] runs, which is while the page is in
 * sight, or [watch], while a game's board is. Lichess only: Chess.com's
 * public interface has no live games.
 */
class TvGames(
    private val api: TvApi,
    private val io: CoroutineDispatcher,
    accounts: List<String> = emptyList(),
    /** Between two reads of the page. */
    private val pollMillis: Long = 10_000L,
    /** Lichess allows a status request about every 5 seconds. */
    private val gapMillis: Long = 5_000L,
    /** A monotonic clock in milliseconds. */
    private val now: () -> Long = monotonicMillis(),
) {
    /** The watched accounts' usernames, in alphabetical order. */
    var accounts: List<String> by mutableStateOf(accounts.take(MAX_WATCHED_ACCOUNTS))
        private set

    /** Saves [accounts] after a change; set by the app at startup. */
    var onAccounts: (List<String>) -> Unit = {}

    /** The games being played at the last read, or null: not read yet, or
     * not readable ([problem]). */
    var games: List<TvGame>? by mutableStateOf(null)
        private set

    /** Why [games] could not be read; null if fine. */
    var problem: String? by mutableStateOf(null)
        private set

    /** The players of the games listed: asked once per game. */
    private var players: Map<String, GamePlayers> = emptyMap()

    /** No status request before this, on [now]'s clock. */
    private var notBefore = 0L

    /** Watches [username] if Lichess has it; null when done, else a message
     * for the user. */
    suspend fun add(username: String): String? {
        val name = username.trim()
        if (accounts.size >= MAX_WATCHED_ACCOUNTS) return "$MAX_WATCHED_ACCOUNTS accounts: remove one to add another."
        if (has(name)) return ALREADY
        val user = try {
            withContext(io) { api.user(name) }
        } catch (e: LichessException) {
            if (e.retryAfterMillis != null) return "Lichess asks to slow down: try again in a minute."
            return e.message ?: "Lichess could not be read."
        }
        if (has(user.username)) return ALREADY
        // Read again: "none is playing" may not hold with the new account.
        games = null
        change((accounts + user.username).sortedBy { it.lowercase() })
        return null
    }

    fun remove(username: String) {
        games = games?.filter { it.account != username }
        change(accounts - username)
    }

    private fun has(username: String) = accounts.any { it.equals(username, ignoreCase = true) }

    private fun change(new: List<String>) {
        accounts = new
        onAccounts(new)
    }

    /** Reads again and again until canceled. */
    suspend fun poll() {
        while (true) {
            read()
            delay(pollMillis)
        }
    }

    /** One read: what the watched accounts are playing, and against whom. */
    suspend fun read() {
        val asked = accounts
        if (asked.isEmpty()) {
            games = emptyList()
            problem = null
            return
        }
        try {
            // The page opened again at once, or a minute's wait asked for.
            delay(notBefore - now())
            notBefore = now() + gapMillis
            val playing = withContext(io) { api.nowPlaying(asked) }
                // Correspondence, without a clock, is not watched. By
                // account, so that an account's next game takes the last
                // one's place (developer, 2026-12-24). Two watched accounts
                // playing each other: one game, the first account's.
                .filter { it.clock != null }
                .sortedBy { it.username.lowercase() }
                .distinctBy { it.gameId }
            readPlayers(playing.map { it.gameId })
            games = playing.map { TvGame(it.gameId, it.username, it.clock.orEmpty(), it.variant, players[it.gameId]) }
            problem = null
        } catch (e: LichessException) {
            slowDown(e)
            games = null
            problem = e.message ?: "Lichess could not be read."
        }
    }

    /** Keeps [players] to [gameIds], asking for the new ones. A failure
     * leaves them unknown, asked again at the next read. */
    private suspend fun readPlayers(gameIds: List<String>) {
        val known = players.filterKeys { it in gameIds }
        val new = gameIds - known.keys
        players = known
        if (new.isEmpty()) return
        try {
            players = known + withContext(io) { api.gamePlayers(new) }
        } catch (e: LichessException) {
            slowDown(e)
        }
    }

    /**
     * Watches game [gameId] until it is over, telling [onState] of every
     * move; canceled when its board leaves the screen.
     *
     * Only Lichess's word ends the game: a stream may stop in the middle of
     * one (seen, 2026-12-24), and one opened just as the game ends may stay
     * silent forever but for its keep-alive lines. So a stream that stopped,
     * or without a move for longer than the clocks allow, is opened again;
     * it brings the whole game, from the start. [onDrop] hears of each one
     * that stopped.
     */
    suspend fun watch(gameId: String, onDrop: () -> Unit = {}, onState: (WatchedState) -> Unit) {
        var reader = WatchedReader(gameId)
        var toldAt = 0L
        // The most moves any stream has brought.
        var known = 0
        followStream(
            io = io,
            now = now,
            silenceMillis = STREAM_SILENCE_MILLIS,
            open = { api.watchStream(gameId) },
            onOpen = {
                reader = WatchedReader(gameId)
                toldAt = now()
            },
            isDead = { now() - toldAt > longestThinkMillis(reader.state) },
            // Without a new move the waits grow, so that a game that cannot
            // be read is not asked for, whole, every few seconds.
            wasUseful = {
                val moves = reader.state.moves.size
                (moves > known).also { known = maxOf(known, moves) }
            },
            onDrop = onDrop,
            longestWaitMillis = 60_000L,
        ) { line ->
            if (reader.read(line)) {
                toldAt = now()
                onState(reader.state)
            }
            reader.state.ending != null
        }
    }

    /** How long the next line can take: all the time of the side that has
     * more (3 moves late, the one thinking is not the one to move on the
     * board), and a minute for increments. Before the first position, it
     * comes at once or not at all. Until both have moved, a minute: Lichess
     * aborts a game that does not start well before that, and an abort can
     * go untold. */
    internal fun longestThinkMillis(state: WatchedState): Long {
        val clocks = state.clocks.lastOrNull() ?: return STREAM_SILENCE_MILLIS
        if (state.moves.size < 2) return START_MILLIS
        val seconds = maxOf(clocks.white ?: UNKNOWN_CLOCK, clocks.black ?: UNKNOWN_CLOCK)
        return (seconds + 60) * 1000L
    }

    private fun slowDown(e: LichessException) {
        e.retryAfterMillis?.let { notBefore = now() + it }
    }

    private companion object {
        const val ALREADY = "Already in the list."
        /** Seconds, for a clock Lichess did not send. */
        const val UNKNOWN_CLOCK = 600
        /** The longest silence while not both have moved. */
        const val START_MILLIS = 60_000L
    }
}
