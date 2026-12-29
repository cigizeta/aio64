package io.github.cigizeta.aio64.notes

import io.github.cigizeta.aio64.chess.Position
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The names and the content of the notes' files: an agreement with the
 * exporter that makes the book. */
class NoteFileTest {
    private fun after(vararg uci: String): Position =
        uci.fold(Position.start()) { p, m -> p.play(p.moveFromUci(m)!!) }

    @Test
    fun aPositionIsAFileNameAndBack() {
        val names = mapOf(
            after("e2e4") to
                "rnbqkbnr-pppppppp-8-8-4P3-8-PPPP1PPP-RNBQKBNR_b_KQkq_-.md",
            after("e2e4", "e7e6", "d2d4") to
                "rnbqkbnr-pppp1ppp-4p3-8-3PP3-8-PPP2PPP-RNBQKBNR_b_KQkq_-.md",
            after("e2e4", "e7e5", "g1f3", "b8c6", "f1c4") to
                "r1bqkbnr-pppp1ppp-2n5-4p3-2B1P3-5N2-PPPP1PPP-RNBQK2R_b_KQkq_-.md",
            after("e2e4", "a7a6", "e4e5", "d7d5") to
                "rnbqkbnr-1pp1pppp-p7-3pP3-8-8-PPPP1PPP-RNBQKBNR_w_KQkq_d6.md",
        )
        for ((position, name) in names) {
            val key = noteKey(position)
            assertEquals("notes/$name", notePath(key))
            assertEquals(key, noteKeyAt("notes/$name"))
            assertEquals(position.noteFen, notePosition(key)?.noteFen)
        }
    }

    @Test
    fun aFenReachesTheSameNoteAsTheMoves() {
        val played = noteKey(after("e2e4", "e7e5"))
        val board = "rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR"
        // Other clocks, and an en passant square no pawn can take on.
        assertEquals(played, noteKey(Position.fromFen("$board w KQkq e6 0 2")!!))
        assertEquals(played, noteKey(Position.fromFen("$board w KQkq - 7 30")!!))
        // Castling rights without their rooks.
        val wrong = noteKey(Position.fromFen("4k3/8/8/8/8/8/8/4K2R w KQkq - 0 1")!!)
        assertEquals("4k3-8-8-8-8-8-8-4K2R_w_K_-", wrong)
        assertNotNull(notePosition(wrong))
    }

    @Test
    fun noCastlingLeftIsNotASlash() {
        val key = "4k3-8-8-8-8-8-8-4K3_w_-_-"
        assertEquals("4k3/8/8/8/8/8/8/4K3 w - -", notePosition(key)?.noteFen)
    }

    @Test
    fun otherFilesAreNoNotes() {
        assertNull(noteKeyAt("README.md"))
        assertNull(noteKeyAt("notes/README.md"))
        assertNull(noteKeyAt("notes/4k3-8-8-8-8-8-8-4K3_w_-_-.txt"))
        assertNull(noteKeyAt("other/4k3-8-8-8-8-8-8-4K3_w_-_-.md"))
        // No white king; castling in another order; a right without its rook.
        assertNull(notePosition("4k3-8-8-8-8-8-8-8_w_-_-"))
        assertNull(notePosition("rnbqkbnr-pppppppp-8-8-4P3-8-PPPP1PPP-RNBQKBNR_b_kqKQ_-"))
        assertNull(notePosition("4k3-8-8-8-8-8-8-4K3_w_K_-"))
        // An en passant square no pawn can take on.
        assertNull(notePosition("rnbqkbnr-pppppppp-8-8-4P3-8-PPPP1PPP-RNBQKBNR_b_KQkq_e3"))
    }

    @Test
    fun theContentAsWritten() {
        val content = NoteContent("What matters.\n\n- A plan\n")
        val file = "---\n---\n\nWhat matters.\n\n- A plan\n"
        assertEquals(file, content.write())
        assertEquals(NoteContent("What matters.\n\n- A plan"), NoteContent.read(file))
    }

    @Test
    fun invisibleSpacesAreNotStored() {
        assertEquals("One.\n\n  Two  words.\nThree.", noteText(" \n\nOne.  \n \t\n  Two  words. \r\nThree.\n  \n"))
        assertEquals("", noteText("  \n \n"))
    }

    @Test
    fun unknownHeaderFieldsAreWrittenBack() {
        val file = "---\ntags:\n  - gambit\n  draft: true\nweight: 3\n---\n\nText.\n"
        val content = assertNotNull(NoteContent.read(file))
        assertEquals(file, content.write(), "the nested draft is another field")
        // The one older versions wrote goes.
        assertEquals(content, NoteContent.read(file.replace("---\ntags", "---\ndraft: false\ntags")))
    }

    @Test
    fun aRuleInTheTextIsNotTheHeadersEnd() {
        val content = NoteContent("Above.\n\n---\n\nBelow.")
        assertEquals(content, NoteContent.read(content.write()))
    }

    @Test
    fun windowsLinesAreRead() {
        assertEquals(NoteContent("One.\nTwo."), NoteContent.read("---\r\ndraft: true\r\n---\r\n\r\nOne.\r\nTwo.\r\n"))
    }

    @Test
    fun withoutAHeaderAFileIsNoNote() {
        assertNull(NoteContent.read(""))
        assertNull(NoteContent.read("Only text.\n"))
        assertNull(NoteContent.read("---\ndraft: true\n\nNever closed.\n"))
    }
}
