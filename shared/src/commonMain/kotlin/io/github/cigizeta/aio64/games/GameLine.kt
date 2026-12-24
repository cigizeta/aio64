package io.github.cigizeta.aio64.games

import io.github.cigizeta.aio64.settings.Account

/**
 * What one row of any game list shows, whatever the game's source.
 * Neutral (White, Black, the result from White's side), plus [mine]: the
 * result for you when one of your accounts played the game, else null.
 */
data class GameLine(
    val date: String,
    val white: String,
    val whiteElo: Int?,
    val black: String,
    val blackElo: Int?,
    /** "1-0", "1/2-1/2", "0-1" or "*". */
    val result: String,
    /** The event, or for your games the site and speed. */
    val where: String,
    val mine: Outcome?,
    val whiteIsYou: Boolean,
    val blackIsYou: Boolean,
    /** Where the game was played. Null when unknown. */
    val site: io.github.cigizeta.aio64.settings.Site? = null,
    /** "GM", "BOT"...; null for none, or not known (stored games). */
    val whiteTitle: String? = null,
    val blackTitle: String? = null,
)

/**
 * A game of a followed account. A player is "you" (bold) when [followed]
 * holds their name on the game's site; by default only the account the game
 * was stored for. The result square ([GameLine.mine]) needs a single such
 * player: a game between two followed accounts has none.
 */
fun GameSummary.toLine(followed: List<Account> = listOf(account)): GameLine {
    fun isFollowed(name: String) = followed.any { it.site == account.site && it.username.equals(name, ignoreCase = true) }
    val whiteIsYou = isFollowed(white)
    val blackIsYou = isFollowed(black)
    return GameLine(
        // In this machine's time zone: a late-evening game shows the day it
        // was played here, not the UTC date.
        date = io.github.cigizeta.aio64.localDate(endedAt),
        white = white,
        whiteElo = whiteRating,
        black = black,
        blackElo = blackRating,
        result = result,
        where = "${account.site.title} · ${speed.title(account.site)}",
        mine = when {
            whiteIsYou && blackIsYou -> null
            whiteIsYou -> outcomeFor(result, white = true)
            blackIsYou -> outcomeFor(result, white = false)
            else -> null
        },
        whiteIsYou = whiteIsYou,
        blackIsYou = blackIsYou,
        site = account.site,
    )
}

/** The result for the side that played [white] (true) or Black; null
 * for an unfinished game. */
fun outcomeFor(result: String, white: Boolean): Outcome? = when (result) {
    "1/2-1/2" -> Outcome.Drawn
    "1-0" -> if (white) Outcome.Won else Outcome.Lost
    "0-1" -> if (white) Outcome.Lost else Outcome.Won
    else -> null
}

/** A PGN date as far as it is known: "2024.05.12" -> "2024-05-12",
 * "2024.05.??" -> "2024-05", "2024.??.??" -> "2024", unknown -> "". */
fun pgnDate(date: String?): String {
    val parts = date?.split('.').orEmpty()
    val known = parts.takeWhile { p -> p.isNotEmpty() && p.all { it.isDigit() } }
    return known.take(3).joinToString("-")
}
