package io.github.cigizeta.aio64.notes

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.Move
import io.github.cigizeta.aio64.chess.PieceType
import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.chess.Square
import kotlin.math.abs

/*
 * The moves in a note (developer, 2026-12-29): plain text, but for the lines
 * of moves in square brackets, "[e4 e5; Nf3 Nc6;]", each from the note's
 * position. They are checked against the rules of chess alone, no engine:
 * allowed in an ongoing game too.
 *
 * Stricter than moveFromSan, which reads other people's PGN: a semicolon after
 * every Black move, the last too, and the signs of check and mate exactly when
 * they are true. Only a capture may be shorter: "x" left out, a pawn's as "fg".
 *
 * A variation, in round brackets, replaces the move just before it, as in PGN
 * (developer, 2026-12-30): "[e4 e5; Nf3 (f4 exf4;) Nc6;]". The semicolon stays
 * right after the Black move, so before the variation that replaces it.
 */

/** The judgements on a position, at a line's end, as chess books print them:
 * one character each, but for the two that have none, written with a true minus
 * (U+2212, developer, 2026-12-29). */
val EVALUATIONS: List<String> = listOf("+\u2212", "±", "⩲", "=", "⩱", "∓", "\u2212+", "∞")

/** Right too: the same two with the hyphen every keyboard has, as the first
 * notes were written. Left as typed. */
private val ACCEPTED = EVALUATIONS + listOf("+-", "-+")

/** A stretch of a note's text, [end] excluded, that is wrong for [reason], or
 * not checked (null), coming after a mistake in its line. */
data class MoveMark(val start: Int, val end: Int, val reason: String?)

/** What is wrong in the lines of moves of [text], a note on [position]; empty
 * when nothing is. Only the first mistake of each line, and of each variation:
 * after it the position is not known. */
fun checkMoveLines(text: String, position: Position): List<MoveMark> {
    val marks = mutableListOf<MoveMark>()
    var i = 0
    while (i < text.length) {
        when (text[i]) {
            ']' -> marks += MoveMark(i, i + 1, "[ missing")
            '[' -> {
                val limit = PARAGRAPH_END.find(text, i)?.range?.first ?: text.length
                val end = text.indexOfAny(charArrayOf('[', ']'), i + 1)
                if (end < 0 || end >= limit || text[end] == '[') {
                    marks += MoveMark(i, i + 1, "] missing")
                } else {
                    marks += checkLine(text, i, end, position)
                    i = end
                }
            }
        }
        i++
    }
    return marks
}

/** The first mistake in the moves of [text], [key]'s note; null without any. */
fun firstMistake(key: String, text: String): MoveMark? =
    notePosition(key)?.let { checkMoveLines(text, it) }?.firstOrNull { it.reason != null }

/** The marks of [old] on [new], the same text just edited, until it is checked
 * again: those before and after the edit, not one the edit touched. */
fun List<MoveMark>.movedTo(old: String, new: String): List<MoveMark> {
    if (old == new) return this
    val before = old.commonPrefixWith(new).length
    val after = minOf(old.commonSuffixWith(new).length, minOf(old.length, new.length) - before)
    val shift = new.length - old.length
    return mapNotNull {
        when {
            it.end <= before -> it
            it.start >= old.length - after -> it.copy(start = it.start + shift, end = it.end + shift)
            else -> null
        }
    }
}

private val PARAGRAPH_END = Regex("""\n[ \t\r]*\n""")

/** A semicolon, a round bracket, or what stands between them and spaces. */
private val TOKEN = Regex("""[;()]|[^\s;()]+""")

/** The line between the brackets at [open] and [close]. */
private fun checkLine(text: String, open: Int, close: Int, start: Position): List<MoveMark> {
    val tokens = TOKEN.findAll(text.substring(open + 1, close))
        .map { Token(it.value, open + 1 + it.range.first) }
        .toList()
    if (tokens.isEmpty()) return listOf(MoveMark(open, close + 1, "empty brackets"))
    return LineChecker(tokens).check(start)
}

/** Checks a line's [tokens], by recursive descent: a sequence of moves, and in
 * it, between round brackets, the variations, sequences too. */
