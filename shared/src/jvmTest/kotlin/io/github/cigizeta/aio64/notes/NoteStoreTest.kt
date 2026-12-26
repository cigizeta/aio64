package io.github.cigizeta.aio64.notes

import io.github.cigizeta.aio64.chess.Position
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoteStoreTest {
    private val dir: File = Files.createTempDirectory("notes").toFile()
    private var clock = 1000L
    private fun store() = NoteStore(dir) { clock++ }

    private val key = noteKey(Position.start())

    @Test
    fun aTextIsNotTheNoteUntilSaved() {
        val notes = store()
        notes.keep(key, "The", base = 0)
        notes.keep(key, "The start", base = 0)
        assertTrue(notes.saved().isEmpty())
        assertEquals(listOf("The start"), notes.unsaved().map { it.text })
        assertEquals(1, notes.save(key, "The start", draft = true, base = 0)?.version)
        assertEquals(listOf("The start"), notes.saved().map { it.text })
        assertTrue(notes.unsaved().isEmpty())
        assertEquals(2, notes.save(key, "The start position", draft = true, base = 1)?.version)
    }

    @Test
    fun aStaleSaveChangesNothing() {
        val notes = store()
        val first = notes.save(key, "first", draft = true, base = 0)
        notes.keep(key, "from an old copy", base = 0)
        val refused = assertFailsWith<StaleNoteException> { notes.save(key, "from an old copy", draft = true, base = 0) }
        assertEquals(first, refused.stored)
        assertEquals(listOf(first), notes.saved())
        assertEquals(1, notes.unsaved().size, "the text is kept")
    }

    @Test
    fun emptyMeansDeleted() {
        val notes = store()
        assertNull(notes.save(key, "", draft = true, base = 0), "an empty new note is no note")
        notes.save(key, "something", draft = true, base = 0)
        assertNull(notes.save(key, "  \n", draft = true, base = 1))
        assertTrue(notes.saved().isEmpty())
        assertEquals(1, notes.save(key, "again", draft = true, base = 0)?.version)
    }

    @Test
    fun savingTheSameChangesNothing() {
        val notes = store()
        val note = notes.save(key, "same", draft = true, base = 0)
        assertEquals(note, notes.save(key, "same\n", draft = true, base = 1))
        assertEquals(2, notes.save(key, "same", draft = false, base = 1)?.version, "the switch is a change")
    }

    @Test
    fun keptAcrossRestarts() {
        store().save(key, "kept", draft = false, base = 0)
        store().keep("another", "unfinished", base = 0)
        assertEquals(listOf("kept" to false), store().saved().map { it.text to it.draft })
        assertEquals(listOf("unfinished"), store().unsaved().map { it.text })
    }

    @Test
    fun piecesDifferByCaseAlone() {
        val notes = store()
        notes.save("N", "a white knight", draft = true, base = 0)
        notes.save("n", "a black one", draft = true, base = 0)
        assertEquals(2, notes.saved().size)
    }

    @Test
    fun aDamagedFileCountsAsAbsent() {
        val notes = store()
        notes.save(key, "note", draft = true, base = 0)
        File(dir, "saved").listFiles()!!.single().writeText("{not json")
        assertTrue(notes.saved().isEmpty())
    }
}
