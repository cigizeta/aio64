package io.github.cigizeta.aio64.notes

import io.github.cigizeta.aio64.notes.MarkdownKind.HEADING
import io.github.cigizeta.aio64.notes.MarkdownKind.ITEM
import io.github.cigizeta.aio64.notes.MarkdownKind.PARAGRAPH
import io.github.cigizeta.aio64.notes.MarkdownKind.QUOTE
import kotlin.test.Test
import kotlin.test.assertEquals

class MarkdownTest {
    private fun blocks(text: String) = readMarkdown(text).map { it.kind to it.text }

    private fun runs(text: String) = readMarkdown(text).single().runs

    private fun plain(text: String) = MarkdownRun(text)
    private fun moves(text: String) = MarkdownRun(text, moves = true)

    @Test
    fun aLineBreakIsASpaceAndAnEmptyLineAParagraph() {
        assertEquals(listOf(PARAGRAPH to "One two.", PARAGRAPH to "Three."), blocks("One\ntwo.\n\n\nThree.\n"))
        assertEquals(emptyList(), blocks(" \n"))
    }

    @Test
    fun aMoveAtTheStartOfALineIsNeverAList() {
        assertEquals(listOf(PARAGRAPH to "3. Bc4 is the Italian."), blocks("3. Bc4 is the Italian."))
        assertEquals(listOf(PARAGRAPH to "3. Bc4 Bc5 4. c3 Nf6"), blocks("3. Bc4 Bc5\n4. c3 Nf6"))
    }

    @Test
    fun aListNeedsAnEmptyLineBeforeIt() {
        assertEquals(listOf(PARAGRAPH to "Plans:", ITEM to "castle", ITEM to "push c4"), blocks("Plans:\n\n- castle\n- push c4"))
        assertEquals(listOf(PARAGRAPH to "Plans: - castle"), blocks("Plans:\n- castle"))
    }

    @Test
    fun itemsNestAndGoOnOverLines() {
        val read = readMarkdown("- one\n  goes on\n    - inner\n\n    - inner too\n- two")
        assertEquals(listOf("one goes on" to 1, "inner" to 2, "inner too" to 2, "two" to 1), read.map { it.text to it.level })
    }

    @Test
    fun headingsAndQuotes() {
        val read = readMarkdown("## The plan\nText.\n\n> A quote\n> goes on.\n>\n> Its end.")
        assertEquals(listOf(HEADING, PARAGRAPH, QUOTE, QUOTE), read.map { it.kind })
        assertEquals(listOf("The plan", "Text.", "A quote goes on.", "Its end."), read.map { it.text })
        assertEquals(2, read[0].level)
        assertEquals(listOf(PARAGRAPH to "#1 is mate"), blocks("#1 is mate"))
    }

    @Test
    fun boldAndItalic() {
        assertEquals(
            listOf(plain("a "), MarkdownRun("b", bold = true), plain(" "), MarkdownRun("c", italic = true), plain(" "), MarkdownRun("d", bold = true, italic = true)),
            runs("a **b** *c* ***d***"),
        )
        assertEquals(listOf(MarkdownRun("a ", bold = true), MarkdownRun("b", bold = true, italic = true)), runs("**a *b***"))
        // Marks that are none.
        for (typed in listOf("2 * 3 * 4", "some_file_name", "**never closed", "a * b")) assertEquals(listOf(plain(typed)), runs(typed))
        assertEquals(listOf(plain("*as typed*")), runs("""\*as typed\*"""))
    }

    @Test
    fun movesBetweenBackticks() {
        assertEquals(listOf(plain("Then "), moves("c4"), plain(" on c4.")), runs("Then `c4` on c4."))
        assertEquals(listOf(moves("Bd3 Bd6 | O-O O-O | Bg5")), runs("`Bd3  Bd6|O-O O-O |  Bg5`"))
        assertEquals(listOf(moves("...Nf6 | O-O")), runs("`...Nf6 | O-O`"))
        assertEquals(listOf(MarkdownRun("best: ", bold = true), MarkdownRun("c4", bold = true, moves = true)), runs("**best: `c4`**"))
        assertEquals(listOf(plain("`c4 never closed")), runs("`c4 never closed"))
        assertEquals(listOf(moves("a* b*")), runs("`a* b*`"), "no marks inside")
    }

    @Test
    fun linksOpenWebPagesOnly() {
        assertEquals(
            listOf(plain("See "), MarkdownRun("this", link = "https://lichess.org/study"), plain(".")),
            runs("See [this](https://lichess.org/study)."),
        )
        assertEquals(listOf(plain("[this](file:///etc)")), runs("[this](file:///etc)"))
        assertEquals(listOf(plain("[ Bb5 a6 ]")), runs("[ Bb5 a6 ]"))
    }
}