private class LineChecker(private val tokens: List<Token>) {
    /** Where each "(" is closed; one that never is, is not here. */
    private val closing: Map<Int, Int> = buildMap {
        val opened = ArrayDeque<Int>()
        for ((i, token) in tokens.withIndex()) {
            if (token.text == "(") opened.addLast(i)
            if (token.text == ")") opened.removeLastOrNull()?.let { put(it, i) }
        }
    }

    /** In the order of the text. */
    private val marks = mutableListOf<MoveMark>()

    fun check(start: Position): List<MoveMark> {
        checkSequence(0, tokens.size, start, variation = false)
        return marks
    }

    /** The moves from [from] to [end], excluded, played from [start]. Stops at
     * their first mistake: whoever called goes on, its own position is known. */
    private fun checkSequence(from: Int, end: Int, start: Position, variation: Boolean) {
        /** The mistake is at [at]: the rest of the sequence is not checked. */
        fun wrong(at: Int, reason: String) {
            marks += MoveMark(tokens[at].start, tokens[at].end, reason)
            if (at + 1 < end) marks += MoveMark(tokens[at + 1].start, tokens[end - 1].end, null)
        }

        var position = start
        var beforeLastMove: Position? = null // Where a variation starts.
        var blackMove = -1 // Still without its semicolon.
        var evaluation = -1
        var i = from
        while (i < end) {
            val token = tokens[i]
            if (token.text == ";") {
                if (blackMove < 0) return wrong(i, "semicolon only after a Black move")
                blackMove = -1
                i++
                continue
            }
            if (blackMove >= 0) return wrong(blackMove, "semicolon missing after ${tokens[blackMove].text}")
            // One that closes a variation is never met: it is skipped below.
            if (token.text == ")") return wrong(i, "( missing")
            val close = closing[i]
            if (token.text == "(" && close == null) return wrong(i, ") missing")
            if (evaluation >= 0) return wrong(evaluation, "the evaluation comes last")
            if (close != null) {
                val replaced = beforeLastMove ?: return wrong(i, "no move before (")
                if (close == i + 1) {
                    marks += MoveMark(token.start, token.end, "empty variation")
                } else {
                    checkSequence(i + 1, close, replaced, variation = true)
                }
                i = close + 1
                continue
            }
            if (token.text in ACCEPTED) {
                // Alone in a line it judges the note's position; in a variation, nothing.
                if (variation && beforeLastMove == null) return wrong(i, "no move before ${token.text}")
                evaluation = i
                i++
                continue
            }
            when (val read = readMove(token.text, position)) {
                is Read.Wrong -> return wrong(i, read.reason)
                is Read.Right -> {
                    if (position.sideToMove == Color.BLACK) blackMove = i
                    beforeLastMove = position
                    position = position.play(read.move)
                }
            }
            i++
        }
        if (blackMove >= 0) wrong(blackMove, "semicolon missing after ${tokens[blackMove].text}")
    }
}

private class Token(val text: String, val start: Int) {
    val end: Int get() = start + text.length
}

private sealed interface Read {
    class Right(val move: Move) : Read
    class Wrong(val reason: String) : Read
}

private val ANNOTATIONS = setOf("", "!", "?", "!!", "??", "!?", "?!")
private val CASTLING = Regex("""O-O(-O)?|0-0(-0)?""")

/** Piece, origin's file and rank, "x", square. */
private val PIECE_MOVE = Regex("""([NBRQK])([a-h]?)([1-8]?)(x?)([a-h][1-8])""")

/** Origin's file and rank, "x", square, promotion. */
private val PAWN_MOVE = Regex("""(?:([a-h])([1-8]?)(x?))?([a-h][1-8])(?:=?([NBRQ]))?""")

/** The two files of a pawn's capture, "x", promotion. */
private val SHORT_CAPTURE = Regex("""([a-h])(x?)([a-h])(?:=?([NBRQ]))?""")

/** A pawn on the last rank, "=" and nothing after it. */
private val NO_PIECE_AFTER_EQUALS = Regex("""[a-h].*[18]=""")

