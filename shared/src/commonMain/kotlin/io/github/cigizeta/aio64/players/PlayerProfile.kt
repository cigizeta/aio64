package io.github.cigizeta.aio64.players

import io.github.cigizeta.aio64.lichess.LichessPlay
import io.github.cigizeta.aio64.lichess.LichessProfile
import io.github.cigizeta.aio64.settings.Site
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/**
 * A player's public profile, the same card for both sites: no online
 * status, and no win, loss or draw records (with several of your accounts
 * tracked, they would be ambiguous).
 */
data class PlayerProfile(
    val site: Site,
    val username: String,
    val title: String?,
    /** A country or flag code as the site gives it ("IT"); null if none. */
    val country: String?,
    /** When the account was created, epoch milliseconds. */
    val memberSince: Long?,
    /** Standard chess ratings, the slowest (correspondence or daily) first. */
    val ratings: List<RatingLine>,
    /** The official profile page. */
    val url: String,
    /** Closed or disabled on its site. */
    val closed: Boolean = false,
)

data class RatingLine(val name: String, val rating: Int, val games: Int?, val provisional: Boolean = false)

/** A failed profile read, with a message fit for the user. */
class ProfileException(message: String) : Exception(message)

/** Reads profiles; blocking. */
interface Profiles {
    /** Null when the player does not exist. */
    fun profile(site: Site, username: String): PlayerProfile?

    /** Lichess usernames starting with [term] (see [suggestTerm]). */
    fun suggest(term: String): List<io.github.cigizeta.aio64.lichess.PlayerHit> = emptyList()
}

/**
 * Suggestions in a fixed order: shortest name first (Lichess's own rule,
 * so an exact match always leads), then alphabetical ignoring case, then
 * by exact spelling, so the order never depends on how Lichess happens
 * to send names of equal length (its code leaves those unordered).
 */
fun sortSuggestions(hits: List<io.github.cigizeta.aio64.lichess.PlayerHit>): List<io.github.cigizeta.aio64.lichess.PlayerHit> =
    hits.sortedWith(compareBy({ it.name.length }, { it.name.lowercase() }, { it.name }))

/** The term to ask suggestions for, or null: Lichess only, from 4
 * characters (shorter terms match too many players). */
fun suggestTerm(site: Site, text: String): String? =
    text.trim().takeIf { site == Site.Lichess && it.length >= 4 }

object ProfileParsers {
    private val json = Json { ignoreUnknownKeys = true }

    /** Lichess's ratings shown, in this order (puzzles and variants left out). */
    private val LICHESS_ORDER = listOf(
        "correspondence" to "Correspondence",
        "classical" to "Classical",
        "rapid" to "Rapid",
        "blitz" to "Blitz",
        "bullet" to "Bullet",
        "ultraBullet" to "UltraBullet",
    )

    /** Chess.com's /stats keys shown, in this order. */
    private val CHESSCOM_ORDER = listOf(
        "chess_daily" to "Daily",
        "chess_rapid" to "Rapid",
        "chess_blitz" to "Blitz",
        "chess_bullet" to "Bullet",
    )

    /** Lichess `GET /api/user/{username}`; null if unreadable. */
    fun lichess(text: String): PlayerProfile? = LichessPlay.profile(text)?.toPlayerProfile()

    fun LichessProfile.toPlayerProfile(): PlayerProfile = PlayerProfile(
        site = Site.Lichess,
        username = username,
        title = title,
        country = flag,
        memberSince = createdAt,
        // Unplayed ratings are Lichess's default guesses: left out.
        ratings = LICHESS_ORDER.mapNotNull { (key, name) ->
            ratings[key]?.takeIf { it.games > 0 }?.let { RatingLine(name, it.rating, it.games, it.provisional) }
        },
        url = url,
        closed = disabled,
    )

    /**
     * Chess.com `GET /pub/player/{username}` ([player]) and its `/stats`
     * ([stats], null when unreadable: the card shows no ratings then).
     */
    fun chessCom(player: String, stats: String?): PlayerProfile? {
        val p = obj(player) ?: return null
        val username = p.str("username") ?: return null
        val s = stats?.let { obj(it) }
        val ratings = CHESSCOM_ORDER.mapNotNull { (key, name) ->
            val mode = s?.get(key) as? JsonObject ?: return@mapNotNull null
            val rating = (mode["last"] as? JsonObject)?.int("rating") ?: return@mapNotNull null
            val record = mode["record"] as? JsonObject
            val games = record?.let { r -> listOf("win", "loss", "draw").sumOf { r.int(it) ?: 0 } }
            RatingLine(name, rating, games)
        }
        val url = p.str("url") ?: "https://www.chess.com/member/$username"
        return PlayerProfile(
            site = Site.ChessCom,
            // Chess.com's "username" is in lower case; the profile URL ends
            // with the name as the player writes it.
            username = url.substringAfterLast('/').takeIf { it.equals(username, ignoreCase = true) } ?: username,
            title = p.str("title"),
            // "https://api.chess.com/pub/country/IT" -> "IT".
            country = p.str("country")?.substringAfterLast('/')?.takeIf { it.isNotEmpty() },
            memberSince = p.long("joined")?.let { it * 1000 },
            ratings = ratings,
            url = url,
            closed = p.str("status")?.startsWith("closed") == true,
        )
    }

    private fun obj(text: String): JsonObject? = runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonObject
    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull
    private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull

    /** Whether Challenge shows on [profile]: Lichess only, not yourself
     * ([owner], the token's user), and only with a token. */
    fun canChallenge(profile: PlayerProfile, owner: String?): Boolean =
        profile.site == Site.Lichess && owner != null && !profile.closed &&
            !profile.username.equals(owner, ignoreCase = true)
}
