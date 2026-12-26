package io.github.cigizeta.aio64.notes

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/**
 * The notes in [dir]: saved/<key in hex>.json for each note,
 * unsaved/<key in hex>.json for each text not saved yet,
 * trash/<key in hex>-<when>.json for each note deleted, and sync.json. Each
 * file is written whole to a temporary file, then renamed over the old one. A
 * file that cannot be read counts as absent; one that cannot be written fails
 * with an [IOException]: a note must not be lost unseen. Not thread-safe:
 * called from one thread at a time.
 */
class NoteStore(dir: File, private val clock: () -> Long = System::currentTimeMillis) : Notes {
    private val saved = File(dir, "saved")
    private val unsaved = File(dir, "unsaved")
    private val trash = File(dir, "trash")
    private val sync = File(dir, "sync.json")

    override fun now(): Long = clock()

    // A field added later must not make the notes unreadable to an older app.
    private val json = Json { ignoreUnknownKeys = true }

    override fun saved(): List<Note> = readAll(saved, Note.serializer())

    override fun unsaved(): List<UnsavedNote> = readAll(unsaved, UnsavedNote.serializer())

    override fun keep(key: String, text: String, base: Long, draft: Boolean?): UnsavedNote {
        val kept = UnsavedNote(key, text, base, now(), draft)
        write(file(unsaved, key), json.encodeToString(UnsavedNote.serializer(), kept))
        return kept
    }

    override fun drop(key: String) {
        Files.deleteIfExists(file(unsaved, key).toPath())
    }

    override fun save(key: String, text: String, draft: Boolean, base: Long): Note? {
        val file = file(saved, key)
        val stored = read(file, Note.serializer())
        if (stored != null && stored.version != base) throw StaleNoteException(stored)
        val clean = noteText(text)
        val note = when {
            clean.isEmpty() -> null
            // Nothing changed: the same note, not a new version of it.
            stored != null && stored.text == clean && stored.draft == draft -> stored
            else -> Note(key, clean, draft, stored?.header.orEmpty(), base + 1, now())
        }
        if (note == null) {
            Files.deleteIfExists(file.toPath())
        } else if (note !== stored) {
            write(file, json.encodeToString(Note.serializer(), note))
        }
        drop(key)
        return note
    }

    override fun put(note: Note) = write(file(saved, note.key), json.encodeToString(Note.serializer(), note))

    override fun remove(key: String) {
        Files.deleteIfExists(file(saved, key).toPath())
    }

    override fun deleted(): List<DeletedNote> = readAll(trash, DeletedNote.serializer())

    override fun bury(note: DeletedNote) =
        write(file(trash, note.key, "-${note.deleted}"), json.encodeToString(DeletedNote.serializer(), note))

    override fun unbury(note: DeletedNote) {
        Files.deleteIfExists(file(trash, note.key, "-${note.deleted}").toPath())
    }

    override fun syncRecord(): SyncRecord? = read(sync, SyncRecord.serializer())

    override fun keepSyncRecord(record: SyncRecord) = write(sync, json.encodeToString(SyncRecord.serializer(), record))

    /** The key in hex: Windows ignores the case of file names, and "N" and
     * "n" are different pieces. */
    private fun file(dir: File, key: String, suffix: String = "") =
        File(dir, key.encodeToByteArray().joinToString("", postfix = "$suffix.json") { "%02x".format(it) })

    private fun <T> readAll(dir: File, serializer: KSerializer<T>): List<T> =
        dir.listFiles { f -> f.name.endsWith(".json") }.orEmpty().mapNotNull { read(it, serializer) }

    private fun <T> read(file: File, serializer: KSerializer<T>): T? = try {
        if (file.isFile) json.decodeFromString(serializer, file.readText()) else null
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
