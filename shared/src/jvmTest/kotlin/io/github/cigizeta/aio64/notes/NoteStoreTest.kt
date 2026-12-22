package io.github.cigizeta.aio64.notes

import io.github.cigizeta.aio64.chess.GameRef
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoteStoreTest {
    private val dir: File = Files.createTempDirectory("notes").toFile()
    private var clock = 1000L
    private fun store() = NoteStore(dir) { clock++ }

    private val key = noteKey(GameRef("lichess", "AbCd1234"))

    @Test
    fun oneSessionIsOneVersion() {
        val notes = store()
        notes.draft(key, "The", base = 0)
        notes.draft(key, "The King's Pawn", base = 0)
        assertNull(notes.note(key), "a draft is not the note yet")
        val index = notes.commit(key, "The King's Pawn", base = 0)
        assertEquals(1, index[key]?.version)
        assertTrue(index.has(key))
        assertEquals("The King's Pawn", notes.note(key)?.text)
        assertTrue(notes.drafts().isEmpty(), "the draft is gone once committed")
        assertEquals(2, notes.commit(key, "The King's Pawn opening", base = 1)[key]?.version)
    }

    @Test
    fun aStaleSaveChangesNothing() {
        val notes = store()
        notes.commit(key, "first", base = 0)
        notes.draft(key, "from an old copy", base = 0)
        val refused = assertFailsWith<StaleNoteException> { notes.commit(key, "from an old copy", base = 0) }
        assertEquals(1, refused.stored)
        assertEquals("first", notes.note(key)?.text)
        assertEquals(1, notes.drafts().size, "the draft is kept")
    }

    @Test
    fun emptyMeansDeletedAndRemembered() {
        val notes = store()
        notes.commit(key, "something", base = 0)
        val index = notes.commit(key, "  \n", base = 1)
        assertFalse(index.has(key))
        assertEquals(true, index[key]?.deleted)
        assertEquals(2, index[key]?.version)
        assertNull(notes.note(key))
    }

    @Test
    fun aSessionChangingNothingChangesNothing() {
        val notes = store()
        assertNull(notes.commit(key, "", base = 0)[key], "an empty new note is no note")
        notes.commit(key, "same", base = 0)
        assertEquals(1, notes.commit(key, "same", base = 1)[key]?.version)
    }

    @Test
    fun anotherSiteIsAnotherGame() {
        val notes = store()
        val index = notes.commit(key, "note", base = 0)
        assertFalse(index.has(noteKey(GameRef("chesscom", "AbCd1234"))))
    }

    @Test
    fun keptAcrossRestartsDraftsIncluded() {
        store().commit(key, "kept", base = 0)
        store().draft("chesscom/7", "unfinished", base = 0)
        val again = store()
        assertTrue(again.index().has(key))
        assertEquals("kept", again.note(key)?.text)
        assertEquals(listOf("unfinished"), again.drafts().map { it.text })
    }

    @Test
    fun aDamagedFileCountsAsAbsent() {
        val notes = store()
        notes.commit(key, "note", base = 0)
        File(dir, "index.json").writeText("{not json")
        assertTrue(notes.index().entries.isEmpty())
    }
}
