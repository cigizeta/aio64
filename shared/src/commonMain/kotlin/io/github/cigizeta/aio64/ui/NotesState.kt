package io.github.cigizeta.aio64.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.cigizeta.aio64.notes.DeletedNote
import io.github.cigizeta.aio64.notes.GitHubException
import io.github.cigizeta.aio64.notes.Note
import io.github.cigizeta.aio64.notes.NoteContent
import io.github.cigizeta.aio64.notes.Notes
import io.github.cigizeta.aio64.notes.NotesRemote
import io.github.cigizeta.aio64.notes.RemoteChangedException
import io.github.cigizeta.aio64.notes.StaleNoteException
import io.github.cigizeta.aio64.notes.SyncRecord
import io.github.cigizeta.aio64.notes.noteText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The user's notes, one per position, and the editing of one. Only [save]
 * saves; the editor left any other way (the back arrow, Android's Back, the
 * keyboard hidden, a move, another tab, the app out of sight or killed), the
 * text stays on the device as it was left, not saved, with no question asked
 * (developer, 2026-12-26).
 *
 * With a GitHub repository ([connect]), a note is saved when it is there.
 * Everything runs on [scope]'s thread, the UI's, but the calls to GitHub,
 * which run on [io], one at a time.
 */
class NotesState(
    private val store: Notes,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.Unconfined),
    private val io: CoroutineDispatcher = Dispatchers.Unconfined,
) {
    private var saved by mutableStateOf(store.saved().associateBy { it.key })
    private var unsaved by mutableStateOf(store.unsaved().associateBy { it.key })

    /** The trash, the last deleted first. */
    var deleted by mutableStateOf(store.deleted().sortedByDescending { it.deleted })
        private set

    /** The repository the notes are saved in; null: this device alone. */
    private var remote by mutableStateOf<NotesRemote?>(null)

    val hasRepository: Boolean get() = remote != null

    /** The note being edited, or null. */
    var editing by mutableStateOf<Session?>(null)
        private set

    /** The key of the note being sent to GitHub, or null. */
    var saving by mutableStateOf<String?>(null)
        private set

    /** A save refused because the note changed meanwhile, until resolved. */
    var conflict by mutableStateOf<Conflict?>(null)
        private set

    /** A note that could not be saved or kept, to show once; null otherwise. */
    var problem by mutableStateOf<String?>(null)

    var syncing by mutableStateOf(false)
        private set

    /** Why the last sync failed; null when it did not. Shown where "Last
     * synced" is, never as a dialog: a sync interrupts nobody (developer,
     * 2026-12-26). */
    var syncProblem by mutableStateOf<String?>(null)
        private set

    /** When the last sync ended well, epoch milliseconds, or null. */
    var synced by mutableStateOf<Long?>(null)
        private set

    private val oneAtATime = Mutex()

    /** The notes just written, and when: a sync leaves them alone for a
     * moment, as GitHub's list may still be the one before the write. */
    private val sent = mutableMapOf<String, Long>()

    private var syncTried = 0L

    init {
        emptyTrash()
    }

    /** An editing of [key]'s note, begun from its version [base]; [title]
     * says which position it is on. */
    class Session(val key: String, val base: Long, val title: String, text: String, draft: Boolean) {
        var text by mutableStateOf(text)
            internal set
        var draft by mutableStateOf(draft)
            internal set
    }

    /** [mine] was refused: the note is now [stored] (null: deleted). */
    class Conflict(val key: String, val mine: String, val draft: Boolean, val stored: Note?)

    /** A note as it is shown: its text not saved yet, if there is one
     * ([isSaved] false), or else the note saved. */
    data class View(val key: String, val text: String, val draft: Boolean, val isSaved: Boolean, val changed: Long)

    val isEmpty: Boolean get() = saved.isEmpty() && unsaved.isEmpty()

    /** Whether [key]'s position has a note, saved or not. */
    fun has(key: String): Boolean = key in saved || key in unsaved

    /** [key]'s note, or null without one. */
    fun view(key: String): View? {
        val note = saved[key]
        unsaved[key]?.let { return View(key, it.text, it.draft ?: note?.draft ?: true, isSaved = false, it.changed) }
        // With a repository, one written before there was one, or restored
        // from the trash, is still to be saved there.
        return note?.let { View(key, it.text, it.draft, isSaved = remote == null || it.sha != null, it.changed) }
    }

    /** Every note, the last changed first. */
    fun all(): List<View> = (saved.keys + unsaved.keys).mapNotNull(::view).sortedByDescending { it.changed }

    /** Starts editing [key]'s note, going on from a text not saved yet; an
     * empty page when there is no note. Not while the same note is being
     * sent: the text would start from a version about to go. */
    fun startEditing(key: String, title: String) {
        if (editing != null || saving == key) return
        val base = unsaved[key]?.base ?: saved[key]?.version ?: 0
        val shown = view(key)
        editing = Session(key, base, title, shown?.text.orEmpty(), shown?.draft ?: true)
    }

    fun type(text: String) {
        editing?.text = text
    }

    /** The editor's choice between draft and fair copy: saved with the text,
     * by [save]. */
    fun choose(draft: Boolean) {
        if (saving == null) editing?.draft = draft
    }

    /** Whether the editor holds anything the saved note does not: a text, or
     * the choice between draft and fair copy (of an empty page, it is
     * nothing). */
    val isChanged: Boolean
        get() {
            val session = editing ?: return false
            val note = saved[session.key]
            return noteText(session.text) != note?.text.orEmpty() || (note != null && session.draft != note.draft)
        }

    /** Whether the note in the editor was never saved: discarded, there is
     * none. */
    val isNew: Boolean get() = editing?.let { it.key !in saved } == true

    /** Leaves the editor without what was typed, now or before: the note is
     * again as it was last saved (developer, 2026-12-26). */
    fun discard() {
        val key = editing?.key ?: return
        if (saving != null) return
        try {
            store.drop(key)
            finished(key)
        } catch (e: Exception) {
            problem = "The changes could not be discarded: ${e.message}"
        }
    }

    /** Keeps what is typed; called a second after the last keystroke. */
    fun keep() {
        val session = editing ?: return
        val key = session.key
        val text = session.text
        try {
            if (!isChanged) {
                // As the note is, or still an empty page: nothing to save.
                if (key in unsaved) {
                    unsaved = unsaved - key
                    store.drop(key)
                }
            } else if (unsaved[key]?.text != text || unsaved[key]?.draft != session.draft) {
                unsaved = unsaved + (key to store.keep(key, text, session.base, session.draft))
            }
        } catch (e: Exception) {
            problem = "The text could not be kept on this device: ${e.message}"
        }
    }

    /** Leaves the editor without saving: the text is kept. If it cannot be,
     * the editor stays open, the only place that still has it. */
    fun leave() {
        val before = problem
        problem = null
        keep()
        if (problem == null) {
            editing = null
            problem = before
        }
    }

    /** Saves the text and closes the editor; an emptied note is deleted. If
     * it fails, the editor stays, with its text. */
    fun save() {
        val session = editing ?: return
        if (saving != null) return
        keep()
        save(session.key, session.text, session.draft, session.base)
    }

    /** Deletes [key]'s note as it is shown, a text not saved yet included:
     * both go to the trash. If it fails, both stay. */
    fun delete(key: String) {
        if (saving != null || editing != null || !has(key)) return
        val text = unsaved[key]
        val note = saved[key]
        save(key, "", note?.draft ?: true, text?.base ?: note?.version ?: 0, trashed = text?.text.orEmpty())
    }

    /** Makes the note a draft or a fair copy: saved at once, being as deliberate as a tap on Save.
     * Not for a text not saved yet, which it would leave behind. */
    fun setDraft(key: String, draft: Boolean) {
        val note = saved[key] ?: return
        if (key !in unsaved && saving == null) save(key, note.text, draft, note.version)
    }

    /** [trashed]: a text not saved that goes to the trash with the note, when
     * [text] is blank. */
    private fun save(key: String, text: String, draft: Boolean, base: Long, trashed: String = "") {
        val remote = remote
        if (remote == null) {
            attempt(key, text, draft) {
                val before = saved[key]
                if (noteText(text).isEmpty() && (before == null || before.version == base)) bury(key, trashed, before)
                val note = store.save(key, text, draft, base)
                saved = if (note == null) saved - key else saved + (key to note)
                finished(key)
            }
            return
        }
        saving = key
        scope.launch {
            try {
                attempt(key, text, draft) { oneAtATime.withLock { send(remote, key, text, draft, base, trashed) } }
            } finally {
                saving = null
            }
        }
    }

    private inline fun attempt(key: String, text: String, draft: Boolean, action: () -> Unit) {
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (e: StaleNoteException) {
            saved = if (e.stored == null) saved - key else saved + (key to e.stored)
            conflict = Conflict(key, text, draft, e.stored)
        } catch (e: Exception) {
            val what = if (noteText(text).isEmpty()) "deleted" else "saved"
            problem = "The note could not be $what. ${e.message}"
        }
    }

    private suspend fun send(remote: NotesRemote, key: String, text: String, draft: Boolean, base: Long, trashed: String) {
        val before = saved[key]
        // Changed by a sync since the editing began.
        if (before != null && before.version != base) throw StaleNoteException(before)
        val clean = noteText(text)
        if (clean.isEmpty()) {
            if (before?.sha != null) {
                write(remote, key, before.sha, file = null)
                sent[key] = store.now()
            }
            bury(key, trashed, before)
            store.remove(key)
            saved = saved - key
        } else if (before?.sha == null || before.text != clean || before.draft != draft) {
            val content = NoteContent(clean, draft, before?.header.orEmpty())
            val sha = write(remote, key, before?.sha, content.write())!!
            sent[key] = store.now()
            stored(key, content, sha)
        }
        store.drop(key)
        finished(key)
    }

    /**
     * Writes [file] on GitHub in place of [replaced], or deletes it when
     * [file] is null; returns the new SHA. If the note there is another one,
     * it is taken here, and the write refused: one of the two texts has to be
     * chosen. Deleted there meanwhile, it is made again without asking.
     */
    private suspend fun write(remote: NotesRemote, key: String, replaced: String?, file: String?): String? {
        var sha = replaced
        for (attempt in 1..3) {
            try {
                return withContext(io) {
                    if (file != null) {
                        remote.write(key, file, sha)
                    } else {
                        sha?.let { remote.delete(key, it) }
                        null
                    }
                }
            } catch (_: RemoteChangedException) {
                val there = withContext(io) { remote.find(key) }
                when {
                    there == null -> {
                        if (file == null) return null
                        sha = null
                    }
                    // Another note's write came in between: once more.
                    there.sha == sha -> {}
                    // Ours: it arrived, only the answer did not.
                    there.content == file -> return there.sha
                    else -> {
                        val content = NoteContent.read(there.content)
                            ?: throw GitHubException("The file on GitHub is not a note: it has no header.")
                        throw StaleNoteException(stored(key, content, there.sha))
                    }
                }
            }
        }
        throw GitHubException("GitHub refused it: try again.")
    }

    /** The note is now as GitHub has it. The version is the time, so that no
     * text begun from an earlier note, even one deleted since, matches it. */
    private fun stored(key: String, content: NoteContent, sha: String): Note {
        val now = store.now()
        val version = maxOf(now, (saved[key]?.version ?: 0) + 1)
        val note = Note(key, content.text, content.draft, content.header, version, now, sha)
        store.put(note)
        saved = saved + (key to note)
        return note
    }

    /** Nothing of [key]'s is left to save. */
    private fun finished(key: String) {
        unsaved = unsaved - key
        if (editing?.key == key) editing = null
    }

    /** Resolves [conflict]: one text wins, the other is gone. */
    fun resolve(keepMine: Boolean) {
        val c = conflict ?: return
        if (saving != null) return
        conflict = null
        if (keepMine) return save(c.key, c.mine, c.draft, c.stored?.version ?: 0)
        try {
            store.drop(c.key)
            finished(c.key)
        } catch (e: Exception) {
            problem = "The text not saved could not be dropped: ${e.message}"
        }
    }

    // --- The trash (developer, 2026-12-26: as a photo deleted on Google Drive) ---

    /** Puts in the trash [text], not saved, and [note]: those there are, and
     * once if they are the same. */
    private fun bury(key: String, text: String, note: Note?) {
        val now = store.now()
        listOf(noteText(text), note?.text.orEmpty()).filter { it.isNotEmpty() }.distinct().forEachIndexed { i, kept ->
            // A millisecond apart: the time tells them apart in the trash.
            val gone = DeletedNote(key, kept, note?.draft ?: true, note?.header.orEmpty(), now - i)
            store.bury(gone)
            deleted = (deleted + gone).sortedByDescending { it.deleted }
        }
    }

    /** Brings [gone] back, not saved: Save puts it on GitHub again. Over a
     * note written since, it is a text not saved. */
    fun restore(gone: DeletedNote) {
        val key = gone.key
        if (key in unsaved || editing?.key == key || saving == key) {
            problem = "This position has a text not saved: save or delete it first."
            return
        }
        try {
            val now = store.now()
            val current = saved[key]
            if (current == null) {
                val note = Note(key, gone.text, gone.draft, gone.header, version = now, changed = now)
                store.put(note)
                saved = saved + (key to note)
            } else if (current.text != gone.text) {
                unsaved = unsaved + (key to store.keep(key, gone.text, current.version, gone.draft))
            }
            store.unbury(gone)
            deleted = deleted - gone
        } catch (e: Exception) {
            problem = "The note could not be restored: ${e.message}"
        }
    }

    /** Removes for good what was deleted 30 days ago, without a word. */
    private fun emptyTrash() {
        val limit = store.now() - TRASH_MILLIS
        val (old, rest) = deleted.partition { it.deleted < limit }
        if (old.isEmpty()) return
        deleted = rest
        // One that stays is tried again at the next start.
        old.forEach { runCatching { store.unbury(it) } }
    }

    // --- GitHub ---

    /** A note is on its way to or from GitHub: the repository cannot change. */
    val busy: Boolean get() = saving != null || syncing

    /** From now on the notes are saved in [remote], or here alone if null.
     * Those of another repository were not deleted from this one: they become
     * notes not saved yet. */
    fun connect(remote: NotesRemote?) {
        if (busy) return
        try {
            if (remote != null) {
                var record = store.syncRecord()
                if (record == null || !record.repository.equals(remote.repository, ignoreCase = true)) {
                    saved.values.filter { it.sha != null }.forEach {
                        val here = it.copy(sha = null)
                        store.put(here)
                        saved = saved + (it.key to here)
                    }
                    sent.clear()
                    record = SyncRecord(remote.repository)
                    store.keepSyncRecord(record)
                }
                synced = record.synced
            }
            syncProblem = null
            this.remote = remote
        } catch (e: Exception) {
            problem = "The notes could not be prepared for GitHub: ${e.message}"
        }
    }

    /** Brings in what changed on GitHub. Never sends a text not saved. */
    fun sync() {
        val remote = remote ?: return
        if (syncing) return
        syncing = true
        syncTried = store.now()
        scope.launch {
            try {
                oneAtATime.withLock { bringIn(remote) }
                syncProblem = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                syncProblem = e.message ?: "The notes could not be synced."
            } finally {
                syncing = false
            }
        }
    }

    /** [sync], unless there was one a moment ago: at the start, and at each
     * return to the app. */
    fun syncIfDue() {
        if (store.now() - syncTried >= PAUSE_MILLIS) sync()
    }

    private suspend fun bringIn(remote: NotesRemote) {
        val listed = withContext(io) { remote.list() }
        // Nor the note in the editor: the next sync brings it, or its save
        // finds out.
        fun leftAlone(key: String) =
            editing?.key == key || sent[key]?.let { store.now() - it < PAUSE_MILLIS } == true
        for ((key, sha) in listed) {
            if (saved[key]?.sha == sha || leftAlone(key)) continue
            // Without a header it is no note, and is left alone.
            val content = NoteContent.read(withContext(io) { remote.read(sha) }) ?: continue
            if (leftAlone(key)) continue
            val here = saved[key]
            // Never saved there: as untouchable as a text not saved.
            if (here != null && here.sha == null && here.text != content.text) continue
            stored(key, content, sha)
        }
        saved.values.filter { it.sha != null && it.key !in listed && !leftAlone(it.key) }.forEach {
            bury(it.key, "", it)
            store.remove(it.key)
            saved = saved - it.key
        }
        emptyTrash()
        val now = store.now()
        store.keepSyncRecord(SyncRecord(remote.repository, now))
        synced = now
    }

    private companion object {
        const val TRASH_MILLIS = 30L * 24 * 60 * 60_000
        const val PAUSE_MILLIS = 60_000L
    }
}
