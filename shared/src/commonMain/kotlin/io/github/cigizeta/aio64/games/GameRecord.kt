package io.github.cigizeta.aio64.games

import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.chess.START_FEN
import io.github.cigizeta.aio64.chess.Status
import io.github.cigizeta.aio64.chess.moveFromSan
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.Site

/** The site's name in file names and in the database. */
val Site.key: String get() = when (this) {
    Site.Lichess -> "lichess"
    Site.ChessCom -> "chesscom"
}

val Site.title: String get() = when (this) {
    Site.Lichess -> "Lichess"
    Site.ChessCom -> "Chess.com"
}

/** "Lichess: alice". */
val Account.label: String get() = "${site.title}: $username"

/** The order accounts are listed in everywhere: by site ([Site]'s order:
 * Chess.com, then Lichess), then by name, ignoring case. */
fun List<Account>.inOrder(): List<Account> =
    sortedWith(compareBy<Account> { it.site }.thenBy { it.username.lowercase() })

/**
 * One finished game as stored. Results are "1-0", "0-1", "1/2-1/2".
 * Terminations: checkmate, resignation, time, time-insufficient,
 * abandonment, stalemate, agreement, repetition, fifty-move, insufficient,
 * other. Time control: "180+2" (seconds + increment), "3d" (days per
 * move), or "-". Times in epoch milliseconds. Moves in UCI.
 */
data class GameRecord(
    val site: Site,
    val siteId: String,
    val white: String,
    val black: String,
    val whiteRating: Int?,
    val blackRating: Int?,
    val result: String,
    val termination: String,
    val timeControl: String,
    val rated: Boolean,
    val startedAt: Long?,
    val endedAt: Long,
    val initialFen: String?,
    val moves: List<String>,
)

/** What one record from a site turned out to be. */
sealed interface Parsed {
    data class Game(val record: GameRecord) : Parsed
    /** Still in progress: only its ID is kept. */
    data class Ongoing(val siteId: String, val startedAt: Long) : Parsed
    /** Not stored: unplayed ([aborted]), or not standard chess, a variant. */
    data class Skipped(val siteId: String?, val aborted: Boolean = false) : Parsed
    /** Unreadable or inconsistent. */
    data class Rejected(val reason: String) : Parsed
}

/** A game replayed with our rules: its moves in UCI, the final position,
 * and whether a position occurred three times. */
class Replayed(val moves: List<String>, val final: Position, val threefold: Boolean)

/** Replays [sans] from [initialFen] (null: the start); fails with
 * IllegalArgumentException naming the first bad move. */
fun replaySan(initialFen: String?, sans: List<String>): Replayed {
    var position = Position.fromFen(initialFen ?: START_FEN) ?: throw IllegalArgumentException("bad FEN $initialFen")
    val counts = mutableMapOf(repetitionKey(position) to 1)
    var threefold = false
    val moves = ArrayList<String>(sans.size)
    for ((i, san) in sans.withIndex()) {
        val move = position.moveFromSan(san) ?: throw IllegalArgumentException("illegal move $san at ply ${i + 1}")
        moves += move.uci
        position = position.play(move)
        val n = (counts[repetitionKey(position)] ?: 0) + 1
        counts[repetitionKey(position)] = n
        if (n >= 3) threefold = true
    }
    return Replayed(moves, position, threefold)
}

/** Placement, side, castling and en passant: what repetition compares. */
private fun repetitionKey(p: Position): String = p.fen.split(' ').take(4).joinToString(" ")

/** Why a drawn game was drawn, as far as its moves tell. */
fun inferDraw(r: Replayed): String = when {
    r.final.status == Status.STALEMATE -> "stalemate"
    r.final.status == Status.INSUFFICIENT_MATERIAL -> "insufficient"
    r.threefold -> "repetition"
    r.final.halfmoveClock >= 100 -> "fifty-move"
    else -> "agreement"
}

/** True when [fen] is the standard start (clocks aside). */
fun isStandardStart(fen: String): Boolean {
    val p = Position.fromFen(fen) ?: return false
    return p.fen.split(' ').take(4) == START_FEN.split(' ').take(4)
}

/** "2026-11-12" for epoch milliseconds (UTC). */
fun isoDate(epochMillis: Long): String {
    // Howard Hinnant's civil_from_days.
    val z = epochMillis.floorDiv(86_400_000L) + 719468
    val era = z.floorDiv(146097L)
    val doe = z - era * 146097
    val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val d = doy - (153 * mp + 2) / 5 + 1
    val m = if (mp < 10) mp + 3 else mp - 9
    val y = yoe + era * 400 + if (m <= 2) 1 else 0
    return "$y-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}"
}

/** Epoch milliseconds at the start (UTC) of "2026-11-12", or null. */
fun parseIsoDate(text: String): Long? {
    val m = Regex("""^(\d{4})-(\d{1,2})-(\d{1,2})$""").find(text.trim()) ?: return null
    val (y, mo, d) = m.destructured
    if (mo.toInt() !in 1..12 || d.toInt() !in 1..31) return null
    return epochMillisUtc(y.toInt(), mo.toInt(), d.toInt(), 0, 0, 0)
}

/** Epoch milliseconds for a UTC date and time (proleptic Gregorian). */
fun epochMillisUtc(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int): Long {
    // Days from 1970-01-01 (Howard Hinnant's days_from_civil).
    val y = if (month <= 2) year - 1 else year
    val era = (if (y >= 0) y else y - 399) / 400
    val yoe = y - era * 400
    val mp = (month + 9) % 12
    val doy = (153 * mp + 2) / 5 + day - 1
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    val days = era.toLong() * 146097 + doe - 719468
    return ((days * 24 + hour) * 60 + minute) * 60_000L + second * 1000L
}
