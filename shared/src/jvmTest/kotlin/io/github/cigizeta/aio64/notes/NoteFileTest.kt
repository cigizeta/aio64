package io.github.cigizeta.aio64.notes

import io.github.cigizeta.aio64.chess.Position
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The names and the content of the notes' files: an agreement with the
 * exporter that makes the book. */
class NoteFileTest {
    private fun after(vararg uci: String): Position =
        uci.fold(Position.start()) { p, m -> p.play(p.moveFromUci(m)!!) }

    private val kings = "4k3-8-8-8-8-8-8-4K3_w_-_-"

    @Test
    fun base32AsInTheRfc() {
        val examples = mapOf(
            "" to "", "f" to "my", "fo" to "mzxq", "foo" to "mzxw6",
            "foob" to "mzxw6yq", "fooba" to "mzxw6ytb", "foobar" to "mzxw6ytboi",
        )
        for ((text, encoded) in examples) {
            assertEquals(encoded, base32(text))
            assertEquals(text, fromBase32(encoded))
        }
        assertNull(fromBase32("MZXW6"))
        assertNull(fromBase32("mzxw1"))
    }

    @Test
    fun aPositionIsAKeyAndAFileNameAndBack() {
        val keys = mapOf(
            Position.start() to
                "rnbqkbnr-pppppppp-8-8-8-8-PPPPPPPP-RNBQKBNR_w_KQkq_-",
            after("e2e4", "e7e5", "g1f3", "b8c6", "f1c4") to
                "r1bqkbnr-pppp1ppp-2n5-4p3-2B1P3-5N2-PPPP1PPP-RNBQK2R_b_KQkq_-",
            after("e2e4", "a7a6", "e4e5", "d7d5") to
                "rnbqkbnr-1pp1pppp-p7-3pP3-8-8-PPPP1PPP-RNBQKBNR_w_KQkq_d6",
            Position.fromFen("4k3/8/8/8/8/8/8/4K3 w - - 0 1")!! to kings,
        )
        for ((position, key) in keys) {
            assertEquals(key, noteKey(position))
            assertEquals("notes/${base32(position.noteFen)}.md", notePath(key))
            assertEquals(key, noteKeyAt(notePath(key)))
            assertEquals(position.noteFen, notePosition(key)?.noteFen)
        }
        // Written out: the exporter must find the same name.
        assertEquals("notes/grvtglzyf44c6obphaxtqlzyf42ewmzao4qc2ibn.md", notePath(kings))
    }

    @Test
    fun namesDifferAlsoWithoutCapitals() {
        val pairs = listOf(
            "4k3-8-8-8-8-8-8-N3K3_w_-_-" to "4k3-8-8-8-8-8-8-n3K3_w_-_-",
            "r3k2r-8-8-8-8-8-8-R3K2R_w_KQ_-" to "r3k2r-8-8-8-8-8-8-R3K2R_w_kq_-",
        )
        for ((a, b) in pairs) {
            assertEquals(a.lowercase(), b.lowercase())
            assertNotEquals(notePath(a).lowercase(), notePath(b).lowercase())
            assertEquals(a, noteKeyAt(notePath(a)))
            assertEquals(b, noteKeyAt(notePath(b)))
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
        val name = base32("4k3/8/8/8/8/8/8/4K3 w - -")
        assertEquals(kings, noteKeyAt("notes/$name.md"))
        assertNull(noteKeyAt("notes/$name.txt"))
        assertNull(noteKeyAt("other/$name.md"))
        assertNull(noteKeyAt("notes/${name.uppercase()}.md"))
        // The name before Base32, and that name in Base32.
        assertNull(noteKeyAt("notes/$kings.md"))
        assertNull(noteKeyAt("notes/${base32(kings)}.md"))
        assertNull(noteKeyAt("notes/${base32("not a position")}.md"))
        // The same FEN, but with a last bit that should be 0.
        val start = notePath(noteKey(Position.start())).removeSuffix(".md")
        assertEquals('q', start.last())
        assertNull(noteKeyAt(start.dropLast(1) + "r.md"))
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
        val file = "---\nfen: 4k3/8/8/8/8/8/8/4K3 w - -\n---\n\nWhat matters.\n\n- A plan\n"
        assertEquals(file, content.write(kings))
        assertEquals(NoteContent("What matters.\n\n- A plan"), NoteContent.read(file))
    }

    @Test
    fun theFenIsWrittenOnceAndFromTheKey() {
        val right = "---\nfen: 4k3/8/8/8/8/8/8/4K3 w - -\nweight: 3\n---\n\nText.\n"
        assertEquals(right, NoteContent.read(right)?.write(kings))
        // None yet, and another position's, not on the first line.
        assertEquals(right, NoteContent.read("---\nweight: 3\n---\n\nText.\n")?.write(kings))
        assertEquals(right, NoteContent.read("---\nweight: 3\nfen: 8/8 b - -\n---\n\nText.\n")?.write(kings))
    }

    @Test
    fun invisibleSpacesAreNotStored() {
        assertEquals("One.\n\n  Two  words.\nThree.", noteText(" \n\nOne.  \n \t\n  Two  words. \r\nThree.\n  \n"))
        assertEquals("", noteText("  \n \n"))
    }

    @Test
    fun unknownHeaderFieldsAreWrittenBack() {
        val file = "---\nfen: 4k3/8/8/8/8/8/8/4K3 w - -\ntags:\n  - gambit\n  draft: true\nweight: 3\n---\n\nText.\n"
        val content = assertNotNull(NoteContent.read(file))
        assertEquals(file, content.write(kings), "the nested draft is another field")
        // The one older versions wrote goes.
        assertEquals(content, NoteContent.read(file.replace("\ntags", "\ndraft: false\ntags")))
    }

    @Test
    fun aRuleInTheTextIsNotTheHeadersEnd() {
        val content = NoteContent("Above.\n\n---\n\nBelow.")
        assertEquals(content, NoteContent.read(content.write(kings)))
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
