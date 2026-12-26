package io.github.cigizeta.aio64.notes

import kotlinx.serialization.Serializable

/**
 * The user's note on a position, as last saved, found by its [key]
 * ([noteKey]). [draft]: not for the book yet, as every new note. [header]:
 * see [NoteContent.header]. [version] grows by one at every save: it is what
 * a save checks it still replaces (optimistic locking). [changed]: epoch
 * milliseconds.
 */
@Serializable
data class Note(
    val key: String,
    val text: String,
    val draft: Boolean = true,
    val header: List<String> = emptyList(),
    val version: Long,
    val changed: Long,
)

/** A text typed and not saved yet, begun from the note's version [base] (0
 * for a new note). It stays until it is saved, however long that takes: the
 * editor is left many times, to ask an AI for instance (developer,
 * 2026-12-26). */
@Serializable
data class UnsavedNote(
    val key: String,
    val text: String,
    val base: Long,
    val changed: Long,
)

/** Where the notes are kept (`NoteStore`, files on the device). Its files are
 * small: called on the main thread. */
interface Notes {
    fun saved(): List<Note>
    fun unsaved(): List<UnsavedNote>

    /** Keeps [text] as typed, apart from the note. */
    fun keep(key: String, text: String, base: Long): UnsavedNote

    /** Drops [key]'s text not saved yet, if any. */
    fun drop(key: String)

    /**
     * Saves [text] as the note, in place of its version [base], and drops the
     * text not saved yet. A blank text deletes the note: null is returned.
     * Refused with a [StaleNoteException], changing nothing, when the note is
     * no longer at [base].
     */
    fun save(key: String, text: String, draft: Boolean, base: Long): Note?
}

/** A save refused: the note is no longer the one the editing started from,
 * but [stored] (null: deleted). */
class StaleNoteException(val stored: Note?) : Exception("The note changed meanwhile.")
