package io.github.cigizeta.aio64.games

import io.github.cigizeta.aio64.chess.Pgn
import io.github.cigizeta.aio64.chess.PgnException
import io.github.cigizeta.aio64.settings.Site
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

private val json = Json { ignoreUnknownKeys = true }

private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull
private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull
private fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull
private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

private fun parseObject(text: String): JsonObject? = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()

/** Lichess's game export (one NDJSON line per game). */
object Lichess {
    private val ONGOING = setOf("created", "started")
    private val UNPLAYED = setOf("aborted", "noStart")
    private val STANDARD = setOf("standard", "fromPosition")
    private val TERMINATIONS = mapOf(
        "mate" to "checkmate",
        "resign" to "resignation",
        "stalemate" to "stalemate",
        // Lichess's "timeout": the opponent left and the win was claimed.
        "timeout" to "abandonment",
    )

    /** How a game ended, as stored: from Lichess's [status], whether someone
     * [won], and the moves [replayed]. */
    internal fun termination(status: String, won: Boolean, replayed: Replayed): String = when (status) {
        "draw" -> inferDraw(replayed)
        "outoftime" -> if (won) "time" else "time-insufficient"
        else -> TERMINATIONS[status] ?: "other"
    }

    private fun playerName(player: JsonObject?): String {
        player?.obj("user")?.str("name")?.let { return it }
        return player?.int("aiLevel")?.let { "Stockfish level $it" } ?: "Anonymous"
    }

    fun parse(line: String): Parsed {
        val game = parseObject(line) ?: return Parsed.Rejected("unreadable JSON")
        val id = game.str("id")
        val status = game.str("status")
        val createdAt = game.long("createdAt")
        if (id == null || status == null || createdAt == null) return Parsed.Rejected("missing ID, status or creation time")
        // Checked first: nothing of a game in progress is kept but its ID.
        if (status in ONGOING) return Parsed.Ongoing(id, createdAt)
        val variant = game.str("variant") ?: "standard"
        if (status in UNPLAYED) return Parsed.Skipped(id, aborted = true)
        if (variant !in STANDARD) return Parsed.Skipped(id)
        val endedAt = game.long("lastMoveAt") ?: return Parsed.Rejected("$id: no end time")

        val initialFen = if (variant == "fromPosition") game.str("initialFen") else null
        val sans = game.str("moves")?.split(' ')?.filter { it.isNotEmpty() }.orEmpty()
        val replayed = try {
            replaySan(initialFen, sans)
        } catch (e: IllegalArgumentException) {
            return Parsed.Rejected("$id: ${e.message}")
        }
        val winner = game.str("winner")
        val termination = termination(status, won = winner != null, replayed)
        val clock = game.obj("clock")
        val timeControl = when {
            clock != null -> "${clock.int("initial") ?: 0}+${clock.int("increment") ?: 0}"
            game.int("daysPerTurn") != null -> "${game.int("daysPerTurn")}d"
            else -> "-"
        }
        val players = game.obj("players")
        return Parsed.Game(
            GameRecord(
                site = Site.Lichess,
                siteId = id,
                white = playerName(players?.obj("white")),
                black = playerName(players?.obj("black")),
                whiteRating = players?.obj("white")?.int("rating"),
                blackRating = players?.obj("black")?.int("rating"),
                result = when (winner) { "white" -> "1-0"; "black" -> "0-1"; else -> "1/2-1/2" },
                termination = termination,
                timeControl = timeControl,
                rated = game.bool("rated") == true,
                startedAt = createdAt,
                endedAt = endedAt,
                initialFen = initialFen,
                moves = replayed.moves,
            ),
        )
    }
}

/** Chess.com's monthly archives (one JSON object per game). */
object ChessCom {
    private val DRAWS = setOf("agreed", "repetition", "stalemate", "insufficient", "50move", "timevsinsufficient")
    private val TERMINATIONS = mapOf(
        "checkmated" to "checkmate",
        "resigned" to "resignation",
        "timeout" to "time",
        "abandoned" to "abandonment",
        "stalemate" to "stalemate",
        "agreed" to "agreement",
        "repetition" to "repetition",
        "50move" to "fifty-move",
        "insufficient" to "insufficient",
        "timevsinsufficient" to "time-insufficient",
    )
    private val ID = Regex("""/game/(live|daily)/(\d+)""")
    private val DAILY = Regex("""^1/(\d+)$""")
    private val LIVE = Regex("""^(\d+)(?:\+(\d+))?$""")
    private val DATE = Regex("""^(\d{4})\.(\d{2})\.(\d{2})$""")
    private val TIME = Regex("""^(\d{2}):(\d{2}):(\d{2})$""")

