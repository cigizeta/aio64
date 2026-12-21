package io.github.cigizeta.aio64.lichess

/** A failed Lichess request, with a message fit for the user. [retryAfterMillis]
 * is set when Lichess asked to slow down (HTTP 429). [offline]: no answer
 * came at all (no network, a timeout), as opposed to Lichess refusing. */
class LichessException(
    message: String,
    val retryAfterMillis: Long? = null,
    val offline: Boolean = false,
) : Exception(message)

/** How a play action went: done, not sent for lack of a connection, or
 * refused by Lichess with a message for the user. */
sealed interface Sent {
    data object Done : Sent
    data object Offline : Sent
    data class Refused(val message: String) : Sent
}

/** An open NDJSON stream. [next] blocks until a line arrives and returns null
 * when the stream ends; [close] ends it from another thread. Lichess's
 * keep-alive lines come back as empty strings: they prove the connection
 * alive, and the reader drops them at once. */
interface LineStream : AutoCloseable {
    fun next(): String?
}

/** How Aio64 asks for a correspondence game, as a seek or a challenge.
 * Always with days per move: Aio64 never asks for unlimited games, and a
 * seek without days would be a real-time 10+5 seek. */
data class GameRequest(val days: Int, val rated: Boolean, val color: String) {
    init {
        require(days in DAYS_PER_MOVE) { "days per move must be one of $DAYS_PER_MOVE" }
        require(color in setOf("white", "black", "random")) { "color must be white, black or random" }
    }
}

/** The two requests that check a token before it is stored. They block. */
interface TokenApi {
    /** The token owner's username. */
    fun accountName(): String

    /** The scopes and expiry of [token], or null if Lichess does not know it. */
    fun tokenInfo(token: String): TokenInfo?
}

/**
 * The Lichess endpoints Aio64 uses to play correspondence games, behind an
 * interface so the logic can be tested without the network. Calls block:
 * run them off the UI thread. Results are already filtered to standard
 * correspondence chess (LichessPlay). Every call except [playerAutocomplete]
 * and [user] uses the token.
 */
interface LichessApi {
    fun ongoing(): List<OngoingGame>

    /** When the side to move runs out of time in each of [gameIds], in
     * epoch milliseconds: the last move's time plus the days per move (in
     * correspondence, each move gives back the whole time). One request for
     * all; games without a clock are left out. */
    fun deadlines(gameIds: List<String>): Map<String, Long>

    fun challenges(): ChallengeLists

    /** Every correspondence seek in the lobby. Undocumented endpoint: it may
     * change or fail without notice. */
    fun lobbySeeks(): List<Seek>

    /** Posts a correspondence seek; returns its ID. */
    fun postSeek(request: GameRequest): String

    fun acceptChallenge(id: String)

    fun declineChallenge(id: String)

    fun cancelChallenge(id: String)

    fun move(gameId: String, uci: String)

    fun resign(gameId: String)

    /** Offers or accepts a draw ([accept] true), or declines one (false). */
    fun draw(gameId: String, accept: Boolean)

    /** The finished game as one NDJSON line of Lichess's game export, for
     * the games database (games.Lichess.parse). */
    fun exportGame(gameId: String): String

    /** The event stream: games starting and finishing, challenges. */
    fun events(): LineStream

    /** One game's stream: first its full state, then every change. */
    fun gameStream(gameId: String): LineStream
}
