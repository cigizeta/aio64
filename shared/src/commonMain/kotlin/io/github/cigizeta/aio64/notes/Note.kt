package io.github.cigizeta.aio64.notes

import kotlinx.serialization.Serializable

/**
 * The user's note on a position, found by the position's [key]
 * (`Position.zobrist`); [fen] (`Position.noteFen`) tells positions apart if
 * two ever shared a key. [version] grows by one per editing session, not per
 * keystroke: it is what a save checks it still replaces (optimistic locking),
 * here and, later, on the notes server. [changed]: epoch milliseconds.
 */
@Serializable
data class Note(
    val key: Long,
    val fen: String,
    val text: String,
    val version: Long,
    val changed: Long,
)

/** A note as the index knows it. A deleted note stays, [deleted], with the
 * version and time of its deletion: so that a copy elsewhere (the server's)
 * can tell a deleted note from one it never had. */
@Serializable
data class NoteEntry(
    val key: Long,
    val fen: String,
    val version: Long,
    val changed: Long,
    val deleted: Boolean = false,
)

/** Every note the device knows, deleted ones included. */
@Serializable
data class NoteIndex(val entries: List<NoteEntry> = emptyList()) {
    private val byKey by lazy { entries.associateBy { it.key } }

    operator fun get(key: Long): NoteEntry? = byKey[key]

    /** Whether the position of [key] and [fen] has a note to read. */
    fun has(key: Long, fen: String): Boolean = byKey[key]?.let { !it.deleted && it.fen == fen } ?: false

    fun with(entry: NoteEntry): NoteIndex = NoteIndex(entries.filter { it.key != entry.key } + entry)
}

/** Where the notes are kept (`NoteStore`, files on the device). Its files are
 * small: called on the main thread. */
interface Notes {
    fun index(): NoteIndex
    fun note(key: Long): Note?
    fun draft(key: Long, fen: String, text: String, base: Long)
    fun drafts(): List<Note>
    fun dropDraft(key: Long)
    fun commit(key: Long, fen: String, text: String, base: Long): NoteIndex
}

/** A save refused: the stored note is no longer the version the editing
 * started from. */
class StaleNoteException(val stored: Long, val base: Long) :
    Exception("The note changed meanwhile: version $stored, not $base.")
