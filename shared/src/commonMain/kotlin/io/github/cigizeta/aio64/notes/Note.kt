package io.github.cigizeta.aio64.notes

import io.github.cigizeta.aio64.chess.GameRef
import kotlinx.serialization.Serializable

/** A game's note key: "site/id", as "lichess/AbCd1234". One note per game,
 * the same while the game is played and once it is over. */
fun noteKey(ref: GameRef): String = "${ref.site}/${ref.id}"

/**
 * The user's note on a game, found by its [key] ([noteKey]). [version] grows
 * by one per editing session, not per keystroke: it is what a save checks it
 * still replaces (optimistic locking), here and, later, on the notes server.
 * [changed]: epoch milliseconds.
 */
@Serializable
data class Note(
    val key: String,
    val text: String,
    val version: Long,
    val changed: Long,
)

/** A note as the index knows it. A deleted note stays, [deleted], with the
 * version and time of its deletion: so that a copy elsewhere (the server's)
 * can tell a deleted note from one it never had. */
@Serializable
data class NoteEntry(
    val key: String,
    val version: Long,
    val changed: Long,
    val deleted: Boolean = false,
)

/** Every note the device knows, deleted ones included. */
@Serializable
data class NoteIndex(val entries: List<NoteEntry> = emptyList()) {
    private val byKey by lazy { entries.associateBy { it.key } }

    operator fun get(key: String): NoteEntry? = byKey[key]

    /** Whether the game of [key] has a note to read. */
    fun has(key: String): Boolean = byKey[key]?.let { !it.deleted } ?: false

    fun with(entry: NoteEntry): NoteIndex = NoteIndex(entries.filter { it.key != entry.key } + entry)
}

/** Where the notes are kept (`NoteStore`, files on the device). Its files are
 * small: called on the main thread. */
interface Notes {
    fun index(): NoteIndex
    fun note(key: String): Note?
    fun draft(key: String, text: String, base: Long)
    fun drafts(): List<Note>
    fun dropDraft(key: String)
    fun commit(key: String, text: String, base: Long): NoteIndex
}

/** A save refused: the stored note is no longer the version the editing
 * started from. */
class StaleNoteException(val stored: Long, val base: Long) :
    Exception("The note changed meanwhile: version $stored, not $base.")
