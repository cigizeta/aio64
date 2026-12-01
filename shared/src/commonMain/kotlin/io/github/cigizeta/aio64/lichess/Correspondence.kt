package io.github.cigizeta.aio64.lichess

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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

/**
 * Keeps the Ongoing state of the one Lichess token's account: its
 * correspondence games, its challenges (received and sent), its seeks.
 *
 * Lichess reports games starting and finishing, and challenges, on the
 * event stream, but no event tells of an opponent's move in a game whose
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
) {
    /** The ongoing games: your turn first, then the least time left. */
    var games: List<OngoingGame> by mutableStateOf(emptyList())
        private set

    var challenges: ChallengeLists by mutableStateOf(ChallengeLists(emptyList(), emptyList()))
        private set

    /** Your seeks in the lobby, or null when they cannot be read (the
     * endpoint is undocumented): their rows are then hidden. */
    var seeks: List<Seek>? by mutableStateOf(null)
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
        challenges = ChallengeLists(emptyList(), emptyList())
        seeks = null
        problem = null
        if (owner() == null) return
        jobs = listOf(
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
        events?.close()
        events = null
        watch(null)
    }

    // --- The one game stream: the live game on the board ---

    /** Called with every update of the watched game, on the UI thread. */
    var onGameUpdate: (gameId: String, update: GameUpdate) -> Unit = { _, _ -> }

    private var watched: String? = null
    private var gameJob: Job? = null

    @kotlin.concurrent.Volatile private var gameStream: LineStream? = null

    /**
     * Follows game [gameId] (null: none): at most one game stream is open,
     * the live game on the board. A stream starts with the game's full
     * state, so a game selected again is always current. When the game is
     * over, a read follows, which moves it to the finished games.
     */
    fun watch(gameId: String?) {
        if (gameId == watched) return
        gameJob?.cancel()
        gameStream?.close()
        gameStream = null
        watched = gameId
        if (gameId == null || owner() == null) return
        gameJob = scope.launch {
            var backoff = 5_000L
            while (watched == gameId) {
                try {
                    val stream = withContext(io) { api.gameStream(gameId) }
                    gameStream = stream
                    backoff = 5_000L
                    while (true) {
                        val line = withContext(io) { stream.next() } ?: break
                        val update = LichessPlay.gameUpdate(line) ?: continue
                        onGameUpdate(gameId, update)
                        val state = when (update) {
                            is GameUpdate.Full -> update.game.state
                            is GameUpdate.State -> update.state
                        }
                        if (state.isOver) {
                            refresh()
                            return@launch
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: LichessException) {
                    backoff = e.retryAfterMillis ?: backoff
                } finally {
                    gameStream?.close()
                    gameStream = null
                }
                delay(backoff)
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
                // Lichess sends the current games and challenges on opening;
                // one read covers them all.
                refresh()
                while (true) {
                    val line = withContext(io) { stream.next() } ?: break
                    if (LichessPlay.event(line) != null) refresh()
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

    /** One read: the ongoing list, challenges and seeks, compared with what
     * is stored. Internal for tests. */
    internal suspend fun readAll() {
        val me = owner() ?: return
        val listed = withContext(io) { api.ongoing() }
        val listedIds = listed.map { it.gameId }.toSet()

        // Games stored as ongoing but no longer listed have ended. One that
        // cannot be downloaded now stays stored, and is tried at the next read.
        var failed: String? = null
        for (gone in store.ongoing(me).filter { it.gameId !in listedIds }) {
            try {
                end(me, gone.gameId)
            } catch (e: LichessException) {
                failed = e.message
            }
        }
        store.saveOngoing(me, listed)
        games = sorted(listed)

        challenges = withContext(io) { api.challenges() }
        seeks = try {
            withContext(io) { api.lobbySeeks() }.filter { it.username.equals(me.username, ignoreCase = true) }
        } catch (e: LichessException) {
            null
        }
        problem = failed
    }

    /** A game that left the ongoing list: downloaded once and stored with
     * the finished games. Still in progress (the list may lag): kept. */
    private suspend fun end(me: Account, gameId: String) {
        val line = withContext(io) { api.exportGame(gameId) }
        when (val parsed = Lichess.parse(line)) {
            is Parsed.Game -> {
                store.finish(me, parsed.record)
                onFinished(parsed.record)
            }
            is Parsed.Ongoing -> Unit
            // Aborted, a variant, unreadable: nothing to keep.
            is Parsed.Skipped, is Parsed.Rejected -> store.deleteOngoing(me, gameId)
        }
    }

    // --- Actions, each followed by a read ---

    /** Runs [action]; null when done, else a message for the user. */
    private suspend fun act(action: () -> Unit): String? = try {
        withContext(io) { action() }
        refresh()
        null
    } catch (e: LichessException) {
        e.message
    }

    suspend fun accept(challenge: Challenge): String? = act { api.acceptChallenge(challenge.id) }

    suspend fun decline(challenge: Challenge): String? = act { api.declineChallenge(challenge.id) }

    suspend fun cancel(challenge: Challenge): String? = act { api.cancelChallenge(challenge.id) }

    suspend fun postSeek(request: GameRequest): String? = act { api.postSeek(request) }

    suspend fun challenge(username: String, request: GameRequest): String? = act { api.createChallenge(username, request) }

    suspend fun move(gameId: String, uci: String): String? = act { api.move(gameId, uci) }

    suspend fun resign(gameId: String): String? = act { api.resign(gameId) }

    /** Offers or accepts a draw ([accept] true), or declines one. */
    suspend fun draw(gameId: String, accept: Boolean): String? = act { api.draw(gameId, accept) }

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

/** The token owner's Lichess account. */
fun lichessAccount(owner: String?): Account? = owner?.let { Account(Site.Lichess, it) }
