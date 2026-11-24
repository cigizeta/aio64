package io.github.cigizeta.aio64.chess

/**
 * Reads text pasted into the paste box as a FEN or a PGN, for a new analysis tree. A pasted
 * tree is never a played game (no [GameRef]), so its main line is not
 * protected.
 */
object Paste {
    sealed interface Result {
        /** [notice]: something to tell the user, e.g. that only the first
         * of several games was opened. */
        data class Ok(val tree: GameTree, val notice: String?) : Result
        data class Refused(val message: String) : Result
    }

    const val NO_TEXT = "Paste a PGN or a FEN first."
    const val UNREADABLE = "Not a PGN or a FEN."

    fun read(text: String?): Result {
        val trimmed = text?.trim().orEmpty()
        if (trimmed.isEmpty()) return Result.Refused(NO_TEXT)

        // One line that parses as a FEN is a FEN.
        if ('\n' !in trimmed) {
            Position.fromFen(trimmed)?.let { position ->
                position.problem()?.let { return Result.Refused("Not a legal position: $it") }
                val tree = GameTree(position.sanitized().fen).apply { origin = GameTree.Origin.FEN }
                return Result.Ok(tree, null)
            }
        }

        // Otherwise a PGN. The parser's own message is not shown: it speaks
        // of PGN details that mean nothing when the text was meant as a FEN.
        val games = try {
            Pgn.read(trimmed)
        } catch (_: PgnException) {
            return Result.Refused(UNREADABLE)
        } catch (_: RuntimeException) {
            // Any other failure on text that was never PGN.
            return Result.Refused(UNREADABLE)
        }
        val game = games.firstOrNull() ?: return Result.Refused(UNREADABLE)
        // Exactly one game: with several, which one opens would be a guess.
        if (games.size > 1) return Result.Refused("This PGN holds ${games.size} games: paste one only.")
        game.tree.root.position.problem()?.let { return Result.Refused("Not a legal position: $it") }
        game.tree.first()
        game.tree.origin = GameTree.Origin.PGN
        return Result.Ok(game.tree, null)
    }
}
