package io.github.cigizeta.aio64.ui

import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.notes.GitHubException
import io.github.cigizeta.aio64.notes.NoteContent
import io.github.cigizeta.aio64.notes.NoteStore
import io.github.cigizeta.aio64.notes.NotesRemote
import io.github.cigizeta.aio64.notes.RemoteChangedException
import io.github.cigizeta.aio64.notes.RemoteFile
import io.github.cigizeta.aio64.notes.noteKey
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The notes between two devices, through a GitHub in memory. */
class NotesSyncTest {
    private var clock = 1_000_000_000L

    /** Past the moment a sync leaves a note just written alone. */
    private fun later(millis: Long = 120_000) {
        clock += millis
    }

    private class FakeGitHub(override val repository: String = "alice/notes") : NotesRemote {
        val files = mutableMapOf<String, RemoteFile>()
        private val blobs = mutableMapOf<String, String>()
        var broken = false
        var writes = 0
        private fun check() {
            if (broken) throw GitHubException("no connection")
        }

        fun set(key: String, text: String, draft: Boolean = true, header: List<String> = emptyList()) =
            put(key, NoteContent(text, draft, header).write())

        private fun put(key: String, content: String): String {
            val sha = "sha of $content"
            blobs[sha] = content
            files[key] = RemoteFile(content, sha)
            return sha
        }

        fun text(key: String) = files[key]?.let { NoteContent.read(it.content)?.text }

        override fun list(): Map<String, String> {
            check()
            return files.mapValues { it.value.sha }
        }

        override fun read(sha: String): String = blobs.getValue(sha)
        override fun find(key: String): RemoteFile? = files[key]

        override fun write(key: String, content: String, sha: String?): String {
            check()
            if (files[key]?.sha != sha) throw RemoteChangedException()
            writes++
            return put(key, content)
        }

        override fun delete(key: String, sha: String) {
            check()
            val there = files[key] ?: return
            if (there.sha != sha) throw RemoteChangedException()
            files.remove(key)
        }
    }

    private val github = FakeGitHub()
    private val key = noteKey(Position.start())

    private class Device(val dir: File, val notes: NotesState)

    private fun device(dir: File = Files.createTempDirectory("notes").toFile(), remote: NotesRemote? = github) =
        Device(dir, NotesState(NoteStore(dir) { clock }).also { if (remote != null) it.connect(remote) })

    private fun NotesState.write(text: String, on: String = key) {
        startEditing(on, "")
        type(text)
        save()
    }

    private fun NotesState.text(on: String = key) = view(on)?.text

    @Test
    fun aNoteGoesFromOneDeviceToTheOther() {
        val phone = device().notes
        val desktop = device().notes
        phone.write("the start")
        assertNull(phone.editing)
        assertNull(phone.saving)
        assertEquals(true, phone.view(key)?.isSaved)
        assertEquals("the start", github.text(key))
        desktop.sync()
        assertEquals("the start", desktop.text())
        assertEquals(clock, desktop.synced)

        desktop.write("the start, again")
        phone.setDraft(key, true)
        later()
        phone.sync()
        assertEquals("the start, again", phone.text())
        assertEquals(2, github.writes, "nothing changed, nothing sent")
    }

    @Test
    fun aFailedSaveKeepsTheEditorAndItsText() {
        val phone = device().notes
        github.broken = true
        phone.write("text")
        assertNotNull(phone.problem)
        assertEquals("text", phone.editing?.text)
        assertNull(phone.saving)
        phone.leave()
        assertEquals(false, phone.view(key)?.isSaved)
        github.broken = false
        phone.sync()
        assertNull(github.text(key), "a sync never sends")
    }

    @Test
    fun changedElsewhereOneTextWins() {
        for (mine in listOf(true, false)) {
            github.files.clear()
            val phone = device().notes
            phone.write("first")
            github.set(key, "theirs", header = listOf("unknown: 1"))
            phone.write("mine")
            assertEquals("theirs", phone.conflict?.stored?.text)
            phone.resolve(keepMine = mine)
            assertNull(phone.conflict)
            assertNull(phone.editing)
            val winner = if (mine) "mine" else "theirs"
            assertEquals(winner, phone.text())
            assertEquals(winner, github.text(key))
            assertEquals(true, phone.view(key)?.isSaved)
            assertTrue("unknown: 1" in github.files.getValue(key).content)
        }
    }

    @Test
    fun changedByASyncWhileNotSavedOneTextWins() {
        val phone = device().notes
        phone.write("first")
        phone.startEditing(key, "")
        phone.type("mine")
        phone.leave()
        github.set(key, "theirs")
        later()
        phone.sync()
        assertEquals("mine", phone.text(), "a sync leaves it alone")
        phone.startEditing(key, "")
        phone.save()
        assertEquals("theirs", phone.conflict?.stored?.text)
        assertEquals("theirs", github.text(key))
    }

    @Test
    fun anAnswerLostIsNoConflict() {
        val phone = device().notes
        github.set(key, "text")
        phone.write("text")
        assertNull(phone.conflict)
        assertEquals(true, phone.view(key)?.isSaved)
    }

