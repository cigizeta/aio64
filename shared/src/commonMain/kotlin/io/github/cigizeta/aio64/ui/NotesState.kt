package io.github.cigizeta.aio64.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.cigizeta.aio64.chess.GameRef
import io.github.cigizeta.aio64.notes.NoteIndex
import io.github.cigizeta.aio64.notes.Notes
import io.github.cigizeta.aio64.notes.StaleNoteException
import io.github.cigizeta.aio64.notes.noteKey

/**
 * The user's notes, one per game, and the editing of one. Reading is the Notes
 * tab's; an editing session runs from the Edit button to its end (the back
 * arrow, Android's Back, the keyboard hidden, a move, another tab, the app
 * leaving the screen): typed text is kept as a draft, and the session ends
 * as one new version of the note.
 */
class NotesState(private val store: Notes) {
    /** Every note's entry; read again after each change. */
    var index by mutableStateOf(NoteIndex())
        private set

    /** The note being edited, or null. */
    var editing by mutableStateOf<Session?>(null)
        private set

    /** A save refused because the note changed meanwhile, until resolved. */
    var conflict by mutableStateOf<Conflict?>(null)
        private set

    /** A note that could not be saved, to show once; null otherwise. */
    var problem by mutableStateOf<String?>(null)

    init {
        // Sessions the app was killed in the middle of end now.
        for (draft in store.drafts()) {
            try {
                store.commit(draft.key, draft.text, draft.version)
            } catch (_: StaleNoteException) {
                store.dropDraft(draft.key)
            } catch (_: Exception) {
                // Still there at the next start.
            }
        }
        index = store.index()
    }

    class Session(val key: String, val base: Long, val title: String, text: String) {
        var text by mutableStateOf(text)
            internal set

        /** Typed since the last draft. */
        internal var unsaved = false
    }

    /** [mine] was refused: the stored note is now [stored], at [version]. */
    class Conflict(val key: String, val mine: String, val stored: String, val version: Long)

    fun has(game: GameRef): Boolean = index.has(noteKey(game))

    /** The note's text on [game], or null without one. */
    fun text(game: GameRef): String? {
        val key = noteKey(game)
        return if (index.has(key)) store.note(key)?.text else null
    }

    /** Starts editing the note on [game] (a new one if none), [title] its
     * name, as the board's title has it. */
    fun startEditing(game: GameRef, title: String) {
        if (editing != null) return
        val key = noteKey(game)
        editing = Session(key, index[key]?.version ?: 0, title, text(game) ?: "")
    }

    fun type(text: String) {
        val session = editing ?: return
        session.text = text
        session.unsaved = true
    }

    /** Keeps what is typed; called a second after the last keystroke. */
    fun saveDraft() {
        val session = editing ?: return
        if (!session.unsaved) return
        try {
            store.draft(session.key, session.text, session.base)
            session.unsaved = false
        } catch (e: Exception) {
            problem = "The note could not be kept: ${e.message}"
        }
    }

    /** Ends the session: the note saved as one new version, deleted if
     * empty. A refused save becomes [conflict]. */
    fun endEditing() {
        val session = editing ?: return
        editing = null
        try {
            index = store.commit(session.key, session.text, session.base)
        } catch (e: StaleNoteException) {
            val stored = store.note(session.key)?.text ?: ""
            conflict = Conflict(session.key, session.text, stored, e.stored)
        } catch (e: Exception) {
            // The draft stays, and is saved at the next start.
            runCatching { store.draft(session.key, session.text, session.base) }
            problem = "The note could not be saved: ${e.message}"
        }
    }

    /** Resolves [conflict]: one text wins, the other is gone. */
    fun resolve(keepMine: Boolean) {
        val c = conflict ?: return
        conflict = null
        try {
            if (keepMine) index = store.commit(c.key, c.mine, c.version) else store.dropDraft(c.key)
            index = store.index()
        } catch (e: Exception) {
            problem = "The note could not be saved: ${e.message}"
        }
    }
}
