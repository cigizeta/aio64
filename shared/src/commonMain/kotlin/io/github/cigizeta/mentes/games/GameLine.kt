package io.github.cigizeta.mentes.games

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
)

/** One of your games: you are the side whose name is the account's. */
fun GameSummary.toLine(): GameLine {
    val whiteIsYou = white.equals(account.username, ignoreCase = true)
    val blackIsYou = !whiteIsYou && black.equals(account.username, ignoreCase = true)
    return GameLine(
        date = isoDate(endedAt),
        white = white,
        whiteElo = whiteRating,
        black = black,
        blackElo = blackRating,
        result = result,
        where = "${account.site.title} · ${speed.title}" + if (thematic) " · thematic" else "",
        mine = when {
            whiteIsYou -> outcomeFor(result, white = true)
            blackIsYou -> outcomeFor(result, white = false)
            else -> null
        },
        whiteIsYou = whiteIsYou,
        blackIsYou = blackIsYou,
    )
}

fun MasterGame.toLine(): GameLine = GameLine(
    date = pgnDate(date),
    white = white,
    whiteElo = whiteElo,
    black = black,
    blackElo = blackElo,
    result = result,
    where = event.orEmpty(),
    mine = null,
    whiteIsYou = false,
    blackIsYou = false,
)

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
