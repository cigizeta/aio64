package io.github.cigizeta.aio64.lichess

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.games.GameRecord

/**
 * Tells the user of an opponent's move or of a game that ended, one
 * notification per game: a newer one replaces the older. The phone's
 * implementation checks, at every call, that notifications are allowed;
 * the desktop has none.
 */
interface MoveNotifier {
    /** It became your turn in [game], or it just started, with either color.
     * [before] is the game as stored at the previous read; null: it is new. */
    fun moved(game: OngoingGame, before: OngoingGame?)

    /** [record] ended, not by your own doing; [me] is the token's owner. */
    fun ended(record: GameRecord, me: String)

    /** [game], as last read, was aborted: whoever did it, as Lichess does
     * not say, and Aio64 cannot abort (developer, 2026-12-25). It is not
     * stored: there is nothing to open. */
    fun aborted(game: OngoingGame)

    /** The game's notification, if any, goes away. */
    fun cancel(gameId: String)
}

/**
 * The games of [listed] in which it became your turn since [stored]: your
 * turn now, and before either theirs or another last move. A game not
 * stored yet counts whenever it is your turn, moves or not, and also with
 * no moves when it is theirs: you are Black, and White's first move can take
 * days, in which you would not know that your seek was accepted (developer,
 * 2026-12-30). Nothing at all unless [listedBefore]: the first read after a
 * token would otherwise notify every game where it is your turn. An empty
 * [stored] after a read is a real "no games".
 */
fun opponentMoved(stored: List<OngoingGame>, listed: List<OngoingGame>, listedBefore: Boolean): List<OngoingGame> {
    if (!listedBefore) return emptyList()
    val before = stored.associateBy { it.gameId }
    return listed.filter { game ->
        val old = before[game.gameId] ?: return@filter game.isMyTurn || game.lastMove == null
        game.isMyTurn && (!old.isMyTurn || old.lastMove != game.lastMove)
    }
}

/** Drawn endings that come with the last move: whoever made it ended the
 * game. */
private val DRAWN_BY_MOVE = setOf("stalemate", "repetition", "fifty-move", "insufficient")

/**
 * Whether [record] ended on the opponent's side: not your resignation, nor
 * a game your own last move ended. Told from the game itself, never from
 * whose turn it was when last read: several moves may have been played
 * since, yours on Lichess's own page included. [acted] is set when you
 * moved, resigned or answered a draw in this app since: then the ending is
 * yours, whatever it was.
 */
fun endedByOpponent(record: GameRecord, me: String, acted: Boolean): Boolean {
    if (acted) return false
    val won = when (record.result) {
        "1-0" -> record.white.equals(me, ignoreCase = true)
        "0-1" -> record.black.equals(me, ignoreCase = true)
        else -> null
    }
    return when (record.termination) {
        "resignation" -> won == true
        "checkmate" -> won == false
        in DRAWN_BY_MOVE -> whiteMovedLast(record) != record.white.equals(me, ignoreCase = true)
        else -> true
    }
}

private fun whiteMovedLast(record: GameRecord): Boolean {
    val whiteStarts = record.initialFen?.split(' ')?.getOrNull(1) != "b"
    return (record.moves.size % 2 == 1) == whiteStarts
}

/** "Bob (1900)", "Bob" without a rating. */
fun playerLabel(name: String, rating: Int?): String = if (rating == null) name else "$name ($rating)"

/** A move notification's title and text: "Bob (1900)", "Played Nxe5+. Your turn.";
 * "New game. Your turn." for a new one, or "New game. You play Black." while
 * White has not moved; just "Your turn." when the move cannot be told from
 * [before], the game as stored at the previous read (null: it is new). */
fun movedText(game: OngoingGame, before: OngoingGame?): Pair<String, String> {
    val move = game.lastMove?.let { uci -> before?.let { sanOf(it.fen, uci, game.fen) } }
    val text = when {
        !game.isMyTurn -> "New game. You play ${if (game.myColor == Color.WHITE) "White" else "Black"}."
        before == null || game.lastMove == null -> "New game. Your turn."
        move == null -> "Your turn."
        else -> "Played $move. Your turn."
    }
    return playerLabel(game.opponent.name, game.opponent.rating) to text
}

/** An aborted game's title and text: "Bob (1900)", "Game aborted." */
fun abortedText(game: OngoingGame): Pair<String, String> =
    playerLabel(game.opponent.name, game.opponent.rating) to "Game aborted."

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
 * [uci] in SAN ("Nxe5+", "O-O", "e8=Q#"), as in PGNs, played on
 * [beforeFen]. Null unless that leads to [afterFen]'s placement: a move
 * the position before does not explain (more than one move since, an
 * unreadable FEN) has no single SAN.
 */
fun sanOf(beforeFen: String, uci: String, afterFen: String): String? {
    val before = Position.fromFen(beforeFen) ?: return null
    val move = before.moveFromUci(uci) ?: return null
    if (before.play(move).fen.substringBefore(' ') != afterFen.substringBefore(' ')) return null
    return before.san(move)
}
