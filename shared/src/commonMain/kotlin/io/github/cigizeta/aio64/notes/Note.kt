package io.github.cigizeta.aio64.notes

import kotlinx.serialization.Serializable

/**
 * The user's note on a position, as last saved, found by its [key]
 * ([noteKey]). [draft]: not for the book yet, as every new note. [header]:
 * see [NoteContent.header]. [version] grows at every change: it is what a
 * save checks it still replaces (optimistic locking). [changed]: epoch
 * milliseconds. [sha]: the file on GitHub this note is the same as, by its
 * blob's SHA; null when the note is only on this device.
 */
@Serializable
data class Note(
    val key: String,
    val text: String,
    val draft: Boolean = true,
    val header: List<String> = emptyList(),
    val version: Long,
    val changed: Long,
    val sha: String? = null,
)

/** A text typed and not saved yet, begun from the note's version [base] (0
 * for a new note). It stays until it is saved, however long that takes: the
 * editor is left many times, to ask an AI for instance (developer,
 * 2026-12-26). [draft]: as chosen in the editor; null in a file from before it
 * could be, which means as the note is. */
@Serializable
data class UnsavedNote(
    val key: String,
    val text: String,
    val base: Long,
    val changed: Long,
    val draft: Boolean? = null,
)

/** A note in this device's trash since [deleted] (epoch milliseconds). A
 * position can have several, deleted at different times. */
@Serializable
data class DeletedNote(
    val key: String,
    val text: String,
    val draft: Boolean = true,
    val header: List<String> = emptyList(),
    val deleted: Long,
)

/** The GitHub repository the notes' SHAs are of, and an estimate of what it
 * has: each note's key and SHA ([files]; null: never looked), as at the last
 * look ([synced], epoch milliseconds), kept up to date with this device's own
 * saves. */
@Serializable
data class SyncRecord(val repository: String, val synced: Long? = null, val files: Map<String, String>? = null)

/** Where the notes are kept (`NoteStore`, files on the device). Its files are
 * small: called on the main thread. */
interface Notes {
    /** The time, epoch milliseconds. */
    fun now(): Long

    fun saved(): List<Note>
    fun unsaved(): List<UnsavedNote>

    /** Keeps [text] as typed, apart from the note. */
    fun keep(key: String, text: String, base: Long, draft: Boolean? = null): UnsavedNote

    /** Drops [key]'s text not saved yet, if any. */
    fun drop(key: String)

    /**
     * Saves [text] as the note on this device alone, in place of its version
     * [base], and drops the text not saved yet. A blank text deletes the note:
     * null is returned. Refused with a [StaleNoteException], changing nothing,
     * when the note is no longer at [base]; a note deleted meanwhile is simply
     * made again.
     */
    fun save(key: String, text: String, draft: Boolean, base: Long): Note?

    /** Stores [note] as it is: what GitHub has now. */
    fun put(note: Note)

    /** Removes [key]'s note; a text not saved yet stays. */
    fun remove(key: String)

    fun deleted(): List<DeletedNote>

    /** Puts [note] in the trash. */
    fun bury(note: DeletedNote)

    /** Takes [note] out of the trash. */
    fun unbury(note: DeletedNote)

    fun syncRecord(): SyncRecord?
    fun keepSyncRecord(record: SyncRecord)
}

/** A save refused: the note is no longer the one the editing started from,
 * but [stored] (null: deleted). */
class StaleNoteException(val stored: Note?) : Exception("The note changed meanwhile.")
