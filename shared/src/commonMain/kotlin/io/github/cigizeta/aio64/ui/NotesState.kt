package io.github.cigizeta.aio64.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.cigizeta.aio64.notes.Note
import io.github.cigizeta.aio64.notes.Notes
import io.github.cigizeta.aio64.notes.StaleNoteException
import io.github.cigizeta.aio64.notes.noteText

/**
 * The user's notes, one per position, and the editing of one. Only [save]
 * saves; the editor left any other way (the back arrow, Android's Back, the
 * keyboard hidden, a move, another tab, the app out of sight or killed), the
 * text stays on the device as it was left, not saved, with no question asked
 * (developer, 2026-12-26).
 */
class NotesState(private val store: Notes) {
    private var saved by mutableStateOf(store.saved().associateBy { it.key })
    private var unsaved by mutableStateOf(store.unsaved().associateBy { it.key })

    /** The note being edited, or null. */
    var editing by mutableStateOf<Session?>(null)
        private set

    /** A save refused because the note changed meanwhile, until resolved. */
    var conflict by mutableStateOf<Conflict?>(null)
        private set

    /** A note that could not be saved or kept, to show once; null otherwise. */
    var problem by mutableStateOf<String?>(null)

    /** An editing of [key]'s note, begun from its version [base]; [title]
     * says which position it is on. */
    class Session(val key: String, val base: Long, val title: String, text: String) {
        var text by mutableStateOf(text)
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
        unsaved[key]?.let { return View(key, it.text, note?.draft ?: true, isSaved = false, it.changed) }
        return note?.let { View(key, it.text, it.draft, isSaved = true, it.changed) }
    }

    /** Every note, the last changed first. */
    fun all(): List<View> = (saved.keys + unsaved.keys).mapNotNull(::view).sortedByDescending { it.changed }

    /** Starts editing [key]'s note, going on from a text not saved yet; an
     * empty page when there is no note. */
    fun startEditing(key: String, title: String) {
        if (editing != null) return
        val base = unsaved[key]?.base ?: saved[key]?.version ?: 0
        editing = Session(key, base, title, view(key)?.text.orEmpty())
    }

    fun type(text: String) {
        editing?.text = text
    }

    /** Keeps what is typed; called a second after the last keystroke. */
    fun keep() {
        val session = editing ?: return
        val key = session.key
        val text = session.text
        try {
            if (noteText(text) == saved[key]?.text.orEmpty()) {
                // As the note is, or still an empty page: nothing to save.
                if (key in unsaved) {
                    unsaved = unsaved - key
                    store.drop(key)
                }
            } else if (unsaved[key]?.text != text) {
                unsaved = unsaved + (key to store.keep(key, text, session.base))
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
        keep()
        save(session.key, session.text, saved[session.key]?.draft ?: true, session.base)
    }

    /** The Draft switch: saved at once, being as deliberate as a tap on Save.
     * Not for a text not saved yet, which it would leave behind. */
    fun setDraft(key: String, draft: Boolean) {
        val note = saved[key] ?: return
        if (key !in unsaved) save(key, note.text, draft, note.version)
    }

    private fun save(key: String, text: String, draft: Boolean, base: Long) {
        try {
            val note = store.save(key, text, draft, base)
            saved = if (note == null) saved - key else saved + (key to note)
            finished(key)
        } catch (e: StaleNoteException) {
            saved = if (e.stored == null) saved - key else saved + (key to e.stored)
            conflict = Conflict(key, text, draft, e.stored)
        } catch (e: Exception) {
            problem = "The note could not be saved: ${e.message}"
        }
    }

    /** Nothing of [key]'s is left to save. */
    private fun finished(key: String) {
        unsaved = unsaved - key
        if (editing?.key == key) editing = null
    }

    /** Resolves [conflict]: one text wins, the other is gone. */
    fun resolve(keepMine: Boolean) {
        val c = conflict ?: return
        conflict = null
        if (keepMine) return save(c.key, c.mine, c.draft, c.stored?.version ?: 0)
        try {
            store.drop(c.key)
            finished(c.key)
        } catch (e: Exception) {
            problem = "The text not saved could not be dropped: ${e.message}"
        }
    }
}