private fun readMove(token: String, position: Position): Read {
    // Often on the semicolon's key, and hard to tell from it (developer's
    // note, 2026-12-29).
    if (':' in token) return Read.Wrong("write ; instead of :")
    val unannotated = token.trimEnd('!', '?')
    if (token.substring(unannotated.length) !in ANNOTATIONS) return Read.Wrong("not a move")
    if (NO_PIECE_AFTER_EQUALS.matches(unannotated)) return Read.Wrong("promotion piece missing")
    val evaluation = ACCEPTED.firstOrNull { token.endsWith(it) }
    if (evaluation != null && token.first().isLetterOrDigit()) return Read.Wrong("put a space before $evaluation")
    val sign = unannotated.takeLast(1).takeIf { it == "+" || it == "#" }.orEmpty()
    val name = unannotated.removeSuffix(sign)

    val capture: Boolean
    val promotion: String
    val found: List<Move>
    val castling = CASTLING.matches(name)
    val piece = PIECE_MOVE.matchEntire(name)
    val pawn = PAWN_MOVE.matchEntire(name)
    val short = SHORT_CAPTURE.matchEntire(name)
    when {
        castling -> {
            val step = if (name.length == 3) 2 else -2
            capture = false
            promotion = ""
            found = position.movesOf(PieceType.KING).filter { it.to - it.from == step }
        }
        piece != null -> {
            val (letter, file, rank, x, to) = piece.destructured
            capture = x.isNotEmpty()
            promotion = ""
            found = position.movesOf(PieceType.fromLetter(letter[0])!!).filter {
                it.to == Square.parse(to) && it.isFrom(file, rank) &&
                    // Castling is never written as a king's move.
                    !(letter == "K" && abs(it.to - it.from) == 2)
            }
        }
        pawn != null -> {
            val (file, rank, x, to, promoted) = pawn.destructured
            capture = x.isNotEmpty()
            promotion = promoted
            found = position.movesOf(PieceType.PAWN).filter {
                // "g5" is never a capture: the file it comes from is needed.
                it.to == Square.parse(to) && it.isFrom(file.ifEmpty { to.take(1) }, rank)
            }
        }
        short != null -> {
            val (from, x, to, promoted) = short.destructured
            capture = x.isNotEmpty()
            promotion = promoted
            found = if (from == to) emptyList() else position.movesOf(PieceType.PAWN).filter {
                it.isFrom(from, "") && Square.file(it.to) == to[0] - 'a'
            }
        }
        else -> return Read.Wrong("not a move")
    }

    if (found.isEmpty()) return Read.Wrong("illegal move")
    if (promotion.isEmpty() && found.all { it.promotion != null }) return Read.Wrong("promotion piece missing")
    val piecePromoted = promotion.firstOrNull()?.let { PieceType.fromLetter(it) }
    val moves = found.filter { it.promotion == piecePromoted }
    if (moves.isEmpty()) return Read.Wrong("illegal move")
    if (moves.size > 1) {
        return Read.Wrong("ambiguous: " + moves.joinToString(" or ") { position.san(it).trimEnd('+', '#') })
    }
    val move = moves.single()
    if (capture && !position.isCapture(move)) return Read.Wrong("not a capture")
    return signProblem(sign, position.play(move))?.let { Read.Wrong(it) } ?: Read.Right(move)
}

/** What is wrong with [sign] on the move that led to [after], or null. */
private fun signProblem(sign: String, after: Position): String? {
    val check = after.inCheck
    val mate = check && after.legalMoves.isEmpty()
    return when {
        mate -> when (sign) {
            "#" -> null
            "+" -> "mate: # instead of +"
            else -> "mate: # missing"
        }
        sign == "#" -> "not mate"
        check -> if (sign == "+") null else "check: + missing"
        else -> if (sign == "+") "not check" else null
    }
}

private fun Position.movesOf(type: PieceType): List<Move> = legalMoves.filter { this[it.from]?.type == type }

/** Whether the move starts on [file] and [rank], where given. */
private fun Move.isFrom(file: String, rank: String): Boolean =
    (file.isEmpty() || Square.file(from) == file[0] - 'a') && (rank.isEmpty() || Square.rank(from) == rank[0] - '1')

/** En passant too, where the square is empty. */
private fun Position.isCapture(move: Move): Boolean =
    this[move.to] != null || (this[move.from]?.type == PieceType.PAWN && Square.file(move.from) != Square.file(move.to))
