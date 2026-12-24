package io.github.cigizeta.aio64.lichess

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.games.GameRecord
import io.github.cigizeta.aio64.games.Lichess
import io.github.cigizeta.aio64.games.Parsed
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.Site
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.TimeSource

/**
 * Keeps the Ongoing state of the one Lichess token's account: its
 * correspondence games; its open seeks, read only when asked ([readSeeks]).
 *
 * Lichess reports games starting and finishing on the event stream, but no event tells of an opponent's move in a game whose
 * own stream is not open, so the ongoing list is also read every
 * [pollMillis] (5 minutes). Each read is compared with the games stored as
 * ongoing: a game no longer listed has ended, which is also how a game
 * that ended while Aio64 was closed is caught at startup. An ended game is
 * downloaded once and moved to the finished games ([onFinished] follows).
 *
 * Reads are done one at a time by one worker; events and the timer only
 * ask for one. Blocking calls run on [io].
 */
class Correspondence(
    private val api: LichessApi,
    private val store: OngoingStore,
    /** The token's account, or null without a token. */
    private val owner: () -> Account?,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher,
    /** Called after a game has ended and was stored with the finished games. */
    private val onFinished: (GameRecord) -> Unit = {},
    private val pollMillis: Long = 5 * 60_000L,
    /** How long a game stream may stay silent before it counts as dead.
     * Lichess's keep-alive lines come every few seconds; 20 s is several
     * missed ones. */
    private val silenceMillis: Long = 20_000L,
    /** A monotonic clock in milliseconds. */
    private val now: () -> Long = monotonicMillis(),
    /** The wall clock, in epoch milliseconds: deadlines are given in it. */
    private val wallNow: () -> Long = ::epochMillis,
    /** Told of the opponent's moves and endings found by a read. */
    private val notifier: MoveNotifier? = null,
    /** Whether a game is on the board in front of the user: its moves and
     * ending are not notified, they are seen. */
    private val onBoard: (gameId: String) -> Boolean = { false },
) {
    /** The games in which you moved, resigned or answered a draw here, until
     * a read saves them again: an ending found meanwhile is yours, not
     * notified. */
    private val acted = mutableSetOf<String>()

    /** The ongoing games: your turn first, then the least time left. */
    var games: List<OngoingGame> by mutableStateOf(emptyList())
        private set

    /** The list has been read from Lichess since the last (re)start: until
     * then an empty [games] means "reading", not "none". */
    var listRead: Boolean by mutableStateOf(false)
        private set

    /** When [games] was read, on [now]'s clock. */
    private var readAt = 0L

    /** When [games] was last read from Lichess, on the wall clock (epoch
     * milliseconds), for the "Last synced" line; null if never known. A
     * failed read keeps the last good time. */
    var lastRead: Long? by mutableStateOf(null)
        private set

    /** The games whose time left came from their deadline: the side to
     * move's, yours or the opponent's. */
    private var fromDeadline: Set<String> = emptySet()

    /**
     * The time left now, in seconds, of the side to move in [game] (yours on
     * your turn, the opponent's on theirs): the time at the last read,
     * counted down since. Without a deadline, only Lichess's own figure,
     * counted down on your turn only. Null for an unlimited game.
     */
    fun secondsLeft(game: OngoingGame): Long? {
        val left = game.secondsLeft ?: return null
        if (!game.isMyTurn && game.gameId !in fromDeadline) return left
        return (left - (now() - readAt) / 1000).coerceAtLeast(0)
    }

    /** Your open seeks at the last [readSeeks], or null: not read yet, or
     * not readable ([seeksProblem]). */
    var seeks: List<Seek>? by mutableStateOf(null)
        private set

    /** Why [seeks] could not be read; null if fine. */
    var seeksProblem: String? by mutableStateOf(null)
        private set

    /** Your correspondence rating at the last [readMyRating], or null. */
    var myRating: MyRating? by mutableStateOf(null)
        private set

    /** Why [myRating] could not be read; null if fine. */
    var myRatingProblem: String? by mutableStateOf(null)
        private set

    /** What went wrong at the last read, for the Ongoing tab; null if fine. */
    var problem: String? by mutableStateOf(null)
        private set

    private val requests = Channel<Unit>(Channel.CONFLATED)
    private var jobs: List<Job> = emptyList()

    @kotlin.concurrent.Volatile private var events: LineStream? = null

    /** Starts, or restarts after the token changed: stops whatever ran,
     * clears the state, and starts again if there is a token. */
    fun restart() {
        val following = watched
        stop()
        games = emptyList()
        listRead = false
        lastRead = null
        problem = null
        val me = owner() ?: return
        // The last list read, as stored, at once: back in the app the tab
        // shows it, not "Reading...", until Lichess answers (developer,
        // 2026-12-22). Its times are those of the last read; a read that
        // came first is not overwritten.
        val stored = scope.launch {
            val saved = withContext(io) { store.ongoing(me) }
            val savedAt = withContext(io) { store.readAt(me) }
            if (!listRead && games.isEmpty()) {
                // The times left count down from when the list was really
                // read, not from now: it may be hours old.
                readAt = if (savedAt == null) now() else now() - (wallNow() - savedAt).coerceAtLeast(0)
                lastRead = savedAt
                games = sorted(saved)
            }
        }
        jobs = listOf(
            stored,
            scope.launch { worker() },
            scope.launch { eventLoop() },
            scope.launch { poll() },
        )
        refresh()
        watch(following)
    }

    fun stop() {
        jobs.forEach { it.cancel() }
        jobs = emptyList()
        // The event stream blocks in a read: closing it ends the read.
        closeInBackground(events)
        events = null
        watch(null)
    }

    // --- The one game stream: the live game on the board ---

    /** Called with every update of the watched game, on the UI thread. */
    var onGameUpdate: (gameId: String, update: GameUpdate) -> Unit = { _, _ -> }

    /** Called when the watched game's connection changes, on the UI thread. */
    var onSync: (gameId: String, sync: LiveSync) -> Unit = { _, _ -> }

    private var watched: String? = null
    private var gameJob: Job? = null

    @kotlin.concurrent.Volatile private var gameStream: LineStream? = null

    /** When the game stream last sent anything, keep-alive lines included. */
    @kotlin.concurrent.Volatile private var heard = 0L

    /** When the watched game's stream will be tried again (on [now]'s
     * clock), while waiting after a drop; null otherwise. */
    var retryAt: Long? by mutableStateOf(null)
        private set

    /** Milliseconds until the next try, or null when not waiting. */
    fun retryInMillis(): Long? = retryAt?.let { (it - now()).coerceAtLeast(0) }

    private val wake = Channel<Unit>(Channel.CONFLATED)

    /** Try now: ends the wait before the next try of the game stream. */
    fun tryNow() {
        if (retryAt != null) wake.trySend(Unit)
    }

    /**
     * Follows game [gameId] (null: none): at most one game stream is open,
     * the live game on the board. A stream starts with the game's full
     * state, so a game selected again is always current. When the game is
     * over, a read follows, which moves it to the finished games.
     *
     * The game is [LiveSync.Connecting] until the stream's first full state,
     * then [LiveSync.Live]. A connection can die without an error (sleep, a
     * network change): Lichess sends a keep-alive line every few seconds,
     * so a stream silent for [silenceMillis] is taken as dead, closed and
     * reopened; meanwhile, and after any drop, the game is
     * [LiveSync.Disconnected] until a new full state arrives.
     */
    /**
     * Closes a stream off the caller's thread. A close can wait for the
     * thread blocked reading the stream to let go of it (until Lichess's
     * next keep-alive line, seconds): on the UI thread, opening a game from
     * the Ongoing list froze that long (developer, 2026-12-23).
     */
    private fun closeInBackground(stream: LineStream?) {
        if (stream != null) scope.launch(io) { stream.close() }
    }

    fun watch(gameId: String?) {
        if (gameId == watched) return
        gameJob?.cancel()
        closeInBackground(gameStream)
        gameStream = null
        watched = gameId
        if (gameId == null || owner() == null) return
        onSync(gameId, LiveSync.Connecting)
        gameJob = scope.launch {
            var backoff = 5_000L
            while (watched == gameId) {
                try {
                    val stream = withContext(io) { api.gameStream(gameId) }
                    gameStream = stream
                    backoff = 5_000L
                    heard = now()
                    val opened = heard
                    var full = false
                    val watchdog = launch {
                        while (true) {
                            delay(silenceMillis / 4)
                            // Silent, or alive but never sending the game's
                            // full state (which would leave it Connecting).
                            if (now() - heard > silenceMillis || (!full && now() - opened > silenceMillis)) {
                                // Ends the blocked read: next() returns null.
                                closeInBackground(stream)
                                break
                            }
                        }
                    }
                    try {
                        while (true) {
                            val line = withContext(io) { stream.next() } ?: break
                            heard = now()
                            // A keep-alive line: proof of life, nothing more.
                            if (line.isEmpty()) continue
                            val update = LichessPlay.gameUpdate(line) ?: continue
                            onGameUpdate(gameId, update)
                            // A move seen here is stored at once by a read,
                            // so the background job never notifies it later.
                            if (update is GameUpdate.State) refresh()
                            if (update is GameUpdate.Full) {
                                full = true
                                onSync(gameId, LiveSync.Live)
                            }
                            val state = when (update) {
                                is GameUpdate.Full -> update.game.state
                                is GameUpdate.State -> update.state
                            }
                            if (state.isOver) {
                                refresh()
                                return@launch
                            }
                        }
                    } finally {
                        watchdog.cancel()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: LichessException) {
                    backoff = e.retryAfterMillis ?: backoff
                } finally {
                    gameStream?.close()
                    gameStream = null
                }
                if (watched == gameId) onSync(gameId, LiveSync.Disconnected)
                // Waits before the next try; [tryNow] cuts the wait short.
                // Nothing shows the wait (developer, 2026-12-23).
                wake.tryReceive()
                retryAt = now() + backoff
                try {
                    withTimeoutOrNull(backoff) { wake.receive() }
                } finally {
                    retryAt = null
                }
                backoff = (backoff * 2).coerceAtMost(5 * 60_000L)
            }
        }
    }

    /** Asks for a read of everything; several asks before it runs make one. */
    fun refresh() {
        requests.trySend(Unit)
    }

    private suspend fun worker() {
        while (true) {
            requests.receive()
            try {
                readAll()
            } catch (e: CancellationException) {
                throw e
            } catch (e: LichessException) {
                problem = e.message
                e.retryAfterMillis?.let { delay(it) }
            }
        }
    }

    private suspend fun poll() {
        while (scope.isActive) {
            delay(pollMillis)
            refresh()
        }
    }

    private suspend fun eventLoop() {
        var backoff = 5_000L
        while (scope.isActive) {
            try {
                val stream = withContext(io) { api.events() }
                events = stream
                backoff = 5_000L
                // Lichess sends the current games on opening; one read
                // covers them all.
                refresh()
                while (true) {
                    val line = withContext(io) { stream.next() } ?: break
                    if (line.isNotEmpty() && LichessPlay.event(line) != null) refresh()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: LichessException) {
                backoff = e.retryAfterMillis ?: backoff
            } finally {
                events?.close()
                events = null
            }
            // The stream ended or failed: try again, waiting longer each time.
            delay(backoff)
            backoff = (backoff * 2).coerceAtMost(5 * 60_000L)
        }
    }

    /** One read: the ongoing list, compared with what is stored; the opponent's moves and endings found go to [notifier].
     * Also run on its own by the phone's background job. */
    suspend fun readAll() {
        val me = owner() ?: return
        val read = withContext(io) { api.ongoing() }
        // The side to move's real time left, from each game's deadline, and
        // your rating; a failed read keeps Lichess's own figure and the
        // rating last stored (the list still shows).
        val infos = try {
            withContext(io) { api.exportInfo(read.map { it.gameId }) }
        } catch (e: LichessException) {
            emptyMap()
        }
        val wall = wallNow()
        val stored = store.ongoing(me)
        val storedRatings = stored.associate { it.gameId to it.myRating }
        val listed = read.map { g ->
            val info = infos[g.gameId]
            val rating = if (g.myColor == Color.WHITE) info?.whiteRating else info?.blackRating
            g.copy(
                secondsLeft = info?.deadline?.let { ((it - wall) / 1000).coerceAtLeast(0) } ?: g.secondsLeft,
                myRating = rating ?: storedRatings[g.gameId],
            )
        }
        val listedIds = listed.map { it.gameId }.toSet()

        // Games stored as ongoing but no longer listed have ended. One that
        // cannot be downloaded now stays stored, and is tried at the next read.
        var failed: String? = null
        for (gone in stored.filter { it.gameId !in listedIds }) {
            try {
                val record = end(me, gone.gameId) ?: continue
                if (onBoard(gone.gameId)) {
                    notifier?.cancel(gone.gameId)
                } else if (endedByOpponent(record, gone, me.username, gone.gameId in acted)) {
                    notifier?.ended(record, me.username)
                }
            } catch (e: LichessException) {
                failed = e.message
            }
        }
        // Asked before the save, which sets it.
        val listedBefore = store.listedBefore(me)
        store.saveOngoing(me, listed)
        // The saved state now carries your actions in the listed games: a
        // later ending is told apart by the rules alone. Kept forever, it
        // silenced the opponent's resignation after any move from here.
        acted.removeAll(listedIds)
        notifier?.let { n ->
            val moved = opponentMoved(stored, listed, listedBefore).map { it.gameId }.toSet()
            val before = stored.associateBy { it.gameId }
            for (game in listed) {
                when {
                    // Seen on the board, or answered from elsewhere.
                    onBoard(game.gameId) || !game.isMyTurn -> n.cancel(game.gameId)
                    game.gameId in moved -> n.moved(game, before[game.gameId])
                }
            }
        }
        readAt = now()
        lastRead = wall
        fromDeadline = infos.filterValues { it.deadline != null }.keys
        games = sorted(listed)
        listRead = true
        problem = failed
    }

    /** A game that left the ongoing list: downloaded once and stored with
     * the finished games. Still in progress (the list may lag): kept. */
    private suspend fun end(me: Account, gameId: String): GameRecord? {
        val line = withContext(io) { api.exportGame(gameId) }
        return when (val parsed = Lichess.parse(line)) {
            is Parsed.Game -> {
                store.finish(me, parsed.record)
                onFinished(parsed.record)
                parsed.record
            }
            is Parsed.Ongoing -> null
            // Aborted, a variant, unreadable: nothing to keep.
            is Parsed.Skipped, is Parsed.Rejected -> {
                store.deleteOngoing(me, gameId)
                null
            }
        }
    }

    // --- Seeks: read when their page opens and after a post, never polled ---

    /** Whose [seeks] and [myRating] are. Not cleared by [restart]: the phone
     * restarts at every return to the app, with their page perhaps open. */
    private var seeksOwner: Account? = null

    /** The token's account; another one's seeks and rating are forgotten. */
    private fun seeksAccount(): Account? {
        val me = owner()
        if (me != seeksOwner) {
            seeksOwner = me
            seeks = null
            seeksProblem = null
            myRating = null
            myRatingProblem = null
        }
        return me
    }

    /** Reads your open seeks from the lobby. */
    suspend fun readSeeks() {
        val me = seeksAccount() ?: return
        try {
            seeks = withContext(io) { api.lobbySeeks() }.filter { it.username.equals(me.username, ignoreCase = true) }
            seeksProblem = null
        } catch (e: LichessException) {
            seeks = null
            seeksProblem = e.message ?: "Lichess could not be read."
        }
    }

    /** Reads your correspondence rating, which a seek's range is made from. */
    suspend fun readMyRating() {
        if (seeksAccount() == null) return
        try {
            myRating = withContext(io) { api.myRating() }
            myRatingProblem = null
        } catch (e: LichessException) {
            myRating = null
            myRatingProblem = e.message ?: "Lichess could not be read."
        }
    }

    /** Posts a seek, then reads the list again; null when done, else a
     * message for the user. */
    suspend fun postSeek(request: SeekRequest): String? {
        try {
            withContext(io) { api.postSeek(request) }
        } catch (e: LichessException) {
            return e.message ?: "The seek was not posted."
        }
        readSeeks()
        return null
    }

    // --- Playing, each action followed by a read ---

    /**
     * Runs a play action in game [gameId]. No answer at all means the
     * connection is gone: the game stream is closed at once (the game goes
     * Disconnected and reconnects) instead of waiting for its silence;
     * [Sent.Offline] makes the sending dialog say so.
     */
    private suspend fun play(gameId: String, action: () -> Unit): Sent = try {
        acted += gameId
        withContext(io) { action() }
        refresh()
        Sent.Done
    } catch (e: LichessException) {
        if (e.offline) {
            if (watched == gameId) closeInBackground(gameStream)
            Sent.Offline
        } else {
            Sent.Refused(e.message ?: "refused")
        }
    }

    suspend fun move(gameId: String, uci: String): Sent = play(gameId) { api.move(gameId, uci) }

    suspend fun resign(gameId: String): Sent = play(gameId) { api.resign(gameId) }

    /** Offers or accepts a draw ([accept] true), or declines one. */
    suspend fun draw(gameId: String, accept: Boolean): Sent = play(gameId) { api.draw(gameId, accept) }

    companion object {
        /** Your turn first, then the least time left, unlimited games (no
         * clock) after the timed ones; as the database orders them. */
        fun sorted(games: List<OngoingGame>): List<OngoingGame> = games.sortedWith(
            compareByDescending<OngoingGame> { it.isMyTurn }
                .thenBy { it.secondsLeft == null }
                .thenBy { it.secondsLeft ?: 0L }
                .thenBy { it.gameId },
        )
    }
}

/** A live game's connection to Lichess. Moves and offers are sent only
 * while [Live]. */
enum class LiveSync { Connecting, Live, Disconnected }

private fun monotonicMillis(): () -> Long {
    val start = TimeSource.Monotonic.markNow()
    return { start.elapsedNow().inWholeMilliseconds }
}

@OptIn(kotlin.time.ExperimentalTime::class)
private fun epochMillis(): Long = kotlin.time.Clock.System.now().toEpochMilliseconds()

/** The token owner's Lichess account. */
fun lichessAccount(owner: String?): Account? = owner?.let { Account(Site.Lichess, it) }
