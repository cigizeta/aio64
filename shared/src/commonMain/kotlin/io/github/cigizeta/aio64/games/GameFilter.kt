package io.github.cigizeta.aio64.games

import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.Site

/** An opponent suggested while typing: a name on a site, with how many of
 * your games were against them. */
data class OpponentSuggestion(val site: Site, val name: String, val games: Int)

enum class Speed(private val title: String) {
    Bullet("Bullet"), Blitz("Blitz"), Rapid("Rapid"), Classical("Classical"), Daily("Daily");

    /** As stored in the database, the same for both sites. */
    val key: String get() = name.lowercase()

    /** In [site]'s own word: games with days per move are "Daily" on
     * Chess.com, "Correspondence" on Lichess (developer, 2026-12-24). */
    fun title(site: Site): String = if (this == Daily && site == Site.Lichess) "Correspondence" else title
}

/**
 * The speed of a time control, as Lichess derives it: from the estimated
 * duration, initial + 40 x increment seconds. "3d" (days per move) and "-"
 * (no clock) are daily.
 */
fun speedOf(timeControl: String): Speed {
    val m = Regex("""^(\d+)\+(\d+)$""").find(timeControl) ?: return Speed.Daily
    val estimate = m.groupValues[1].toLong() + 40 * m.groupValues[2].toLong()
    return when {
        estimate < 180 -> Speed.Bullet
        estimate < 480 -> Speed.Blitz
        estimate < 1500 -> Speed.Rapid
        else -> Speed.Classical
    }
}

/** The result from the account's side. */
enum class Outcome(val title: String) { Won("Won"), Drawn("Drawn"), Lost("Lost") }

/** Terminations as stored, with titles for the filter. */
val TERMINATIONS: List<Pair<String, String>> = listOf(
    "checkmate" to "Checkmate",
    "resignation" to "Resignation",
    "time" to "Time",
    "time-insufficient" to "Time vs insufficient material",
    "abandonment" to "Abandonment",
    "stalemate" to "Stalemate",
    "agreement" to "Agreement",
    "repetition" to "Repetition",
    "fifty-move" to "Fifty-move rule",
    "insufficient" to "Insufficient material",
    "other" to "Other",
)

/**
 * The All Games filters; each narrows the list. The sets list the values
 * kept (checked); an empty set means any (all checked). Colors and
 * outcomes are from the account's side (the game's player whose name is the
 * account's username). Dates are epoch milliseconds (moments: the start
 * of a local day), [to] exclusive.
 */
data class GameFilter(
    val accounts: Set<Account> = emptySet(),
    /** Part of the opponent's name ("contains", ignoring case); with
     * [opponentSite], the exact name of an opponent picked from the
     * suggestions. */
    val opponent: String = "",
    /** Set when the opponent was picked: that name on that site only (the
     * same name on two sites is usually two people). */
    val opponentSite: Site? = null,
    /** True: the account played White; false: Black. */
    val playedWhite: Set<Boolean> = emptySet(),
    val outcomes: Set<Outcome> = emptySet(),
    val terminations: Set<String> = emptySet(),
    val speeds: Set<Speed> = emptySet(),
    /** True: rated; false: casual. */
    val rated: Set<Boolean> = emptySet(),
    val from: Long? = null,
    val to: Long? = null,
    /** True: from a custom start position (thematic); false: standard. */
    val thematic: Set<Boolean> = emptySet(),
) {
    val isEmpty: Boolean get() = this == GameFilter()
}

/** One row of All Games. */
data class GameSummary(
    val account: Account,
    val siteId: String,
    val white: String,
    val black: String,
    val whiteRating: Int?,
    val blackRating: Int?,
    val result: String,
    val termination: String,
    val speed: Speed,
    val rated: Boolean,
    val endedAt: Long,
    val thematic: Boolean,
    /** False when a custom start position has Black to move. */
    val whiteMovesFirst: Boolean = true,
    /** The game's review, one class code per ply, or null. */
    val reviewClasses: String? = null,
    /** Whether each side made a move: a shorter game is not reviewed. */
    val reviewable: Boolean = true,
    /** The review's losses, for the accuracy; null without a review, or in
     * one made before they were kept. */
    val reviewLosses: String? = null,
)
