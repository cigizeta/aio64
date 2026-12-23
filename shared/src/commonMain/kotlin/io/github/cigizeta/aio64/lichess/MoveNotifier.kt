package io.github.cigizeta.aio64.lichess

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.games.GameRecord

/**
 * Tells the user of an opponent's move or of a game that ended, one
 * notification per game: a newer one replaces the older. The phone's
 * implementation checks, at every call, that notifications are allowed;
 * the desktop has none.
 */
interface MoveNotifier {
    /** It became your turn in [game]: the opponent moved, or it just started with you as White. */
    fun moved(game: OngoingGame)

    /** [record] ended, not by your own doing; [me] is the token's owner. */
    fun ended(record: GameRecord, me: String)

    /** The game's notification, if any, goes away. */
    fun cancel(gameId: String)
}

/**
 * The games of [listed] in which it became your turn since [stored]: your
 * turn now, and before either theirs or another last move. A game not
 * stored yet counts whenever it is your turn, moves or not: a game just
 * started where you are White (accepted elsewhere, as Aio64 has no
 * challenges) is your turn too. Nothing at all unless [listedBefore]: the
 * first read after a token would otherwise notify every game where it is
 * your turn. An empty [stored] after a read is a real "no games".
 */
fun opponentMoved(stored: List<OngoingGame>, listed: List<OngoingGame>, listedBefore: Boolean): List<OngoingGame> {
    if (!listedBefore) return emptyList()
    val before = stored.associateBy { it.gameId }
    return listed.filter { game ->
        if (!game.isMyTurn) return@filter false
        val old = before[game.gameId] ?: return@filter true
        !old.isMyTurn || old.lastMove != game.lastMove
    }
}

/** Endings that come with the last move: whoever made it ended the game. */
private val BY_MOVE = setOf("checkmate", "stalemate", "repetition", "fifty-move", "insufficient")

/**
 * Whether [record], which was [before] when last read, ended on the
 * opponent's side: not your resignation, nor a game your own last move
 * ended. [acted] is set when you moved, resigned or answered a draw in
 * this app since: then the ending is yours, whatever it was.
 */
fun endedByOpponent(record: GameRecord, before: OngoingGame, me: String, acted: Boolean): Boolean {
    if (acted) return false
    val won = when (record.result) {
        "1-0" -> record.white.equals(me, ignoreCase = true)
        "0-1" -> record.black.equals(me, ignoreCase = true)
        else -> null
    }
    return when (record.termination) {
        "resignation" -> won == true
        in BY_MOVE -> !before.isMyTurn
        else -> true
    }
}

/** "Bob (1900)", "Bob" without a rating. */
fun playerLabel(name: String, rating: Int?): String = if (rating == null) name else "$name ($rating)"

/** A move notification's title and text: "Bob (1900)", "Played Ng1-f3. Your turn.";
 * "New game. Your turn." when nothing was played yet (you are White). */
fun movedText(game: OngoingGame): Pair<String, String> {
    val move = game.lastMove?.let { describeMove(game.fen, it) }
    val text = when {
        game.lastMove == null -> "New game. Your turn."
        move == null -> "Your turn."
        else -> "Played $move. Your turn."
    }
    return playerLabel(game.opponent.name, game.opponent.rating) to text
}

/** An ending's title and text: "Bob (1900)", "You won by resignation." */
fun endedText(record: GameRecord, me: String): Pair<String, String> {
    val white = record.white.equals(me, ignoreCase = true)
    val opponent = if (white) playerLabel(record.black, record.blackRating) else playerLabel(record.white, record.whiteRating)
    val mine = if (white) Color.WHITE else Color.BLACK
    val outcome = when (record.result) {
        "1-0" -> if (mine == Color.WHITE) "You won" else "You lost"
        "0-1" -> if (mine == Color.BLACK) "You won" else "You lost"
        else -> "Draw"
    }
    val how = when (record.termination) {
        "time", "time-insufficient" -> "on time"
        "other", "" -> null
        else -> "by ${record.termination}"
    }
    return opponent to (if (how == null) "$outcome." else "$outcome $how.")
}

/**
 * [uci] in long algebraic form, "Ng1-f3", "e7-e8=Q", "O-O", read from
 * [fen], the position after the move: the piece now on the target square.
 * Captures are not told apart (the position before is not known). Null
 * if the move or the position cannot be read.
 */
fun describeMove(fen: String, uci: String): String? {
    if (uci.length < 4) return null
    val from = uci.substring(0, 2)
    val to = uci.substring(2, 4)
    val piece = pieceAt(fen, to) ?: return null
    val letter = piece.uppercaseChar()
    if (letter == 'K' && kotlin.math.abs(from[0] - to[0]) == 2) return if (to[0] > from[0]) "O-O" else "O-O-O"
    val promotion = uci.getOrNull(4)?.let { "=${it.uppercaseChar()}" } ?: ""
    val prefix = if (letter == 'P' || promotion.isNotEmpty()) "" else letter.toString()
    return "$prefix$from-$to$promotion"
}

/** The FEN letter on [square] ("e4"), or null if empty or unreadable. */
private fun pieceAt(fen: String, square: String): Char? {
    val file = square[0] - 'a'
    val rank = square[1] - '1'
    if (file !in 0..7 || rank !in 0..7) return null
    val rows = fen.substringBefore(' ').split('/')
    if (rows.size != 8) return null
    var col = 0
    for (c in rows[7 - rank]) {
        if (c.isDigit()) {
            col += c - '0'
        } else {
            if (col == file) return c
            col++
        }
        if (col > file) return null
    }
    return null
}
