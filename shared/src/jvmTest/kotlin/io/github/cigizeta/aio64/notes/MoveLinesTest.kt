package io.github.cigizeta.aio64.notes

import io.github.cigizeta.aio64.chess.Position
import kotlin.test.Test
import kotlin.test.assertEquals

class MoveLinesTest {
    private val start = Position.start()

    private fun after(vararg uci: String): Position = uci.fold(start) { p, m -> p.play(p.moveFromUci(m)!!) }

    private fun position(fen: String): Position = Position.fromFen(fen)!!

    /** Each mark's text and reason. */
    private fun marks(text: String, position: Position = start) =
        checkMoveLines(text, position).map { text.substring(it.start, it.end) to it.reason }

    private fun assertRight(text: String, position: Position = start) = assertEquals(emptyList(), marks(text, position), text)

    /** The first mark: the mistake. */
    private fun assertWrong(at: String, reason: String, text: String, position: Position = start) =
        assertEquals(at to reason, marks(text, position).firstOrNull(), text)

    @Test
    fun textWithoutBracketsIsNotRead() {
        assertRight("")
        assertRight("Nf9 is no move; 3. Bc4 `e5` *is* fine.\n\n- so is this")
    }

    @Test
    fun aSemicolonAfterEveryBlackMove() {
        assertRight("[e4 e5; Nf3 Nc6;]")
        assertRight("[ e4  e5 ;\nNf3 ]")
        assertWrong("Nc6", "semicolon missing after Nc6", "[e4 e5; Nf3 Nc6]")
        assertEquals(
            listOf("e5" to "semicolon missing after e5", "Nf3 Nc6;" to null),
            marks("[e4 e5 Nf3 Nc6;]"),
        )
        assertWrong(";", "semicolon only after a Black move", "[e4; e5;]")
        assertWrong(";", "semicolon only after a Black move", "[e4 e5;; Nf3]")
    }

    @Test
    fun aColonIsNoSemicolon() = assertWrong("e5:", "write ; instead of :", "[e4 e5: Nf3]")

    @Test
    fun marksFollowTheTextWhileItIsEdited() {
        val old = "[Ke3] and [Ke4]"
        val marks = checkMoveLines(old, start)
        fun edited(new: String) = marks.movedTo(old, new).map { new.substring(it.start, it.end) to it.start }
        assertEquals(listOf("Ke3" to 1, "Ke4" to 11), edited(old))
        assertEquals(listOf("Ke3" to 1, "Ke4" to 12), edited("[Ke3] and, [Ke4]"))
        assertEquals(listOf("Ke3" to 3, "Ke4" to 13), edited("I [Ke3] and [Ke4]"))
        assertEquals(listOf("Ke4" to 10), edited("[e3] and [Ke4]"), "corrected")
        assertEquals(emptyList(), edited(""))
    }

    @Test
    fun aLineStartsFromTheNotesPosition() {
        val black = after("e2e4")
        assertRight("[e5; Nf3 Nc6;] or [c5;]", black)
        assertWrong("e4", "illegal move", "[e4 e5;]", black)
    }

    @Test
    fun capturesCanBeShort() {
        val position = after("e2e4", "d7d5")
        for (line in listOf("[exd5 Qxd5; Nc3]", "[ed5 Qd5; Nc3]", "[ed Qd5;]", "[exd Qxd5;]")) assertRight(line, position)
        assertWrong("d5", "illegal move", "[d5]", position)
        assertWrong("Nxf3", "not a capture", "[Nxf3]")
        // En passant.
        assertRight("[e4 a6; e5 d5; ed]")
        assertRight("[e4 a6; e5 d5; exd6]")
        assertWrong("ee", "illegal move", "[ee]")
    }

    @Test
    fun anAmbiguousMoveSaysWhich() {
        val pawns = position("4k3/8/6p1/5P2/6p1/5P2/8/4K3 w - - 0 1")
        assertWrong("fg", "ambiguous: fxg4 or fxg6", "[fg]", pawns)
        assertRight("[fg4]", pawns)
        assertWrong("Nd2", "ambiguous: Nbd2 or Nfd2", "[d4 d5; Nf3 Nf6; Nd2]")
        assertRight("[d4 d5; Nf3 Nf6; Nbd2]")
        assertRight("[Ngf3]")
    }

    @Test
    fun checkAndMateAreSaidExactlyWhenTrue() {
        assertRight("[e4 f6; Qh5+]")
        assertWrong("Qh5", "check: + missing", "[e4 f6; Qh5]")
        assertWrong("Qh5#", "not mate", "[e4 f6; Qh5#]")
        assertWrong("Nf3+", "not check", "[e4 e5; Nf3+]")
        assertRight("[f3 e5; g4 Qh4#;]")
        assertWrong("Qh4", "mate: # missing", "[f3 e5; g4 Qh4;]")
        assertWrong("Qh4+", "mate: # instead of +", "[f3 e5; g4 Qh4+;]")
    }

    @Test
    fun afterAMistakeTheLineIsNotChecked() {
        assertEquals(
            listOf("Ke3" to "illegal move", "Nc6;" to null, "Nf4" to "illegal move"),
            marks("[e4 e5; Ke3 Nc6;], [d4 d5;] or [Nf4]"),
        )
        assertWrong("hello", "not a move", "[e4 hello]")
        assertWrong("bc4", "illegal move", "[e4 e5; bc4]")
        assertRight("[e4 e5; Bc4]")
    }