    /** "180+2", "600+0", "3d" (daily: seconds per move as days), or "-". */
    fun timeControl(value: String?): String {
        if (value == null || value == "-") return "-"
        DAILY.find(value)?.let { return "${(it.groupValues[1].toLong() + 43_200) / 86_400}d" }
        LIVE.find(value)?.let { return "${it.groupValues[1]}+${it.groupValues[2].ifEmpty { "0" }}" }
        return value
    }

    fun parse(text: String): Parsed = parseObject(text)?.let { parse(it) } ?: Parsed.Rejected("unreadable JSON")

    fun parse(game: JsonElement): Parsed = (game as? JsonObject)?.let { parseGame(it) } ?: Parsed.Rejected("not an object")

    private fun parseGame(game: JsonObject): Parsed {
        // Live and daily games are numbered separately: the kind is part of the ID.
        val siteId = ID.find(game.str("url").orEmpty())?.let { "${it.groupValues[1]}/${it.groupValues[2]}" }
            ?: game.str("uuid")
            ?: return Parsed.Rejected("game without URL or UUID")
        if (game.str("rules") != "chess") return Parsed.Skipped(siteId)
        val pgn = game.str("pgn")
        val endTime = game.long("end_time")
        val white = game.obj("white") ?: return Parsed.Rejected("$siteId: no white player")
        val black = game.obj("black") ?: return Parsed.Rejected("$siteId: no black player")
        val whiteResult = white.str("result")
        val blackResult = black.str("result")
        // Aborted: no result, nothing to keep, nothing to report, as Lichess's
        // aborted games (developer, 2026-12-23).
        if (whiteResult == "aborted" && blackResult == "aborted") return Parsed.Skipped(siteId, aborted = true)
        if (pgn == null || endTime == null || whiteResult == null || blackResult == null) {
            return Parsed.Rejected("$siteId: missing PGN, end time or result")
        }
        val (result, ending) = when {
            whiteResult == "win" -> "1-0" to blackResult
            blackResult == "win" -> "0-1" to whiteResult
            whiteResult in DRAWS && blackResult in DRAWS -> "1/2-1/2" to whiteResult
            else -> return Parsed.Rejected("$siteId: unfinished or unknown result $whiteResult/$blackResult")
        }
        val parsed = try {
            Pgn.read(pgn).singleOrNull() ?: return Parsed.Rejected("$siteId: no game in PGN")
        } catch (e: PgnException) {
            return Parsed.Rejected("$siteId: ${e.message}")
        }
        val startFen = parsed.tree.root.position.fen
        val headers = parsed.headers
        val startedAt = game.long("start_time")?.let { it * 1000 } ?: run {
            val d = DATE.find(headers["UTCDate"].orEmpty())
            val t = TIME.find(headers["UTCTime"].orEmpty())
            if (d != null && t != null) {
                epochMillisUtc(
                    d.groupValues[1].toInt(), d.groupValues[2].toInt(), d.groupValues[3].toInt(),
                    t.groupValues[1].toInt(), t.groupValues[2].toInt(), t.groupValues[3].toInt(),
                )
            } else {
                null
            }
        }
        return Parsed.Game(
            GameRecord(
                site = Site.ChessCom,
                siteId = siteId,
                white = white.str("username") ?: "?",
                black = black.str("username") ?: "?",
                whiteRating = white.int("rating"),
                blackRating = black.int("rating"),
                result = result,
                termination = TERMINATIONS[ending] ?: "other",
                timeControl = timeControl(game.str("time_control")),
                rated = game.bool("rated") == true,
                startedAt = startedAt,
                endedAt = endTime * 1000,
                initialFen = startFen.takeUnless { isStandardStart(it) },
                moves = parsed.tree.end.path().map { it.move!!.uci },
            ),
        )
    }
}
