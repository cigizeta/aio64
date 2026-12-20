package io.github.cigizeta.aio64.wikibook

import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.Position
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class WikiTextTest {
    private val titles = WikiTitles()

    private fun moves(line: String): String? = titles.read(WIKIBOOK_PREFIX + line)?.moves

    // Titles

    @Test
    fun titlesAreReadAsTheWikiWritesThem() {
        assertEquals("1. e4", moves("1. e4"))
        assertEquals("1. e4 c5 2. Nf3", moves("1. e4/1...c5/2. Nf3"))
        assertEquals("1. d4 Nf6 2. c4 e5 3. Bd2", moves("1. d4/1...Nf6/2. c4/2...e5/3.Bd2"), "no space")
        assertEquals("1. e4 e5 2. Nf3 Nc6", moves("1. e4/1...e5/2. Nf3 Nc6"), "no slash")
        assertEquals("1. e4 e5 2. Nf3 Nc6 3. Bc4 Bc5 4. O-O", moves("1. e4/1...e5/2. Nf3/2...Nc6/3. Bc4/3...Bc5/4. 0-0"), "zeros")
        assertEquals("1. d4 e6 2. c4 Bb4+ 3. Bd2", moves("1. d4/1...e6/2. c4/2...Bb4+/3. Bd2/"), "check, and a last slash")
        assertEquals("1. e4 e5", moves("1. e4/1\u2026e5"), "an ellipsis in one character")
    }

    @Test
    fun whatIsNotALineOfLegalMovesIsSkipped() {
        assertNull(moves("1. e4/1...e4"))
        assertNull(moves("Conventions for organization"))
        assertNull(moves(""))
        assertNull(titles.read("Chess/1. e4"))
    }

    @Test
    fun theMainPageIsTheStartingPositions() {
        val line = assertNotNull(titles.read("Chess Opening Theory"))
        assertEquals("", line.moves)
        assertEquals(Position.start().zobrist, line.key)
        assertNull(titles.read("Chess Opening Theory and more"))
    }

    @Test
    fun transpositionsReachOnePosition() {
        val one = assertNotNull(titles.read(WIKIBOOK_PREFIX + "1. d4/1...d5/2. c4"))
        val other = assertNotNull(titles.read(WIKIBOOK_PREFIX + "1. c4/1...d5/2. d4"))
        assertEquals(one.key, other.key)
        assertEquals("1. c4 d5 2. d4", other.moves)
    }

    @Test
    fun theBoardsMovesAreWrittenAsTheTitles() {
        val tree = GameTree()
        assertEquals("", movesTo(tree.current))
        for (uci in listOf("e2e4", "c7c5", "g1f3")) tree.play(tree.current.position.moveFromUci(uci)!!)
        assertEquals("1. e4 c5 2. Nf3", movesTo(tree.current))
    }

    @Test
    fun theBoardsOwnOrderWinsThenTheLongestPage() {
        fun entry(id: Long, line: String, length: Int) =
            titles.read(WIKIBOOK_PREFIX + line)!!.let { WikiEntry(id, line, 1, length, it.moves, it.key) }
        val list = WikiList(0, listOf(entry(1, "1. d4/1...d5/2. c4", 900), entry(2, "1. c4/1...d5/2. d4", 100)))
        val position = listOf("d2d4", "d7d5", "c2c4").fold(Position.start()) { p, m -> p.play(p.moveFromUci(m)!!) }
        assertEquals(2, list.page(position, "1. c4 d5 2. d4")?.id)
        assertEquals(1, list.page(position, "1. c4 d5 2. d4 and more")?.id)
        assertNull(list.page(Position.start(), ""))
    }

    // Text

    private fun shown(html: String) =
        worthReading(readWikiHtml(html)).map { if (it.kind == WikiKind.HEADING) "# ${it.text}" else it.text }

    @Test
    fun emptyAndUselessSectionsAreDropped() {
        val html = """
            <h2 data-mw-anchor="x">1. e4 · King's pawn opening</h2>
            <p>White opens lines.
            </p>
            <h3>Replies</h3><p>1...b5? simply loses a pawn.</p>
            <h2>Statistics</h2>
            <h2>Theory table</h2><p>1. e4</p>
            <h2>All possible Black responses</h2><h3>A list</h3><p>1...a6</p>
            <h2>REFERENCES</h2><p>A book.</p>
            <h2>Plans</h2><h3>For White</h3><p>Attack.</p><h3>For Black</h3><p> </p>
            <h2>External links</h2><p>A link.</p>
            <h2>Last</h2>
            <p>When contributing to this Wikibook, please follow the Conventions for organization.</p>
        """
        assertEquals(
            listOf(
                "# 1. e4 · King's pawn opening", "White opens lines.", "# Replies", "1...b5? simply loses a pawn.",
                "# Plans", "# For White", "Attack.",
            ),
            shown(html),
        )
    }

    @Test
    fun aTextWithoutHeadingsIsAllShown() {
        assertEquals(listOf("One.", "Two = 2."), shown("One.<p>Two = 2.</p>"))
        assertEquals(emptyList(), shown(""))
    }

    @Test
    fun boldItalicsAndQuotationsAreKept() {
        assertEquals(
            listOf(
                WikiBlock(
                    WikiKind.PARAGRAPH,
                    listOf(WikiRun("1...g6", bold = true), WikiRun(" is the "), WikiRun("Modern", italic = true), WikiRun(".")),
                ),
                WikiBlock(WikiKind.QUOTE, listOf(WikiRun("Best by test."), WikiRun("\n"), WikiRun("Fischer"))),
            ),
            readWikiHtml("<p><b>1...g6</b>\n is the <i>Modern</i>.</p><blockquote><p>Best by test.<br/>\nFischer</p></blockquote>"),
        )
    }

    @Test
    fun listsKeepTheirMarkersAndDepth() {
        val blocks = readWikiHtml("<ul><li>One<ul><li>Inside</li></ul></li><li><p>Two</p></li></ul><ol><li>First</li><li>Second</li></ol>")
        assertEquals(
            listOf("\u2022 1 One", "\u2022 2 Inside", "\u2022 1 Two", "1. 1 First", "2. 1 Second"),
            blocks.map { "${it.marker} ${it.level} ${it.text}" },
        )
    }

    @Test
    fun onlyTextIsLeftOfWhatIsNotAllowed() {
        val html = "<p onclick=\"x()\">See <a href=\"javascript:x()\">the <b>Sicilian</b></a>." +
            "<script>x()</script><style>p {}</style><img src=\"x\" onerror=\"x()\"></p>" +
            "<table><tr><td>Cell</td></tr></table><iframe src=\"x\"></iframe><p>1 &lt; 2 &amp; 3</p>"
        assertEquals(listOf("See the Sicilian.", "1 < 2 & 3"), shown(html))
    }
}
