package io.github.cigizeta.aio64.lichess

import io.github.cigizeta.aio64.chess.Color
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

/*
 * Playing Lichess correspondence games: what Aio64 reads from the Board API
 * and the challenge API. Only standard chess at correspondence speed is
 * supported (Lichess classifies unlimited games, with no clock and no days
 * per move, as correspondence too); everything else is dropped here, in one
 * place, so the rest of the app never sees a real-time game or a variant.
 */

/** The days per move Lichess accepts for seeks and challenges. */
val DAYS_PER_MOVE: List<Int> = listOf(1, 2, 3, 5, 7, 10, 14)

data class Player(val name: String, val rating: Int?, val title: String? = null)

/** One game from the ongoing list (`/api/account/playing`). [secondsLeft]
 * is null for unlimited games, which have no clock. */
data class OngoingGame(
    val gameId: String,
    val myColor: Color,
    val opponent: Player,
    val isMyTurn: Boolean,
    val secondsLeft: Long?,
    val fen: String,
    val lastMove: String?,
    val rated: Boolean,
    /** Your rating in this game. Not in the ongoing list: it comes from the
     * game's export ([ExportInfo]); null when unknown. */
    val myRating: Int? = null,
)

/** What the ongoing list lacks, from a game's export: when the side to move
 * runs out of time, in epoch milliseconds (null without a clock), and both
 * players' ratings. */
data class ExportInfo(val deadline: Long?, val whiteRating: Int?, val blackRating: Int?)

/** A challenge received (incoming) or sent (outgoing). [daysPerTurn] is
 * null for an unlimited challenge, which Aio64 only receives, never sends. */
data class Challenge(
    val id: String,
    val incoming: Boolean,
    val challenger: Player,
    val destination: Player,
    val rated: Boolean,
    /** The challenger's color choice: "white", "black" or "random". */
    val color: String,
    val daysPerTurn: Int?,
)

data class ChallengeLists(val incoming: List<Challenge>, val outgoing: List<Challenge>)

/** A correspondence seek in the lobby (`/lobby/seeks`, undocumented). */
data class Seek(val id: String, val username: String, val rating: Int?, val days: Int?, val rated: Boolean, val color: String?)

/** What the event stream reports. Anything not about correspondence
 * standard chess is dropped. */
sealed interface LichessEvent {
    data class GameStart(val gameId: String) : LichessEvent
    data class GameFinish(val gameId: String) : LichessEvent
    /** A challenge appeared, was canceled or declined: re-read the lists. */
    data object ChallengesChanged : LichessEvent
}

/** The state of one game, from its stream. [moves] in UCI from
 * [initialFen] (null: the standard start). Clocks in milliseconds, null for
 * unlimited games. [status]: "started" while in progress, else how it ended. */
data class GameState(
    val moves: List<String>,
    val whiteMillis: Long?,
    val blackMillis: Long?,
    val status: String,
    val winner: Color?,
    val whiteOffersDraw: Boolean,
    val blackOffersDraw: Boolean,
) {
    val isOver: Boolean get() = status != "started" && status != "created"
}

/** The first message of a game stream: who plays, and the state. */
data class GameFull(
    val gameId: String,
    val white: Player,
    val black: Player,
    val rated: Boolean,
    val initialFen: String?,
    val state: GameState,
)

sealed interface GameUpdate {
    data class Full(val game: GameFull) : GameUpdate
    data class State(val state: GameState) : GameUpdate
}

/** The scopes a token grants and when it expires (epoch milliseconds, null
 * for never). */
data class TokenInfo(val scopes: Set<String>, val expires: Long?)

/** The scopes Aio64 needs. */
val REQUIRED_SCOPES: Set<String> = setOf("board:play", "challenge:read", "challenge:write")

object LichessPlay {
    private val json = Json { ignoreUnknownKeys = true }

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull
    private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull
    private fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull
    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
    private fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray

    private fun parse(text: String): JsonElement? = runCatching { json.parseToJsonElement(text) }.getOrNull()
    private fun parseObject(text: String): JsonObject? = parse(text) as? JsonObject

    /** A variant given as an object (`{"key": "standard"}`) or a string. */
    private fun JsonObject.variantKey(): String? = obj("variant")?.str("key") ?: str("variant")

    private fun isStandard(o: JsonObject): Boolean = (o.variantKey() ?: "standard") == "standard"

    private fun color(text: String?): Color? = when (text) {
        "white" -> Color.WHITE
        "black" -> Color.BLACK
        else -> null
    }

    /** `/api/account/playing`: correspondence standard games only. */
    fun ongoing(text: String): List<OngoingGame> {
        val games = parseObject(text)?.arr("nowPlaying") ?: return emptyList()
        return games.mapNotNull { element ->
            val g = element as? JsonObject ?: return@mapNotNull null
            if (g.str("speed") != "correspondence" || !isStandard(g)) return@mapNotNull null
            val id = g.str("gameId") ?: return@mapNotNull null
            val myColor = color(g.str("color")) ?: return@mapNotNull null
            val opponent = g.obj("opponent")
            OngoingGame(
                gameId = id,
                myColor = myColor,
                opponent = Player(
                    name = opponent?.str("username") ?: "?",
                    rating = opponent?.int("rating"),
                ),
                isMyTurn = g.bool("isMyTurn") == true,
                secondsLeft = g.long("secondsLeft"),
                fen = g.str("fen") ?: return@mapNotNull null,
                lastMove = g.str("lastMove")?.takeIf { it.isNotEmpty() },
                rated = g.bool("rated") == true,
            )
        }
    }