    @Test
    fun aDeletedNoteGoesToEveryTrashAndComesBack() {
        val phone = device().notes
        val desktop = device().notes
        phone.write("precious")
        desktop.sync()
        phone.delete(key)
        assertFalse(phone.has(key))
        assertNull(github.text(key))
        assertEquals(listOf("precious"), phone.deleted.map { it.text })

        desktop.sync()
        assertFalse(desktop.has(key))
        assertNull(desktop.problem)
        assertNull(desktop.syncProblem)
        desktop.restore(desktop.deleted.single())
        assertTrue(desktop.deleted.isEmpty())
        assertEquals(false, desktop.view(key)?.isSaved)
        later()
        desktop.sync()
        assertEquals("precious", desktop.text(), "not saved, so not deleted again")
        desktop.startEditing(key, "")
        desktop.save()
        assertEquals("precious", github.text(key))
    }

    @Test
    fun aTextNotSavedIsDeletedWithItsNote() {
        val phone = device()
        phone.notes.write("saved")
        phone.notes.startEditing(key, "")
        phone.notes.type("saved, and more")
        phone.notes.leave()
        github.broken = true
        phone.notes.delete(key)
        assertNotNull(phone.notes.problem)
        assertEquals("saved, and more", phone.notes.text(), "nothing is lost when it fails")
        assertTrue(phone.notes.deleted.isEmpty())

        github.broken = false
        phone.notes.delete(key)
        assertFalse(phone.notes.has(key))
        assertNull(github.text(key))
        val texts = listOf("saved, and more", "saved")
        assertEquals(texts, phone.notes.deleted.map { it.text })
        assertEquals(texts, device(phone.dir).notes.deleted.map { it.text }, "after a restart")
    }

    @Test
    fun discardGoesBackToTheSavedNote() {
        val phone = device().notes
        phone.startEditing(key, "")
        assertFalse(phone.isChanged)
        phone.choose(draft = false)
        assertFalse(phone.isChanged, "an empty page has nothing to discard")
        phone.type("saved")
        assertTrue(phone.isChanged)
        phone.save()

        phone.startEditing(key, "")
        phone.type("regretted")
        phone.leave()
        phone.startEditing(key, "")
        phone.discard()
        assertNull(phone.editing)
        assertEquals("saved", phone.text())
        assertEquals(true, phone.view(key)?.isSaved)
        assertTrue(phone.deleted.isEmpty())
        assertEquals("saved", github.text(key))
        assertEquals(1, github.writes)
    }

    @Test
    fun draftOrFairCopyIsSavedWithTheText() {
        val phone = device()
        phone.notes.write("text")
        assertEquals(true, phone.notes.view(key)?.draft)
        phone.notes.startEditing(key, "")
        phone.notes.choose(draft = false)
        assertTrue(phone.notes.isChanged)
        assertEquals(1, github.writes, "not before Save")
        phone.notes.leave()

        val again = device(phone.dir).notes
        assertEquals(false, again.view(key)?.draft, "kept, though not saved")
        assertEquals(false, again.view(key)?.isSaved)
        again.startEditing(key, "")
        again.save()
        assertEquals(true, again.view(key)?.isSaved)
        assertTrue("draft: false" in github.files.getValue(key).content)
    }

    @Test
    fun theTrashIsEmptiedAfterThirtyDays() {
        val phone = device()
        phone.notes.write("old")
        phone.notes.delete(key)
        later(29L * 24 * 60 * 60_000)
        assertEquals(1, device(phone.dir).notes.deleted.size)
        later(2L * 24 * 60 * 60_000)
        assertTrue(device(phone.dir).notes.deleted.isEmpty())
        assertTrue(NoteStore(phone.dir).deleted().isEmpty())
    }

    @Test
    fun aTextNotSavedOnANoteDeletedElsewhereMakesItAgain() {
        val phone = device().notes
        phone.write("first")
        phone.startEditing(key, "")
        phone.type("first, and more")
        phone.leave()
        github.files.clear()
        later()
        phone.sync()
        assertEquals("first, and more", phone.text())
        phone.startEditing(key, "")
        phone.save()
        assertNull(phone.conflict)
        assertEquals("first, and more", github.text(key))
    }

    @Test
    fun nothingIsRemovedWithoutTheCompleteList() {
        val phone = device().notes
        phone.write("kept")
        github.files.clear()
        github.broken = true
        later()
        phone.sync()
        assertEquals("kept", phone.text())
        assertNotNull(phone.syncProblem)
        assertNull(phone.problem, "said beside \"Last synced\", not in a dialog")
    }

    @Test
    fun anotherRepositoryDeletesNothing() {
        val dir = Files.createTempDirectory("notes").toFile()
        device(dir).notes.write("kept")
        later()
        val moved = device(dir, FakeGitHub("alice/other")).notes
        moved.sync()
        assertEquals("kept", moved.text())
        assertEquals(false, moved.view(key)?.isSaved)
        assertTrue(moved.deleted.isEmpty())
    }

    @Test
    fun aNoteWrittenBeforeGitHubIsNotSavedYet() {
        val dir = Files.createTempDirectory("notes").toFile()
        val before = device(dir, remote = null).notes
        before.write("written before")
        assertEquals(true, before.view(key)?.isSaved)
        val after = device(dir).notes
        assertEquals(false, after.view(key)?.isSaved)
        after.startEditing(key, "")
        after.save()
        assertEquals("written before", github.text(key))
        assertEquals(true, after.view(key)?.isSaved)
    }

    @Test
    fun theNoteInTheEditorIsLeftAlone() {
        val phone = device().notes
        phone.write("first")
        phone.startEditing(key, "")
        github.set(key, "theirs")
        later()
        phone.sync()
        phone.leave()
        assertEquals("first", phone.text())
        assertEquals(true, phone.view(key)?.isSaved)
        phone.sync()
        assertEquals("theirs", phone.text())
    }
}
