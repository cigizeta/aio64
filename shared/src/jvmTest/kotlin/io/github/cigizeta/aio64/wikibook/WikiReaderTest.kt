package io.github.cigizeta.aio64.wikibook

import io.github.cigizeta.aio64.chess.Position
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration

/** What the tab says, with a false Wikibook in place of files and network. */
class WikiReaderTest {
    private val start = Position.start()
    private val afterE4 = start.play(start.moveFromUci("e2e4")!!)
    private val e4 = WikiEntry(1, "Chess Opening Theory/1. e4", 5, 100, "1. e4", afterE4.zobrist)

    private inner class FalseBook(
        var stored: WikiPage? = null,
        var known: WikiList? = WikiList(0, listOf(e4)),
        var fresh: WikiList = WikiList(0, listOf(e4)),
        var failure: WikiException? = null,
        var old: Boolean = false,
    ) : Wikibook {
        var listsAsked = 0
        var pagesAsked = 0

        override suspend fun list() = known
        override fun isOld(list: WikiList) = old
        override suspend fun freshList(): WikiList {
            listsAsked++
            failure?.let { throw it }
            return fresh
        }
        override suspend fun stored(entry: WikiEntry) = stored
        override suspend fun page(entry: WikiEntry): WikiPage? {
            pagesAsked++
            failure?.let { throw it }
            return WikiPage(entry.id, entry.revision, "New.")
        }
        override suspend fun read(page: WikiPage) = listOf(WikiBlock(WikiKind.PARAGRAPH, listOf(WikiRun(page.html))))
    }

    private fun FalseBook.reader() = WikiReader(this, rest = Duration.ZERO)

    private fun WikiReader.at(position: Position, moves: String): WikiShown? = runBlocking { read(position, moves) }.let { shown }

    private fun text(shown: WikiShown?) = assertIs<WikiShown.Page>(shown).blocks.single().text

    @Test
    fun aPositionWithoutAPageAsksNothing() {
        val book = FalseBook()
        assertEquals(WikiShown.NoPage, book.reader().at(start, ""))
        assertEquals(0, book.listsAsked + book.pagesAsked)
    }

    @Test
    fun aStoredPageIsAskedAgainOnlyWhenItChanged() {
        val same = FalseBook(stored = WikiPage(1, 5, "Old."))
        assertEquals("Old.", text(same.reader().at(afterE4, "1. e4")))
        assertEquals(0, same.pagesAsked)
        val changed = FalseBook(stored = WikiPage(1, 4, "Old."))
        assertEquals("New.", text(changed.reader().at(afterE4, "1. e4")))
    }

    @Test
    fun onlyAPageByOtherMovesSaysSo() {
        val reader = FalseBook(stored = WikiPage(1, 5, "Old.")).reader()
        assertEquals(false, assertIs<WikiShown.Page>(reader.at(afterE4, "1. e4")).otherOrder)
        assertEquals(true, assertIs<WikiShown.Page>(reader.at(afterE4, "other moves")).otherOrder)
    }

    @Test
    fun anOlderTextStaysWhenTheNewOneFails() {
        val book = FalseBook(stored = WikiPage(1, 4, "Old."), failure = WikiException(true, ""))
        assertEquals("Old.", text(book.reader().at(afterE4, "1. e4")))
    }

    @Test
    fun failuresAreSaidInPlainWords() {
        val offline = WikiException(true, "")
        assertEquals(
            WikiShown.Failed("No connection: this page is not stored yet."),
            FalseBook(failure = offline).reader().at(afterE4, "1. e4"),
        )
        assertEquals(
            WikiShown.Failed("No connection: the Wikibook has not been read yet."),
            FalseBook(known = null, failure = offline).reader().at(afterE4, "1. e4"),
        )
        assertEquals(
            WikiShown.Failed("Wikibooks did not answer."),
            FalseBook(failure = WikiException(false, "")).reader().at(afterE4, "1. e4"),
        )
    }

    @Test
    fun anOldListIsRenewedAndItsNewPagesShown() {
        val book = FalseBook(known = WikiList(0, emptyList()), old = true)
        assertEquals("New.", text(book.reader().at(afterE4, "1. e4")))
        assertEquals(1, book.listsAsked)
    }

    @Test
    fun aListThatFailsIsNotAskedAgainAtEveryMove() {
        val book = FalseBook(old = true, failure = WikiException(false, ""))
        val reader = book.reader()
        repeat(3) { assertEquals(WikiShown.NoPage, reader.at(start, "")) }
        assertEquals(1, book.listsAsked)
    }
}
