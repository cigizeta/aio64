package io.github.cigizeta.aio64.notes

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

    private val key = -42L
    private val fen = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq -"

    @Test
    fun oneSessionIsOneVersion() {
        val notes = store()
        notes.draft(key, fen, "The", base = 0)
        notes.draft(key, fen, "The King's Pawn", base = 0)
        assertNull(notes.note(key), "a draft is not the note yet")
        val index = notes.commit(key, fen, "The King's Pawn", base = 0)
        assertEquals(1, index[key]?.version)
        assertTrue(index.has(key, fen))
        assertEquals("The King's Pawn", notes.note(key)?.text)
        assertTrue(notes.drafts().isEmpty(), "the draft is gone once committed")
        assertEquals(2, notes.commit(key, fen, "The King's Pawn opening", base = 1)[key]?.version)
    }

    @Test
    fun aStaleSaveChangesNothing() {
        val notes = store()
        notes.commit(key, fen, "first", base = 0)
        notes.draft(key, fen, "from an old copy", base = 0)
        val refused = assertFailsWith<StaleNoteException> { notes.commit(key, fen, "from an old copy", base = 0) }
        assertEquals(1, refused.stored)
        assertEquals("first", notes.note(key)?.text)
        assertEquals(1, notes.drafts().size, "the draft is kept")
    }

    @Test
    fun emptyMeansDeletedAndRemembered() {
        val notes = store()
        notes.commit(key, fen, "something", base = 0)
        val index = notes.commit(key, fen, "  \n", base = 1)
        assertFalse(index.has(key, fen))
        assertEquals(true, index[key]?.deleted)
        assertEquals(2, index[key]?.version)
        assertNull(notes.note(key))
    }

    @Test
    fun aSessionChangingNothingChangesNothing() {
        val notes = store()
        assertNull(notes.commit(key, fen, "", base = 0)[key], "an empty new note is no note")
        notes.commit(key, fen, "same", base = 0)
        assertEquals(1, notes.commit(key, fen, "same", base = 1)[key]?.version)
    }

    @Test
    fun anotherFenIsAnotherPosition() {
        val notes = store()
        val index = notes.commit(key, fen, "note", base = 0)
        assertFalse(index.has(key, "8/8/8/8/8/8/8/8 w - -"))
    }

    @Test
    fun keptAcrossRestartsDraftsIncluded() {
        store().commit(key, fen, "kept", base = 0)
        store().draft(7L, fen, "unfinished", base = 0)
        val again = store()
        assertTrue(again.index().has(key, fen))
        assertEquals("kept", again.note(key)?.text)
        assertEquals(listOf("unfinished"), again.drafts().map { it.text })
    }

    @Test
    fun aDamagedFileCountsAsAbsent() {
        val notes = store()
        notes.commit(key, fen, "note", base = 0)
        File(dir, "index.json").writeText("{not json")
        assertTrue(notes.index().entries.isEmpty())
    }
}
