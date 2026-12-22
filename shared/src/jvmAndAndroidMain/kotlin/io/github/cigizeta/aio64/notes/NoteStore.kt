package io.github.cigizeta.aio64.notes

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/**
 * The games' notes in [dir], as the Wikibook's pages are kept: index.json,
 * every note's entry (deleted ones too), notes/<key in hex>.json for each
 * note, and drafts/<key in hex>.json for a note being edited, until its
 * session ends (left
 * there if the app was killed meanwhile: [drafts] finds it again).
 * Each file is written whole to a temporary file, then renamed over the old
 * one. A file that cannot be read counts as absent; one that cannot be
 * written fails with an [IOException]: a note must not be lost unseen.
 * Not thread-safe: called from one thread at a time.
 */
class NoteStore(private val dir: File, private val now: () -> Long = System::currentTimeMillis) : Notes {
    private val indexFile = File(dir, "index.json")
    private val notes = File(dir, "notes")
    private val drafts = File(dir, "drafts")

    override fun index(): NoteIndex = read(indexFile, NoteIndex.serializer()) ?: NoteIndex()

    /** The note of [key], or null when there is none (or it is deleted). */
    override fun note(key: String): Note? = read(noteFile(key), Note.serializer())?.takeIf { it.key == key }

    /**
     * Saves [text] as typed, during an editing session that started from
     * version [base] (0 for a new note), apart from the note: the version
     * and the index do not change until [commit].
     */
    override fun draft(key: String, text: String, base: Long) {
        write(draftFile(key), Json.encodeToString(Note.serializer(), Note(key, text, base, now())))
    }

    /** Drafts of sessions that never ended (the app killed while editing);
     * each [Note.version] is its session's base. */
    override fun drafts(): List<Note> =
        drafts.listFiles { f -> f.name.endsWith(".json") }.orEmpty().mapNotNull { read(it, Note.serializer()) }

    /** Drops [key]'s draft, if any. */
    override fun dropDraft(key: String) {
        draftFile(key).delete()
    }

    /**
     * Ends the editing session that started from version [base]: the note
     * becomes version base + 1, or is deleted when its text is blank.
     * Refused with a [StaleNoteException], changing nothing, when the
     * stored version is no longer [base] (the draft kept). Returns the new
     * index. A session that changed nothing changes nothing.
     */
    override fun commit(key: String, text: String, base: Long): NoteIndex {
        val index = index()
        val entry = index[key]
        val stored = entry?.version ?: 0
        if (stored != base) throw StaleNoteException(stored, base)
        val deleted = text.isBlank()
        val unchanged = if (entry == null || entry.deleted) deleted else !deleted && note(key)?.text == text
        if (unchanged) {
            dropDraft(key)
            return index
        }
        val version = base + 1
        val time = now()
        if (!deleted) write(noteFile(key), Json.encodeToString(Note.serializer(), Note(key, text, version, time)))
        val updated = index.with(NoteEntry(key, version, time, deleted))
        write(indexFile, Json.encodeToString(NoteIndex.serializer(), updated))
        if (deleted) noteFile(key).delete()
        dropDraft(key)
        return updated
    }

    /** The key in hex: safe as a file name whatever a site's ids hold. */
    private fun name(key: String) = key.encodeToByteArray().joinToString("", postfix = ".json") { "%02x".format(it) }

    private fun noteFile(key: String) = File(notes, name(key))

    private fun draftFile(key: String) = File(drafts, name(key))

    private fun <T> read(file: File, serializer: KSerializer<T>): T? = try {
        if (file.isFile) Json.decodeFromString(serializer, file.readText()) else null
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: IOException) {
        null
    }

    private fun write(file: File, text: String) {
        file.parentFile?.mkdirs()
        val temporary = File(file.path + ".tmp")
        temporary.writeText(text)
        Files.move(temporary.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
    }
}
