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

    /** By default, late enough for another look at GitHub. */
    private fun later(millis: Long = 60 * 60_000L) {
        clock += millis
    }

    private class FakeGitHub(override val repository: String = "alice/notes") : NotesRemote {
        val files = mutableMapOf<String, RemoteFile>()
        private val blobs = mutableMapOf<String, String>()
        var broken = false
        var writes = 0
        var lists = 0
        var reads = 0
        private fun check() {
            if (broken) throw GitHubException("no connection")
        }

        fun set(key: String, text: String, header: List<String> = emptyList()) =
            put(key, NoteContent(text, header).write(key))

        private fun put(key: String, content: String): String {
            val sha = "sha of $content"
            blobs[sha] = content
            files[key] = RemoteFile(content, sha)
            return sha
        }

        fun text(key: String) = files[key]?.let { NoteContent.read(it.content)?.text }

        override fun list(): Map<String, String> {
            check()
            lists++
            return files.mapValues { it.value.sha }
        }

        override fun read(sha: String): String {
            check()
            reads++
            return blobs.getValue(sha)
        }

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
        desktop.show(key)
        assertEquals("the start", desktop.text())
        assertEquals(clock, desktop.checked)

        desktop.write("the start, again")
        later()
        phone.show(key)
        assertEquals("the start, again", phone.text())
        phone.write("the start, again")
        assertEquals(2, github.writes, "nothing changed, nothing sent")
    }

    @Test
    fun gitHubIsLookedAtOnceAnHourAndOnlyTheNoteShownIsDownloaded() {
        val other = noteKey(Position.fromFen("4k3/8/8/8/8/8/4P3/4K3 w - - 0 1")!!)
        github.set(key, "one")
        github.set(other, "two")
        val phone = device()
        assertEquals(0, github.lists, "nothing before the tab is opened")
        phone.notes.show(key)
        assertEquals("one", phone.notes.text())
        assertTrue(phone.notes.has(other), "known, for its mark")
        assertNull(phone.notes.text(other), "not downloaded")
        assertEquals(1 to 1, github.lists to github.reads)

        later(59 * 60_000L)
        repeat(5) { phone.notes.show(key) }
        // The estimate outlasts the app.
        device(phone.dir).notes.show(key)
        assertEquals(1 to 1, github.lists to github.reads)
        phone.notes.show(other)
        assertEquals("two", phone.notes.text(other))
        assertEquals(1 to 2, github.lists to github.reads)

        later(60_000)
        phone.notes.show(key)
        assertEquals(2 to 2, github.lists to github.reads)
    }

    @Test
    fun ownSavesKeepTheEstimateRight() {
        val phone = device().notes
        phone.show(key)
        phone.write("mine")
        phone.show(key)
        assertEquals("mine", phone.text())
        phone.write("mine, again")
        phone.show(key)
        assertEquals("mine, again", phone.text())
        phone.delete(key)
        phone.show(key)
        assertFalse(phone.has(key))
        assertEquals(listOf("mine, again"), phone.deleted.map { it.text })
        assertEquals(1 to 0, github.lists to github.reads)
    }

    @Test
    fun aDownloadThatFailsIsSaidInTheTabAndTriedAgain() {
        github.set(key, "first")
        val phone = device().notes
        phone.show(key)
        github.set(key, "second")
        later()
        phone.show(null)
        phone.check()
        github.broken = true
        phone.show(key)
        assertEquals("first", phone.text(), "the copy stays")
        assertEquals(key to "no connection", phone.loadProblem)
        assertNull(phone.loading)
        assertNull(phone.problem, "no dialog")

        github.broken = false
        phone.show(key)
        assertNull(phone.loadProblem)
        assertEquals("second", phone.text())
    }

    @Test
    fun withoutATokenGitHubIsNotCalled() {
        github.set(key, "text")
        val phone = device().notes
        phone.connected = { false }
        phone.show(key)
        assertEquals(0, github.lists)
        assertNull(phone.checkProblem)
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
        phone.show(key)
        assertEquals("text", phone.text())
        assertNull(github.text(key), "only Save sends")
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
            assertEquals(listOf(if (mine) "theirs" else "mine"), phone.deleted.map { it.text }, "the other is not lost")
        }
    }

    /** A phone with "mine" not saved, over a note changed on GitHub. */
    private fun inConflict(): Device {
        val phone = device()
        phone.notes.write("first")
        phone.notes.startEditing(key, "")
        phone.notes.type("mine")
        phone.notes.leave()
        github.set(key, "theirs")
        later()
        assertFalse(phone.notes.inConflict(key), "not known yet")
        phone.notes.show(key)
        assertTrue(phone.notes.inConflict(key))
        assertEquals("mine", phone.notes.text())
        assertNull(phone.notes.conflict, "no dialog unasked")
        return phone
    }

    @Test
    fun aConflictIsKnownAtTheClickAndCanWait() {
        val phone = inConflict()
        phone.notes.compare(key)
        assertEquals("theirs", phone.notes.conflict?.stored?.text)
        assertEquals("mine", phone.notes.conflict?.mine)
        phone.notes.postpone()
        val again = device(phone.dir).notes
        assertTrue(again.inConflict(key), "after a restart too")
        assertEquals("mine", again.text())
        assertTrue(again.deleted.isEmpty())

        // Postponed at Save, the editor is still there.
        again.startEditing(key, "")
        again.save()
        assertEquals("theirs", again.conflict?.stored?.text)
        again.postpone()
        assertEquals("mine", again.editing?.text)
        again.leave()
        assertTrue(again.inConflict(key))

        again.compare(key)
        again.resolve(keepMine = true)
        assertFalse(again.inConflict(key))
        assertEquals("mine", github.text(key))
        assertEquals(listOf("theirs"), again.deleted.map { it.text })
    }

    @Test
    fun anAnswerThatCannotBeSentLosesNothing() {
        val phone = inConflict().notes
        phone.compare(key)
        github.broken = true
        phone.resolve(keepMine = true)
        assertNotNull(phone.problem)
        assertTrue(phone.inConflict(key))
        assertEquals("mine", phone.text())
        assertTrue(phone.deleted.isEmpty())
    }

    @Test
    fun aNoteWithAMistakeInItsMovesIsNotSaved() {
        val phone = device().notes
        phone.write("first")
        phone.startEditing(key, "")
        phone.type("then [Nf9]")
        assertEquals("not a move", phone.save()?.reason)
        assertEquals("then [Nf9]", phone.editing?.text)
        assertEquals("first", github.text(key))
        phone.leave()
        assertEquals("then [Nf9]", phone.text(), "kept, not saved")

        // Nor as a conflict's answer.
        github.set(key, "theirs")
        later()
        phone.show(key)
        phone.compare(key)
        phone.resolve(keepMine = true)
        assertNotNull(phone.problem)
        assertNull(phone.conflict)
        assertEquals("theirs", github.text(key))
        assertEquals("then [Nf9]", phone.text())
        assertTrue(phone.deleted.isEmpty())

        phone.startEditing(key, "")
        phone.type("then [Nf3]")
        assertNull(phone.save())
        phone.resolve(keepMine = true)
        assertEquals("then [Nf3]", github.text(key))
    }

    @Test
    fun equalTextsAndANoteGoneAreNoConflict() {
        val same = inConflict().notes
        github.set(key, "mine")
        same.compare(key)
        assertNull(same.conflict)
        assertEquals(true, same.view(key)?.isSaved)
        assertTrue(same.deleted.isEmpty())

        github.files.clear()
        val gone = inConflict().notes
        github.files.clear()
        gone.compare(key)
        assertNull(gone.conflict)
        assertFalse(gone.inConflict(key))
        assertEquals("mine", gone.text())
        gone.startEditing(key, "")
        gone.save()
        assertEquals("mine", github.text(key))
    }

    @Test
    fun aRestoredNoteWhereGitHubHasOneIsAConflict() {
        val phone = device().notes
        phone.write("old")
        phone.delete(key)
        phone.restore(phone.deleted.single())
        github.set(key, "theirs")
        later()
        phone.show(key)
        assertTrue(phone.inConflict(key))
        phone.compare(key)
        phone.resolve(keepMine = false)
        assertEquals("theirs", phone.text())
        assertEquals(true, phone.view(key)?.isSaved)
        assertEquals(listOf("old"), phone.deleted.map { it.text })
    }

    @Test
    fun deletingANoteChangedElsewhereAsksToo() {
        for (delete in listOf(true, false)) {
            github.files.clear()
            val phone = inConflict().notes
            phone.delete(key)
            assertEquals("theirs", phone.conflict?.stored?.text)
            phone.resolve(keepMine = delete)
            assertEquals(if (delete) null else "theirs", phone.text())
            assertEquals(if (delete) null else "theirs", github.text(key))
            assertEquals(if (delete) listOf("mine", "theirs") else listOf("mine"), phone.deleted.map { it.text })
        }
    }

    @Test
    fun changedElsewhereWhileNotSavedOneTextWins() {
        val phone = device().notes
        phone.write("first")
        phone.startEditing(key, "")
        phone.type("mine")
        phone.leave()
        github.set(key, "theirs")
        later()
        phone.show(key)
        assertEquals("mine", phone.text(), "never touched")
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
        desktop.show(key)
        phone.delete(key)
        assertFalse(phone.has(key))
        assertNull(github.text(key))
        assertEquals(listOf("precious"), phone.deleted.map { it.text })

        later()
        desktop.show(key)
        assertFalse(desktop.has(key))
        assertNull(desktop.problem)
        assertNull(desktop.checkProblem)
        desktop.restore(desktop.deleted.single())
        assertTrue(desktop.deleted.isEmpty())
        assertEquals(false, desktop.view(key)?.isSaved)
        later()
        desktop.show(key)
        assertEquals("precious", desktop.text(),"not saved, so not deleted again")
        desktop.startEditing(key, "")
        desktop.save()
        assertEquals("precious", github.text(key))
    }

    @Test
    fun restoringNeverTouchesANoteWrittenSince() {
        val phone = device().notes
        phone.write("old")
        phone.delete(key)
        later()
        phone.write("new")
        val old = phone.deleted.single()
        assertFalse(phone.restore(old))
        assertNotNull(phone.problem)
        phone.problem = null
        assertEquals("new", phone.text())
        assertEquals(true, phone.view(key)?.isSaved)
        assertEquals(listOf(old), phone.deleted)

        // The other deleted first: both are in the trash, and one comes back.
        later()
        phone.delete(key)
        assertEquals(listOf("new", "old"), phone.deleted.map { it.text })
        assertTrue(phone.restore(old))
        assertNull(phone.problem)
        assertEquals("old", phone.text())
        assertEquals(listOf("new"), phone.deleted.map { it.text })

        // Nor a note not saved yet.
        phone.restore(phone.deleted.single())
        assertNotNull(phone.problem)
        assertEquals("old", phone.text())
        assertEquals(listOf("new"), phone.deleted.map { it.text })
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
    fun theOldDraftFieldGoesAtTheNextSave() {
        github.set(key, "text", header = listOf("draft: true", "unknown: 1"))
        val phone = device().notes
        // The same text there: taken as it is, nothing written.
        phone.write("text")
        assertNull(phone.conflict)
        assertEquals(true, phone.view(key)?.isSaved)
        assertEquals(0, github.writes)

        phone.write("text, changed")
        assertEquals(
            "---\nfen: rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq -\nunknown: 1\n---\n\ntext, changed\n",
            github.files.getValue(key).content,
        )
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
        phone.show(key)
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
        phone.show(key)
        val looked = phone.checked
        github.files.clear()
        github.broken = true
        later()
        phone.show(key)
        assertEquals("kept", phone.text())
        assertTrue(phone.deleted.isEmpty())
        assertEquals(looked, phone.checked, "the old estimate stays")
        assertNotNull(phone.checkProblem)
        assertNull(phone.problem, "said in Settings, not in a dialog")

        // Tried again, though not within a minute.
        github.broken = false
        phone.show(key)
        assertEquals("kept", phone.text())
        later(60_000)
        phone.show(key)
        assertNull(phone.text())
        assertNull(phone.checkProblem)
    }

    @Test
    fun anotherRepositoryDeletesNothing() {
        val dir = Files.createTempDirectory("notes").toFile()
        device(dir).notes.write("kept")
        later()
        val moved = device(dir, FakeGitHub("alice/other")).notes
        moved.show(key)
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
        phone.show(key)
        phone.leave()
        assertEquals("first", phone.text())
        assertEquals(true, phone.view(key)?.isSaved)
        phone.show(key)
        assertEquals("theirs", phone.text())
    }
}