    /** The games export (NDJSON, one game a line), by game ID. A deadline is
     * the last move's time plus the days per move. */
    fun exportInfo(text: String): Map<String, ExportInfo> = text.lineSequence()
        .mapNotNull { line -> parseObject(line.trim()) }
        .mapNotNull { g ->
            val id = g.str("id") ?: return@mapNotNull null
            val days = g.int("daysPerTurn")
            val last = g.long("lastMoveAt") ?: g.long("createdAt")
            val players = g.obj("players")
            id to ExportInfo(
                deadline = if (days != null && last != null) last + days * 86_400_000L else null,
                whiteRating = players?.obj("white")?.int("rating"),
                blackRating = players?.obj("black")?.int("rating"),
            )
        }
        .toMap()

    private fun challengeUser(o: JsonObject?): Player =
        Player(name = o?.str("name") ?: o?.str("id") ?: "?", rating = o?.int("rating"), title = o?.str("title"))

    /** One ChallengeJson; null unless standard chess, correspondence or
     * unlimited. [incoming] is used when the JSON has no direction. */
    fun challenge(o: JsonObject, incoming: Boolean): Challenge? {
        if (!isStandard(o)) return null
        val tc = o.obj("timeControl") ?: return null
        val days = when (tc.str("type")) {
            "correspondence" -> tc.int("daysPerTurn") ?: return null
            "unlimited" -> null
            else -> return null
        }
        return Challenge(
            id = o.str("id") ?: return null,
            incoming = when (o.str("direction")) {
                "in" -> true
                "out" -> false
                else -> incoming
            },
            challenger = challengeUser(o.obj("challenger")),
            destination = challengeUser(o.obj("destUser")),
            rated = o.bool("rated") == true,
            color = o.str("color") ?: "random",
            daysPerTurn = days,
        )
    }

    /** `GET /api/challenge`. */
    fun challenges(text: String): ChallengeLists {
        val o = parseObject(text) ?: return ChallengeLists(emptyList(), emptyList())
        fun list(key: String, incoming: Boolean) =
            o.arr(key).orEmpty().mapNotNull { (it as? JsonObject)?.let { c -> challenge(c, incoming) } }
        return ChallengeLists(list("in", true), list("out", false))
    }

    /** `/lobby/seeks`: every correspondence seek in the lobby. */
    fun seeks(text: String): List<Seek> {
        val list = parse(text) as? JsonArray ?: return emptyList()
        return list.mapNotNull { element ->
            val s = element as? JsonObject ?: return@mapNotNull null
            if (!isStandard(s)) return@mapNotNull null
            Seek(
                id = s.str("id") ?: return@mapNotNull null,
                username = s.str("username") ?: return@mapNotNull null,
                rating = s.int("rating"),
                days = s.int("days"),
                rated = s.int("mode") == 1,
                // "white" or "black"; anything else (empty, random) is no choice.
                color = s.str("color")?.takeIf { it == "white" || it == "black" },
            )
        }
    }

    /** One line of the event stream; null for anything to ignore. */
    fun event(line: String): LichessEvent? {
        val o = parseObject(line) ?: return null
        return when (o.str("type")) {
            "gameStart", "gameFinish" -> {
                val game = o.obj("game") ?: return null
                if (game.str("speed") != "correspondence" || !isStandard(game)) return null
                val id = game.str("gameId") ?: game.str("id") ?: return null
                if (o.str("type") == "gameStart") LichessEvent.GameStart(id) else LichessEvent.GameFinish(id)
            }
            "challenge", "challengeCanceled", "challengeDeclined" -> LichessEvent.ChallengesChanged
            else -> null
        }
    }

    private fun state(o: JsonObject): GameState = GameState(
        moves = o.str("moves")?.split(' ')?.filter { it.isNotEmpty() }.orEmpty(),
        whiteMillis = o.long("wtime"),
        blackMillis = o.long("btime"),
        status = o.str("status") ?: "started",
        winner = color(o.str("winner")),
        whiteOffersDraw = o.bool("wdraw") == true,
        blackOffersDraw = o.bool("bdraw") == true,
    )

    private fun gamePlayer(o: JsonObject?): Player =
        Player(name = o?.str("name") ?: o?.str("id") ?: "?", rating = o?.int("rating"), title = o?.str("title"))

    /** One line of a game stream; null for anything to ignore (chat,
     * opponent gone, unreadable lines). */
    fun gameUpdate(line: String): GameUpdate? {
        val o = parseObject(line) ?: return null
        return when (o.str("type")) {
            "gameFull" -> {
                val id = o.str("id") ?: return null
                val fen = o.str("initialFen")?.takeIf { it != "startpos" && it.isNotEmpty() }
                GameUpdate.Full(
                    GameFull(
                        gameId = id,
                        white = gamePlayer(o.obj("white")),
                        black = gamePlayer(o.obj("black")),
                        rated = o.bool("rated") == true,
                        initialFen = fen,
                        state = state(o.obj("state") ?: return null),
                    ),
                )
            }
            "gameState" -> GameUpdate.State(state(o))
            else -> null
        }
    }

    /** `GET /api/account`: the token owner's username. */
    fun accountName(text: String): String? = parseObject(text)?.str("username")

    /** `POST /api/token`: the token just issued. */
    fun accessToken(text: String): String? = parseObject(text)?.str("access_token")

    /** `POST /api/token/test`: what Lichess says of [token], or null if it
     * does not know it. Scopes come as one comma-separated string. */
    fun tokenInfo(text: String, token: String): TokenInfo? {
        val entry = parseObject(text)?.obj(token) ?: return null
        val scopes = entry.str("scopes")?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()
        return TokenInfo(scopes, entry.long("expires"))
    }

    /** `POST /api/board/seek` for correspondence: `{"id": ...}`. */
    fun seekId(text: String): String? = parseObject(text)?.str("id")
}