    @Test
    fun castling() {
        assertRight("[e4 e5; Nf3 Nf6; Be2 Be7; O-O 0-0;]")
        assertWrong("Kg1", "illegal move", "[e4 e5; Nf3 Nf6; Be2 Be7; Kg1]")
        assertWrong("O-O", "illegal move", "[O-O]")
        assertRight("[O-O-O]", position("4k3/8/8/8/8/8/8/R3K3 w Q - 0 1"))
    }

    @Test
    fun aPromotionNeedsItsPiece() {
        val pawn = position("7k/P7/8/8/8/8/8/K7 w - - 0 1")
        for (line in listOf("[a8=Q+]", "[a8Q+]", "[a8=N]")) assertRight(line, pawn)
        assertWrong("a8", "promotion piece missing", "[a8]", pawn)
        assertWrong("a8=", "promotion piece missing", "[a8=]", pawn)
        assertWrong("e4=Q", "illegal move", "[e4=Q]")
    }

    @Test
    fun annotationsTouchTheirMove() {
        assertRight("[e4! f6?!; Qh5+!?]")
        assertWrong("e4!!!", "not a move", "[e4!!!]")
        assertWrong("!", "not a move", "[e4 !]")
        assertWrong("Qh5!+", "not a move", "[e4 f6; Qh5!+]")
    }

    @Test
    fun oneEvaluationAtTheEnd() {
        // With a true minus, and with the keyboard's hyphen.
        for (sign in EVALUATIONS + listOf("+-", "-+")) {
            assertRight("[$sign]")
            assertRight("[e4 $sign]")
            assertRight("[e4 e5; $sign]")
        }
        assertWrong("e5", "semicolon missing after e5", "[e4 e5 =]")
        assertWrong("=", "the evaluation comes last", "[e4 = e5;]")
        assertWrong("=", "the evaluation comes last", "[e4 = ±]")
        assertWrong("Nf3±", "put a space before ±", "[Nf3±]")
        assertWrong("Qh5+-", "put a space before +-", "[e4 f6; Qh5+-]")
        assertWrong("Qh5+\u2212", "put a space before +\u2212", "[e4 f6; Qh5+\u2212]")
        assertRight("[e4 f6; Qh5+ +-]")
        for (sign in listOf("+=", "+", "-", "\u2212")) assertWrong(sign, "not a move", "[e4 $sign]")
    }

    @Test
    fun aVariationReplacesTheMoveBeforeIt() {
        assertRight("[e4 e5; Nf3 (f4 exf4;) Nc6;]")
        assertRight("[e4 (d4 d5;) e5;]")
        assertRight("[e4 (d4) (c4) e5;]")
        assertRight("[e4 e5; (c5; Nf3) Nf3]")
        assertRight("[e4 e5; (c5; Nf3 (Nc3 Nc6;) d6;) Nf3]")
        assertRight("[c5; (e5; Nf3) Nf3 d6;]", after("e2e4"))
        assertRight("[e4(d4)e5;]")
        assertRight("[e4 e5; Nf3 (f4 exf4; =) Nc6; ⩲]")
        assertRight("[e4 (d4) =]")
        assertRight("(as in the Sicilian) [e4 c5;] (Nf9)")
    }

    @Test
    fun aMistakeInAVariationStaysThere() {
        assertEquals(listOf("e5" to "illegal move"), marks("[e4 (e5) e5;]"))
        assertEquals(
            listOf("Ke6" to "illegal move", ";" to null, "Ke6" to "illegal move", ";" to null),
            marks("[e4 (d4 Ke6;) Ke6;]"),
        )
        assertEquals(
            listOf(";" to "semicolon only after a Black move", "d5;" to null),
            marks("[e4 (d4; d5;) e5;]"),
        )
        assertEquals(listOf("d5" to "semicolon missing after d5"), marks("[e4 (d4 d5) e5;]"))
        assertEquals(listOf("(" to "empty variation"), marks("[e4 () e5;]"))
        assertEquals(listOf("=" to "no move before ="), marks("[e4 (=) e5;]"))
    }

    @Test
    fun afterAMistakeInTheLineItsVariationsAreNotChecked() {
        assertEquals(
            listOf("Ke3" to "illegal move", "(f4) Nc6;" to null),
            marks("[e4 e5; Ke3 (f4) Nc6;]"),
        )
        assertWrong("e5", "semicolon missing after e5", "[e4 e5 (c5; Nf3); Nf3]")
        assertWrong(";", "semicolon only after a Black move", "[e4 e5; (c5; Nf3); Nf3]")
        assertWrong("=", "the evaluation comes last", "[e4 = (d4)]")
        assertWrong("(", "no move before (", "[(e4) d4]")
    }

    @Test
    fun roundBracketsComeInPairs() {
        assertEquals(listOf("(" to ") missing", "d4 d5;" to null), marks("[e4 (d4 d5;]"))
        assertEquals(listOf("(" to ") missing", "d4 (c4) e5;" to null), marks("[e4 (d4 (c4) e5;]"))
        assertEquals(listOf(")" to "( missing", "Nf3" to null), marks("[e4 e5;) Nf3]"))
        // What comes before is checked.
        assertWrong("Ke3", "illegal move", "[Ke3 (d4]")
    }

    @Test
    fun bracketsComeInPairs() {
        assertWrong("[]", "empty brackets", "[]")
        assertWrong("[ ]", "empty brackets", "[ ]")
        assertEquals(listOf("[" to "] missing"), marks("[e4 e5;"))
        assertEquals(listOf("[" to "] missing"), marks("[e4\n\ne5]").take(1))
        assertEquals(listOf("[" to "] missing"), marks("[e4 [d4]"))
        assertEquals(listOf("]" to "[ missing"), marks("e4] and [d4]"))
        // One line break does not end the paragraph.
        assertRight("[e4 e5;\nNf3]")
    }
}
