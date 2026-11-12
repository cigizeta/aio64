package io.github.cigizeta.mentes.chess

/**
 * The legal move a SAN token names in [position], or null. Lenient as PGN
 * files in the wild need: check and annotation marks, a missing or extra
 * "x", over-specified origins (Ngf3 when Nf3 would do), "0-0" for "O-O",
 * promotion with or without "=".
 */
fun Position.moveFromSan(token: String): Move? {
    var t = token.trim().removeSuffix("e.p.").trimEnd('+', '#', '!', '?')
    if (t.isEmpty()) return null

    val castle = t.replace('0', 'O')
    if (castle == "O-O" || castle == "O-O-O") {
        val kingSide = castle == "O-O"
        return legalMoves.firstOrNull {
            this[it.from]?.type == PieceType.KING && it.to - it.from == if (kingSide) 2 else -2
        }
    }

    val pieceType = when (t[0]) {
        'N' -> PieceType.KNIGHT
        'B' -> PieceType.BISHOP
        'R' -> PieceType.ROOK
        'Q' -> PieceType.QUEEN
        'K' -> PieceType.KING
        else -> PieceType.PAWN
    }
    if (pieceType != PieceType.PAWN) t = t.substring(1)

    var promotion: PieceType? = null
    if (pieceType == PieceType.PAWN) {
        val last = t.last()
        if (last.uppercaseChar() in "NBRQ" && t.length >= 3 && (t[t.length - 2] == '=' || t[t.length - 2].isDigit())) {
            promotion = PieceType.fromLetter(last)
            t = t.dropLast(1).removeSuffix("=")
        }
    }

    t = t.replace("x", "").replace("-", "").replace(":", "")
    if (t.length < 2) return null
    val to = Square.parse(t.takeLast(2)) ?: return null
    val hints = t.dropLast(2)
    val fileHint = hints.firstOrNull { it in 'a'..'h' }?.let { it - 'a' }
    val rankHint = hints.firstOrNull { it in '1'..'8' }?.let { it - '1' }

    val candidates = legalMoves.filter {
        it.to == to &&
            this[it.from]?.type == pieceType &&
            it.promotion == promotion &&
            (fileHint == null || Square.file(it.from) == fileHint) &&
            (rankHint == null || Square.rank(it.from) == rankHint)
    }
    return candidates.singleOrNull()
}
