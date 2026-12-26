package io.github.cigizeta.aio64.ui

import io.github.cigizeta.aio64.chess.GameTree

/**
 * How [tree]'s game ended, for the line below its moves: "1-0 · Black
 * resigned"; null when there is no result (a live game, a new board).
 *
 * A played or watched game's end is known from its site. Anything else is a pasted PGN:
 * it is shown as written, and nothing is worked out from the board, whose
 * moves may since be the user's own.
 */
internal fun gameEnd(tree: GameTree): String? {
    if (tree.isLive) return null
    val result = tree.headers["Result"] ?: return null
    val shown = when (result) {
        "1-0", "0-1" -> result
        "1/2-1/2" -> "½-½"
        // Over without a result.
        else -> return if (tree.watched?.over == true) "Game aborted" else null
    }
    val termination = tree.headers["Termination"]?.takeIf { it.isNotBlank() && it != "?" }
    val how = if (tree.isPlayedGame || tree.watched != null) howItEnded(termination, result) else termination
    return listOfNotNull(shown, how).joinToString(" · ")
}

/** A stored termination in words; null for an unknown one. */
private fun howItEnded(termination: String?, result: String): String? {
    val loser = if (result == "1-0") "Black" else "White"
    return when (termination) {
        "checkmate" -> "Checkmate"
        "resignation" -> "$loser resigned"
        "time" -> "$loser ran out of time"
        "time-insufficient" -> "Out of time, but not enough material to win"
        "abandonment" -> "$loser left the game"
        "stalemate" -> "Stalemate"
        "agreement" -> "Draw agreed"
        "repetition" -> "Threefold repetition"
        "fifty-move" -> "Fifty-move rule"
        "insufficient" -> "Insufficient material"
        else -> null
    }
}
