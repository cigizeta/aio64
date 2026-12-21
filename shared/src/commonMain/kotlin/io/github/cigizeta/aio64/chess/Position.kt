package io.github.cigizeta.aio64.chess

const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

private const val WHITE_KINGSIDE = 1
private const val WHITE_QUEENSIDE = 2
private const val BLACK_KINGSIDE = 4
private const val BLACK_QUEENSIDE = 8

private val KNIGHT_STEPS = listOf(1 to 2, 2 to 1, 2 to -1, 1 to -2, -1 to -2, -2 to -1, -2 to 1, -1 to 2)
private val KING_STEPS = listOf(1 to 0, 1 to 1, 0 to 1, -1 to 1, -1 to 0, -1 to -1, 0 to -1, 1 to -1)
private val ROOK_DIRECTIONS = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
private val BISHOP_DIRECTIONS = listOf(1 to 1, 1 to -1, -1 to 1, -1 to -1)
private val PROMOTIONS = listOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT)

/**
 * An immutable standard chess position on a plain 8x8 board (no bitboards:
 * nothing here needs engine speed). A move is legal when, once played, the
 * mover's own king is not attacked.
 */
class Position private constructor(
    private val board: Array<Piece?>,
    val sideToMove: Color,
    /** The rights left, bits 0 to 3: White's kingside and queenside, then Black's. */
    internal val castling: Int,
    /** The square the pawn that just made a double step passed over, or -1
     * (set after every double step, whether or not anything can capture). */
    internal val epSquare: Int,
    val halfmoveClock: Int,
    val fullmoveNumber: Int,
) {
    operator fun get(square: Int): Piece? = board[square]

    /**
     * A 64-bit Zobrist hash of what makes positions equal: placement, side
     * to move, castling rights, and the en passant square only when an en
     * passant capture is actually legal (so transpositions hash alike).
     * Move clocks are left out.
     */
    val zobrist: Long by lazy {
        var h = 0L
        for (square in 0..63) {
            val p = board[square] ?: continue
            h = h xor Zobrist.piece[(p.color.ordinal * 6 + p.type.ordinal) * 64 + square]
        }
        if (sideToMove == Color.BLACK) h = h xor Zobrist.blackToMove
        h = h xor Zobrist.castling[castling and 15]
        if (epCapturable) h = h xor Zobrist.enPassant[Square.file(epSquare)]
        h
    }

    /** Whether an en passant capture is legal now: only then does the en
     * passant square make the position different. */
    private val epCapturable: Boolean by lazy {
        epSquare >= 0 && legalMoves.any { it.to == epSquare && board[it.from]?.type == PieceType.PAWN }
    }

    /** The FEN of what makes positions equal, as [zobrist]: no move clocks,
     * the en passant square only when a capture there is legal. A note
     * keeps it, to tell positions apart if two ever shared a key. */
    val noteFen: String by lazy {
        val parts = fen.split(' ')
        "${parts[0]} ${parts[1]} ${parts[2]} ${if (epCapturable) parts[3] else "-"}"
    }

    val legalMoves: List<Move> by lazy {
        pseudoLegalMoves().filter { !play(it).isKingAttacked(sideToMove) }
    }

    val inCheck: Boolean get() = isKingAttacked(sideToMove)

    val status: Status
        get() = when {
            legalMoves.isEmpty() -> if (inCheck) Status.CHECKMATE else Status.STALEMATE
            insufficientMaterial() -> Status.INSUFFICIENT_MATERIAL
            halfmoveClock >= 100 -> Status.FIFTY_MOVES
            inCheck -> Status.CHECK
            else -> Status.PLAYING
        }

    /**
     * The legal move for a UCI string, or null. Accepts castling written as
     * the king taking its own rook (e1h1), as well as the usual e1g1.
     */
    fun moveFromUci(uci: String): Move? {
        val move = Move.parseUci(uci) ?: return null
        val piece = board[move.from]
        val target = board[move.to]
        val normalized = if (piece?.type == PieceType.KING && target == Piece(piece.color, PieceType.ROOK)) {
            Move(move.from, if (move.to > move.from) move.from + 2 else move.from - 2)
        } else {
            move
        }
        return legalMoves.firstOrNull { it == normalized }
    }

    /** Plays a move assumed pseudo-legal; use [legalMoves] or [moveFromUci] to get one. */
    fun play(move: Move): Position {
        val next = board.copyOf()
        val piece = next[move.from] ?: error("no piece on ${Square.name(move.from)}")
        val captured = next[move.to]
        next[move.from] = null
        next[move.to] = move.promotion?.let { Piece(piece.color, it) } ?: piece

        if (piece.type == PieceType.PAWN && move.to == epSquare) {
            next[move.to + if (piece.color == Color.WHITE) -8 else 8] = null
        }
        if (piece.type == PieceType.KING && kotlin.math.abs(move.to - move.from) == 2) {
            val (rookFrom, rookTo) = if (move.to > move.from) move.from + 3 to move.from + 1 else move.from - 4 to move.from - 1
            next[rookTo] = next[rookFrom]
            next[rookFrom] = null
        }

        var rights = castling
        for (square in listOf(move.from, move.to)) {
            rights = rights and when (square) {
                Square.of(4, 0) -> (WHITE_KINGSIDE or WHITE_QUEENSIDE).inv()
                Square.of(7, 0) -> WHITE_KINGSIDE.inv()
                Square.of(0, 0) -> WHITE_QUEENSIDE.inv()
                Square.of(4, 7) -> (BLACK_KINGSIDE or BLACK_QUEENSIDE).inv()
                Square.of(7, 7) -> BLACK_KINGSIDE.inv()
                Square.of(0, 7) -> BLACK_QUEENSIDE.inv()
                else -> 15
            }
        }

        val ep = if (piece.type == PieceType.PAWN && kotlin.math.abs(move.to - move.from) == 16) (move.from + move.to) / 2 else -1
        val resetClock = piece.type == PieceType.PAWN || captured != null
        return Position(
            board = next,
            sideToMove = sideToMove.opposite,
            castling = rights,
            epSquare = ep,
            halfmoveClock = if (resetClock) 0 else halfmoveClock + 1,
            fullmoveNumber = if (sideToMove == Color.BLACK) fullmoveNumber + 1 else fullmoveNumber,
        )
    }

    /** Standard algebraic notation of a legal move in this position. */
    fun san(move: Move): String {
        val piece = board[move.from] ?: error("no piece on ${Square.name(move.from)}")
        val base = when {
            piece.type == PieceType.KING && move.to - move.from == 2 -> "O-O"
            piece.type == PieceType.KING && move.from - move.to == 2 -> "O-O-O"
            piece.type == PieceType.PAWN -> buildString {
                val capture = board[move.to] != null || move.to == epSquare
                if (capture) append('a' + Square.file(move.from)).append('x')
                append(Square.name(move.to))
                move.promotion?.let { append('=').append(it.letter.uppercaseChar()) }
            }
            else -> buildString {
                append(piece.type.letter.uppercaseChar())
                val rivals = legalMoves.filter {
                    it.to == move.to && it.from != move.from && board[it.from] == piece
                }
                if (rivals.isNotEmpty()) {
                    val sameFile = rivals.any { Square.file(it.from) == Square.file(move.from) }
                    val sameRank = rivals.any { Square.rank(it.from) == Square.rank(move.from) }
                    when {
                        !sameFile -> append('a' + Square.file(move.from))
                        !sameRank -> append('1' + Square.rank(move.from))
                        else -> append(Square.name(move.from))
                    }
                }
                if (board[move.to] != null) append('x')
                append(Square.name(move.to))
            }
        }
        val after = play(move)
        val suffix = when {
            !after.inCheck -> ""
            after.legalMoves.isEmpty() -> "#"
            else -> "+"
        }
        return base + suffix
    }

    val fen: String
        get() = buildString {
            for (rank in 7 downTo 0) {
                var empty = 0
                for (file in 0..7) {
                    val piece = board[Square.of(file, rank)]
                    if (piece == null) {
                        empty++
                    } else {
                        if (empty > 0) append(empty).also { empty = 0 }
                        append(piece.fenChar)
                    }
                }
                if (empty > 0) append(empty)
                if (rank > 0) append('/')
            }
            append(if (sideToMove == Color.WHITE) " w " else " b ")
            val rights = buildString {
                if (castling and WHITE_KINGSIDE != 0) append('K')
                if (castling and WHITE_QUEENSIDE != 0) append('Q')
                if (castling and BLACK_KINGSIDE != 0) append('k')
                if (castling and BLACK_QUEENSIDE != 0) append('q')
            }
            append(rights.ifEmpty { "-" })
            append(' ').append(if (epSquare >= 0) Square.name(epSquare) else "-")
            append(' ').append(halfmoveClock).append(' ').append(fullmoveNumber)
        }

    fun isAttacked(square: Int, by: Color): Boolean {
        val file = Square.file(square)
        val rank = Square.rank(square)
        fun at(df: Int, dr: Int): Piece? {
            val f = file + df
            val r = rank + dr
            return if (f in 0..7 && r in 0..7) board[Square.of(f, r)] else null
        }

        // A pawn of `by` attacks diagonally forward, so look backward from here.
        val pawnRank = if (by == Color.WHITE) -1 else 1
        if (at(-1, pawnRank) == Piece(by, PieceType.PAWN) || at(1, pawnRank) == Piece(by, PieceType.PAWN)) return true
        if (KNIGHT_STEPS.any { (df, dr) -> at(df, dr) == Piece(by, PieceType.KNIGHT) }) return true
        if (KING_STEPS.any { (df, dr) -> at(df, dr) == Piece(by, PieceType.KING) }) return true
        if (slidingHit(file, rank, ROOK_DIRECTIONS, by, PieceType.ROOK)) return true
        return slidingHit(file, rank, BISHOP_DIRECTIONS, by, PieceType.BISHOP)
    }

    private fun slidingHit(file: Int, rank: Int, directions: List<Pair<Int, Int>>, by: Color, slider: PieceType): Boolean {
        for ((df, dr) in directions) {
            var f = file + df
            var r = rank + dr
            while (f in 0..7 && r in 0..7) {
                val piece = board[Square.of(f, r)]
                if (piece != null) {
                    if (piece.color == by && (piece.type == slider || piece.type == PieceType.QUEEN)) return true
                    break
                }
                f += df
                r += dr
            }
        }
        return false
    }

    /**
     * Why this position cannot occur in a game, in plain words, or null when
     * it can be played from. Checked for positions the user types or pastes,
     * since the engine may crash on an impossible one: exactly one king per
     * side, no pawn on the first or eighth rank, at most 16 pieces and 8
     * pawns per side, the side not to move not in check. Castling rights and
     * the en passant square are not judged here: [sanitized] drops the ones
     * the board contradicts.
     */
    fun problem(): String? {
        for (color in Color.entries) {
            val name = if (color == Color.WHITE) "White" else "Black"
            val pieces = board.filter { it?.color == color }
            val kings = pieces.count { it?.type == PieceType.KING }
            if (kings == 0) return "$name has no king."
            if (kings > 1) return "$name has more than one king."
            if (pieces.size > 16) return "$name has more than 16 pieces."
            if (pieces.count { it?.type == PieceType.PAWN } > 8) return "$name has more than 8 pawns."
        }
        for (square in 0..63) {
            val rank = Square.rank(square)
            if (board[square]?.type == PieceType.PAWN && (rank == 0 || rank == 7)) {
                return "A pawn stands on the first or eighth rank."
            }
        }
        if (isKingAttacked(sideToMove.opposite)) {
            return (if (sideToMove == Color.WHITE) "Black" else "White") + " is in check, but it is not their move."
        }
        return null
    }

    /**
     * This position without the castling rights and en passant square the
     * board contradicts (a right whose king or rook is not on its square; an
     * en passant square no pawn can just have passed), as Lichess does.
     */
    fun sanitized(): Position {
        var rights = castling
        fun keep(right: Int, color: Color, rookFile: Int) {
            val rank = if (color == Color.WHITE) 0 else 7
            val ok = board[Square.of(4, rank)] == Piece(color, PieceType.KING) &&
                board[Square.of(rookFile, rank)] == Piece(color, PieceType.ROOK)
            if (!ok) rights = rights and right.inv()
        }
        keep(WHITE_KINGSIDE, Color.WHITE, 7)
        keep(WHITE_QUEENSIDE, Color.WHITE, 0)
        keep(BLACK_KINGSIDE, Color.BLACK, 7)
        keep(BLACK_QUEENSIDE, Color.BLACK, 0)
        var ep = epSquare
        if (ep >= 0) {
            // The pawn that just moved belongs to the side not to move: it
            // passed over ep, landed one rank beyond, and left its start empty.
            val mover = sideToMove.opposite
            val epRank = if (mover == Color.WHITE) 2 else 5
            val forward = if (mover == Color.WHITE) 1 else -1
            val file = Square.file(ep)
            val ok = Square.rank(ep) == epRank &&
                board[ep] == null &&
                board[Square.of(file, epRank - forward)] == null &&
                board[Square.of(file, epRank + forward)] == Piece(mover, PieceType.PAWN)
            if (!ok) ep = -1
        }
        return if (rights == castling && ep == epSquare) this
        else Position(board, sideToMove, rights, ep, halfmoveClock, fullmoveNumber)
    }

    private fun isKingAttacked(color: Color): Boolean {
        val king = board.indexOfFirst { it == Piece(color, PieceType.KING) }
        return king >= 0 && isAttacked(king, color.opposite)
    }

    private fun pseudoLegalMoves(): List<Move> {
        val moves = mutableListOf<Move>()
        for (from in 0..63) {
            val piece = board[from] ?: continue
            if (piece.color != sideToMove) continue
            when (piece.type) {
                PieceType.PAWN -> pawnMoves(from, moves)
                PieceType.KNIGHT -> stepMoves(from, KNIGHT_STEPS, moves)
                PieceType.BISHOP -> slideMoves(from, BISHOP_DIRECTIONS, moves)
                PieceType.ROOK -> slideMoves(from, ROOK_DIRECTIONS, moves)
                PieceType.QUEEN -> slideMoves(from, ROOK_DIRECTIONS + BISHOP_DIRECTIONS, moves)
                PieceType.KING -> {
                    stepMoves(from, KING_STEPS, moves)
                    castlingMoves(from, moves)
                }
            }
        }
        return moves
    }

    private fun pawnMoves(from: Int, moves: MutableList<Move>) {
        val white = sideToMove == Color.WHITE
        val forward = if (white) 1 else -1
        val file = Square.file(from)
        val rank = Square.rank(from)
        val lastRank = if (white) 7 else 0

        fun add(to: Int) {
            if (Square.rank(to) == lastRank) PROMOTIONS.forEach { moves += Move(from, to, it) } else moves += Move(from, to)
        }

        val one = Square.of(file, rank + forward)
        if (board[one] == null) {
            add(one)
            val startRank = if (white) 1 else 6
            val two = Square.of(file, rank + 2 * forward)
            if (rank == startRank && board[two] == null) moves += Move(from, two)
        }
        for (df in listOf(-1, 1)) {
            val f = file + df
            if (f !in 0..7) continue
            val to = Square.of(f, rank + forward)
            val target = board[to]
            if ((target != null && target.color != sideToMove) || to == epSquare) add(to)
        }
    }

    private fun stepMoves(from: Int, steps: List<Pair<Int, Int>>, moves: MutableList<Move>) {
        val file = Square.file(from)
        val rank = Square.rank(from)
        for ((df, dr) in steps) {
            val f = file + df
            val r = rank + dr
            if (f !in 0..7 || r !in 0..7) continue
            val to = Square.of(f, r)
            if (board[to]?.color != sideToMove) moves += Move(from, to)
        }
    }

    private fun slideMoves(from: Int, directions: List<Pair<Int, Int>>, moves: MutableList<Move>) {
        val file = Square.file(from)
        val rank = Square.rank(from)
        for ((df, dr) in directions) {
            var f = file + df
            var r = rank + dr
            while (f in 0..7 && r in 0..7) {
                val to = Square.of(f, r)
                val target = board[to]
                if (target == null) {
                    moves += Move(from, to)
                } else {
                    if (target.color != sideToMove) moves += Move(from, to)
                    break
                }
                f += df
                r += dr
            }
        }
    }

    private fun castlingMoves(from: Int, moves: MutableList<Move>) {
        val white = sideToMove == Color.WHITE
        val home = if (white) Square.of(4, 0) else Square.of(4, 7)
        if (from != home) return
        val enemy = sideToMove.opposite
        val rook = Piece(sideToMove, PieceType.ROOK)
        val kingside = if (white) WHITE_KINGSIDE else BLACK_KINGSIDE
        val queenside = if (white) WHITE_QUEENSIDE else BLACK_QUEENSIDE

        // The king may not castle out of, through, or into check; the
        // destination is checked with the other legal-move filtering.
        if (castling and kingside != 0 && board[home + 3] == rook &&
            board[home + 1] == null && board[home + 2] == null &&
            !isAttacked(home, enemy) && !isAttacked(home + 1, enemy)
        ) {
            moves += Move(home, home + 2)
        }
        if (castling and queenside != 0 && board[home - 4] == rook &&
            board[home - 1] == null && board[home - 2] == null && board[home - 3] == null &&
            !isAttacked(home, enemy) && !isAttacked(home - 1, enemy)
        ) {
            moves += Move(home, home - 2)
        }
    }

    private fun insufficientMaterial(): Boolean {
        val others = board.withIndex().filter { (_, p) -> p != null && p.type != PieceType.KING }
        if (others.isEmpty()) return true
        if (others.size == 1) return others[0].value!!.type in setOf(PieceType.KNIGHT, PieceType.BISHOP)
        // Only bishops, all on squares of one color: no mate is possible.
        if (others.all { it.value!!.type == PieceType.BISHOP }) {
            return others.map { (Square.file(it.index) + Square.rank(it.index)) % 2 }.distinct().size == 1
        }
        return false
    }

    companion object {
        fun start(): Position = fromFen(START_FEN)!!

        /** Parses a FEN; null when malformed. Missing clocks default to 0 and 1. */
        fun fromFen(fen: String): Position? {
            val parts = fen.trim().split(Regex("\\s+"))
            if (parts.size < 4) return null
            val board = arrayOfNulls<Piece>(64)
            val ranks = parts[0].split('/')
            if (ranks.size != 8) return null
            for ((i, row) in ranks.withIndex()) {
                val rank = 7 - i
                var file = 0
                for (c in row) {
                    if (c.isDigit()) {
                        file += c - '0'
                    } else {
                        val type = PieceType.fromLetter(c) ?: return null
                        if (file > 7) return null
                        board[Square.of(file, rank)] = Piece(if (c.isUpperCase()) Color.WHITE else Color.BLACK, type)
                        file++
                    }
                }
                if (file != 8) return null
            }
            val side = when (parts[1]) {
                "w" -> Color.WHITE
                "b" -> Color.BLACK
                else -> return null
            }
            var rights = 0
            if (parts[2] != "-") {
                for (c in parts[2]) {
                    rights = rights or when (c) {
                        'K' -> WHITE_KINGSIDE
                        'Q' -> WHITE_QUEENSIDE
                        'k' -> BLACK_KINGSIDE
                        'q' -> BLACK_QUEENSIDE
                        else -> return null
                    }
                }
            }
            val ep = if (parts[3] == "-") -1 else Square.parse(parts[3]) ?: return null
            val halfmove = parts.getOrNull(4)?.toIntOrNull() ?: 0
            val fullmove = parts.getOrNull(5)?.toIntOrNull() ?: 1
            return Position(board, side, rights, ep, halfmove, fullmove)
        }
    }
}
