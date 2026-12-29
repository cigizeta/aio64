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
import io.github.cigizeta.aio64.notes.RemoteFile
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
 * This is no file synchronizer (developer, 2026-12-29): GitHub is called for
 * the one note being saved or shown, and, while the Notes tab is used, once an
 * hour for the list of the notes' names and SHAs. From that estimate the app
 * knows which notes are out of date, without downloading any.
 *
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

    /** Whether there is a token for [remote]; set by [GitHubState]. */
    var connected: () -> Boolean = { true }

    /** What GitHub has, as far as this device knows; null without a
     * repository. */
    private var record by mutableStateOf<SyncRecord?>(null)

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

    /** The list is being read from GitHub. */
    var checking by mutableStateOf(false)
        private set

    /** Why the last look at GitHub failed; null when it did not. Shown in
     * Settings, never as a dialog: a look interrupts nobody (developer,
     * 2026-12-26). */
    var checkProblem by mutableStateOf<String?>(null)
        private set

    /** When GitHub was last looked at, epoch milliseconds, or null. */
    val checked: Long? get() = record?.synced

    /** The key of the note being downloaded, or null. */
    var loading by mutableStateOf<String?>(null)
        private set

    /** The key of the note whose download failed, and why; or null. */
    var loadProblem by mutableStateOf<Pair<String, String>?>(null)
        private set

    private val oneAtATime = Mutex()

    /** The notes just written, and when: for a moment GitHub's list may
     * still be the one before the write. */
    private val sent = mutableMapOf<String, Long>()

    private var lookTried = 0L

    /** The key of the note in the Notes tab, or null. */
    private var shown: String? = null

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

    /** The dialog's question: [mine], not saved, or [stored], the note as it
     * is now where the notes are saved. */
    class Conflict(val key: String, val mine: String, val draft: Boolean, val stored: Note?)

    /** A note as it is shown: its text not saved yet, if there is one
     * ([isSaved] false), or else the note saved. */
    data class View(val key: String, val text: String, val draft: Boolean, val isSaved: Boolean, val changed: Long)

    val isEmpty: Boolean get() = saved.isEmpty() && unsaved.isEmpty() && record?.files.isNullOrEmpty()

    /** Whether [key]'s position has a note, saved or not, here or, as far as
     * is known, on GitHub alone; one gone from there does not count. */
    fun has(key: String): Boolean {
        if (key in unsaved) return true
        val files = record?.files ?: return key in saved
        return key in files || saved[key]?.let { it.sha == null } == true
    }

    /** [key]'s note, or null without one. */
    fun view(key: String): View? {
        val note = saved[key]
        unsaved[key]?.let { return View(key, it.text, it.draft ?: note?.draft ?: true, isSaved = false, it.changed) }
        // With a repository, one written before there was one, or restored
        // from the trash, is still to be saved there.
        return note?.let { View(key, it.text, it.draft, isSaved = remote == null || it.sha != null, it.changed) }
    }

    /** Whether [key] has a text not saved, begun from another version of the
     * note than the one GitHub has, as far as is known. Not when the note is
     * gone from there: Save makes it again. */
    fun inConflict(key: String): Boolean {
        val there = record?.files?.get(key) ?: return false
        val note = saved[key]
        val text = unsaved[key] ?: return note != null && note.sha == null
        return there != note?.sha || text.base != note?.version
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
        if (saving != null || editing != null || (key !in saved && key !in unsaved)) return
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
     * [text] is blank. [over]: GitHub's note that a conflict's answer
     * replaces, which goes to the trash; null when there was none. */
    private fun save(key: String, text: String, draft: Boolean, base: Long, trashed: String = "", over: Note? = null) {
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
                attempt(key, text, draft) { oneAtATime.withLock { send(remote, key, text, draft, base, trashed, over) } }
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
            // From GitHub, the copy here stays the version the text began from
            // until the user has chosen.
            if (remote == null) saved = if (e.stored == null) saved - key else saved + (key to e.stored)
            conflict = Conflict(key, text, draft, e.stored)
        } catch (e: Exception) {
            val what = if (noteText(text).isEmpty()) "deleted" else "saved"
            problem = "The note could not be $what. ${e.message}"
        }
    }

    private suspend fun send(
        remote: NotesRemote,
        key: String,
        text: String,
        draft: Boolean,
        base: Long,
        trashed: String,
        over: Note?,
    ) {
        val before = over ?: saved[key]
        // Changed since the editing began.
        if (over == null && before != null && before.version != base) throw StaleNoteException(before)
        val clean = noteText(text)
        if (clean.isEmpty()) {
            if (before?.sha != null) {
                write(remote, key, before.sha, file = null)
                sent[key] = store.now()
                estimate(key, null)
            }
            bury(key, trashed, before)
            store.remove(key)
            saved = saved - key
        } else if (before?.sha == null || before.text != clean || before.draft != draft) {
            val content = NoteContent(clean, draft, before?.header.orEmpty())
            val sha = try {
                write(remote, key, before?.sha, content.write())!!
            } catch (e: StaleNoteException) {
                // The same text there: only draft or fair copy differs, which
                // was just chosen here. Nothing to ask.
                val there = e.stored
                if (there == null || there.text != clean || over?.sha == there.sha) throw e
                return send(remote, key, text, draft, base, trashed, there)
            }
            sent[key] = store.now()
            stored(key, content, sha)
            if (over != null && over.text != clean) bury(key, "", over)
        } else if (over?.sha != null) {
            // Already there as it is wanted.
            stored(key, NoteContent(over.text, over.draft, over.header), over.sha)
        }
        store.drop(key)
        finished(key)
    }

    /**
     * Writes [file] on GitHub in place of [replaced], or deletes it when
     * [file] is null; returns the new SHA. If the note there is another one,
     * the write is refused with it, and nothing changes here: one of the two
     * texts has to be chosen. Deleted there meanwhile, it is made again without asking.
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
                        val note = noteThere(key, there)
                        estimate(key, there.sha)
                        throw StaleNoteException(note)
                    }
                }
            }
        }
        throw GitHubException("GitHub refused it: try again.")
    }

    /** [file] as a note, not kept here yet. */
    private fun noteThere(key: String, file: RemoteFile): Note {
        val content = NoteContent.read(file.content)
            ?: throw GitHubException("The file on GitHub is not a note: it has no header.")
        return Note(key, content.text, content.draft, content.header, version = 0, changed = store.now(), sha = file.sha)
    }

    /** The note is now as GitHub has it. The version is the time, so that no
     * text begun from an earlier note, even one deleted since, matches it. */
    private fun stored(key: String, content: NoteContent, sha: String): Note {
        val now = store.now()
        val version = maxOf(now, (saved[key]?.version ?: 0) + 1)
        val note = Note(key, content.text, content.draft, content.header, version, now, sha)
        store.put(note)
        saved = saved + (key to note)
        estimate(key, sha)
        return note
    }

    /** GitHub is now known to have [key]'s note as [sha] (null: not to have
     * it). */
    private fun estimate(key: String, sha: String?) {
        val old = record ?: return
        // Never looked: the first look will tell.
        val files = old.files ?: return
        if (files[key] == sha) return
        val new = old.copy(files = if (sha == null) files - key else files + (key to sha))
        record = new
        // The note itself is safe by now: a failure here must not say that it
        // is not.
        runCatching { store.keepSyncRecord(new) }
    }

    /** Nothing of [key]'s is left to save. */
    private fun finished(key: String) {
        unsaved = unsaved - key
        if (editing?.key == key) editing = null
    }

    /** The tab's Compare, on a note [inConflict]: asks GitHub for its note as
     * it is now, then opens the dialog. Equal texts need no question. */
    fun compare(key: String) {
        val remote = remote ?: return
        if (saving != null || loading != null || editing != null || !inConflict(key)) return
        scope.launch {
            oneAtATime.withLock {
                loading = key
                loadProblem = null
                try {
                    val file = withContext(io) { remote.find(key) }
                    // Meanwhile the text may have been taken up again.
                    if (editing?.key == key) return@withLock
                    val mine = view(key) ?: return@withLock
                    if (file == null) {
                        // Gone meanwhile: no conflict any more.
                        estimate(key, null)
                        return@withLock
                    }
                    val there = noteThere(key, file)
                    estimate(key, file.sha)
                    if (there.text != noteText(mine.text)) {
                        conflict = Conflict(key, mine.text, mine.draft, there)
                        return@withLock
                    }
                    val note = stored(key, NoteContent(there.text, there.draft, there.header), file.sha)
                    if (mine.draft == there.draft) {
                        store.drop(key)
                        finished(key)
                    } else {
                        // The choice made here is still to be saved.
                        unsaved = unsaved + (key to store.keep(key, there.text, note.version, mine.draft))
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    loadProblem = key to e.message.orEmpty()
                } finally {
                    loading = null
                }
            }
        }
    }

    /** Leaves [conflict] for later: both texts stay as they are. */
    fun postpone() {
        if (saving == null) conflict = null
    }

    /** Resolves [conflict]: one text wins, the other goes to the trash
     * (developer, 2026-12-29: the app never throws a text away). */
    fun resolve(keepMine: Boolean) {
        val c = conflict ?: return
        if (saving != null) return
        conflict = null
        val key = c.key
        val text = unsaved[key]?.text.orEmpty()
        if (keepMine) return save(key, c.mine, c.draft, c.stored?.version ?: 0, trashed = text, over = c.stored)
        try {
            val theirs = c.stored
            // An old copy of what GitHub had is no text of its own.
            val old = saved[key]
            val lost = listOf(c.mine, text, old?.takeIf { it.sha == null }?.text.orEmpty())
                .filter { noteText(it) != theirs?.text && (old?.sha == null || noteText(it) != old.text) }
            bury(key, lost, c.draft, old?.header.orEmpty())
            if (theirs?.sha != null) stored(key, NoteContent(theirs.text, theirs.draft, theirs.header), theirs.sha)
            store.drop(key)
            finished(key)
        } catch (e: Exception) {
            problem = "The stored note could not be taken: ${e.message}"
        }
    }

    // --- The trash (developer, 2026-12-26: as a photo deleted on Google Drive) ---

    /** Puts in the trash [text], not saved, and [note]: those there are, and
     * once if they are the same. */
    private fun bury(key: String, text: String, note: Note?): Unit =
        bury(key, listOf(text, note?.text.orEmpty()), note?.draft ?: true, note?.header.orEmpty())

    private fun bury(key: String, texts: List<String>, draft: Boolean, header: List<String>) {
        val now = store.now()
        texts.map(::noteText).filter { it.isNotEmpty() }.distinct().forEachIndexed { i, kept ->
            // A millisecond apart: the time tells them apart in the trash.
            val gone = DeletedNote(key, kept, draft, header, now - i)
            store.bury(gone)
            deleted = (deleted + gone).sortedByDescending { it.deleted }
        }
    }

    /** Brings [gone] back, not saved: Save puts it on GitHub again. Refused
     * when the position has a note, saved or not: one of the two texts would
     * be lost, while deleting the other first puts it in the trash
     * (developer, 2026-12-29). Returns whether it is back. */
    fun restore(gone: DeletedNote): Boolean {
        val key = gone.key
        if (key in saved || key in unsaved || editing?.key == key || saving == key) {
            problem = "This position already has a note. To restore this one, delete the other first: it goes to the trash."
            return false
        }
        try {
            val now = store.now()
            val note = Note(key, gone.text, gone.draft, gone.header, version = now, changed = now)
            store.put(note)
            saved = saved + (key to note)
            store.unbury(gone)
            deleted = deleted - gone
            return true
        } catch (e: Exception) {
            problem = "The note could not be restored: ${e.message}"
            return false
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
    val busy: Boolean get() = saving != null || checking || loading != null

    /** From now on the notes are saved in [remote], or here alone if null.
     * Those of another repository were not deleted from this one: they become
     * notes not saved yet. */
    fun connect(remote: NotesRemote?) {
        if (busy) return
        try {
            var record: SyncRecord? = null
            if (remote != null) {
                record = store.syncRecord()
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
            }
            this.record = record
            lookTried = 0
            checkProblem = null
            loadProblem = null
            this.remote = remote
        } catch (e: Exception) {
            problem = "The notes could not be prepared for GitHub: ${e.message}"
        }
    }

    /** The Notes tab shows [key]'s note (null: it is closed). Looks at GitHub
     * if the last look is an hour old, then brings this one note up to date,
     * if it is not. */
    fun show(key: String?) {
        shown = key
        val remote = remote ?: return
        if (key == null) return
        if (!connected()) {
            if (key !in saved && has(key) && key !in unsaved) loadProblem = key to "Connect to GitHub in Settings."
            return
        }
        scope.launch {
            oneAtATime.withLock {
                if (this@NotesState.remote !== remote) return@withLock
                if (isLookDue()) look(remote)
                // The board may have moved on meanwhile.
                if (shown == key) refresh(remote, key)
            }
        }
    }

    /** Looks at GitHub now: a token or a repository was just given, and this
     * tells whether they work. */
    fun check() {
        val remote = remote ?: return
        scope.launch { oneAtATime.withLock { if (this@NotesState.remote === remote) look(remote) } }
    }

    /** An hour after the last look (developer, 2026-12-29); after a failed
     * one, a minute. */
    private fun isLookDue(): Boolean {
        val now = store.now()
        val last = record?.takeIf { it.files != null }?.synced
        return (last == null || now - last >= LOOK_MILLIS) && now - lookTried >= PAUSE_MILLIS
    }

    /** Reads the list of the notes on GitHub, no text. If it fails, the old
     * one stays. */
    private suspend fun look(remote: NotesRemote) {
        checking = true
        lookTried = store.now()
        try {
            val listed = withContext(io) { remote.list() }.toMutableMap()
            val now = store.now()
            sent.filterValues { now - it < PAUSE_MILLIS }.keys.forEach { key ->
                val sha = saved[key]?.sha
                if (sha == null) listed.remove(key) else listed[key] = sha
            }
            val new = SyncRecord(remote.repository, now, listed)
            store.keepSyncRecord(new)
            record = new
            checkProblem = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            checkProblem = e.message ?: "GitHub could not be checked."
        } finally {
            checking = false
        }
        emptyTrash()
    }

    /** Makes [key]'s note as the last look says it is on GitHub: downloads it
     * if new or changed there, moves it to the trash if gone. Never touches a
     * text not saved, nor a note that was never there. */
    private suspend fun refresh(remote: NotesRemote, key: String) {
        if (loadProblem?.first == key) loadProblem = null
        val files = record?.files ?: return
        fun isMine() = key in unsaved || editing?.key == key || saved[key]?.let { it.sha == null } == true
        if (isMine()) return
        val here = saved[key]
        val sha = files[key]
        if (sha == here?.sha) return
        try {
            if (sha == null) {
                bury(key, "", here)
                store.remove(key)
                saved = saved - key
                return
            }
            loading = key
            val content = NoteContent.read(withContext(io) { remote.read(sha) })
                ?: throw GitHubException("The file on GitHub is not a note: it has no header.")
            if (!isMine()) stored(key, content, sha)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            loadProblem = key to e.message.orEmpty()
        } finally {
            loading = null
        }
    }

    private companion object {
        const val TRASH_MILLIS = 30L * 24 * 60 * 60_000
        const val LOOK_MILLIS = 60 * 60_000L
        const val PAUSE_MILLIS = 60_000L
    }
}
