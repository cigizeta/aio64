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
const val MAX_WATCHED_BOTS = 100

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

/** A real-time game of the watched bot [bot]. [players] is null until
 * Lichess has told who they are. */
data class BotGame(
    val gameId: String,
    val bot: String,
    val clock: String,
    val variant: String?,
    val players: GamePlayers?,
) {
    /** Both players are known to be bots. A player without a title counts
     * as a human, and so does one not known yet: the human could be the
     * user, playing the bot elsewhere. */
    val betweenBots: Boolean
        get() = players != null && players.betweenBots
}

/** The Lichess endpoints behind the Bot games page: public data, asked
 * without the token. They block: run them off the UI thread. */
interface BotApi {
    /** The player named [username]; an exception when there is none. */
    fun user(username: String): LichessUser

    /** The games [usernames] (at most [MAX_WATCHED_BOTS]) are playing, one each at
     * most: Lichess tells only the last game played in. */
    fun nowPlaying(usernames: List<String>): List<NowPlaying>

    /** Who plays each of [gameIds]; a game Lichess does not give is missing. */
    fun gamePlayers(gameIds: List<String>): Map<String, GamePlayers>

    /** Game [gameId] as it is played, 3 moves late: who plays, every move
     * from the start, and how it ends. Lichess allows 8 at once per IP
     * address. */
    fun watchStream(gameId: String): LineStream
}

/**
 * The watched bots (listed in Settings, at most [MAX_WATCHED_BOTS]) and the
 * real-time games they are playing. Independent of the accounts; nothing goes
 * into the database. Lichess is asked only while [poll] runs, which is while
 * the page is in sight, or [watch], while a game's board is.
 */
class BotGames(
    private val api: BotApi,
    private val io: CoroutineDispatcher,
    bots: List<String> = emptyList(),
    /** Between two reads of the page. */
    private val pollMillis: Long = 10_000L,
    /** Lichess allows a status request about every 5 seconds. */
    private val gapMillis: Long = 5_000L,
    /** A monotonic clock in milliseconds. */
    private val now: () -> Long = monotonicMillis(),
) {
    /** The watched bots' usernames, in alphabetical order. */
    var bots: List<String> by mutableStateOf(bots.take(MAX_WATCHED_BOTS))
        private set

    /** Saves [bots] after a change; set by the app at startup. */
    var onBots: (List<String>) -> Unit = {}

    /** The games being played at the last read, or null: not read yet, or
     * not readable ([problem]). */
    var games: List<BotGame>? by mutableStateOf(null)
        private set

    /** Why [games] could not be read; null if fine. */
    var problem: String? by mutableStateOf(null)
        private set

    /** The players of the games listed: asked once per game. */
    private var players: Map<String, GamePlayers> = emptyMap()

    /** No status request before this, on [now]'s clock. */
    private var notBefore = 0L

    /** Watches [username] if it is a bot; null when done, else a message
     * for the user. */
    suspend fun add(username: String): String? {
        val name = username.trim()
        if (bots.size >= MAX_WATCHED_BOTS) return "$MAX_WATCHED_BOTS bots: remove one to add another."
        if (has(name)) return ALREADY
        val user = try {
            withContext(io) { api.user(name) }
        } catch (e: LichessException) {
            if (e.retryAfterMillis != null) return "Lichess asks to slow down: try again in a minute."
            return e.message ?: "Lichess could not be read."
        }
        if (user.title != BOT_TITLE) return "Only bot accounts can be watched."
        if (has(user.username)) return ALREADY
        // Read again: "none is playing" may not hold with the new bot.
        games = null
        change((bots + user.username).sortedBy { it.lowercase() })
        return null
    }

    fun remove(username: String) {
        games = games?.filter { it.bot != username }
        change(bots - username)
    }

    private fun has(username: String) = bots.any { it.equals(username, ignoreCase = true) }

    private fun change(new: List<String>) {
        bots = new
        onBots(new)
    }

    /** Reads again and again until canceled. */
    suspend fun poll() {
        while (true) {
            read()
            delay(pollMillis)
        }
    }

    /** One read: what the watched bots are playing, and against whom. */
    suspend fun read() {
        val asked = bots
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
                // Correspondence, without a clock, is not watched. By bot,
                // so that a bot's next game takes the last one's place
                // (developer, 2026-12-24). Two watched bots playing each
                // other: one game, the first bot's.
                .filter { it.clock != null }
                .sortedBy { it.username.lowercase() }
                .distinctBy { it.gameId }
            readPlayers(playing.map { it.gameId })
            games = playing.map { BotGame(it.gameId, it.username, it.clock.orEmpty(), it.variant, players[it.gameId]) }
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
     * comes at once or not at all. */
    private fun longestThinkMillis(state: WatchedState): Long {
        val clocks = state.clocks.lastOrNull() ?: return STREAM_SILENCE_MILLIS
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
    }
}
