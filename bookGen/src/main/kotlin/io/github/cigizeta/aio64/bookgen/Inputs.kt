package io.github.cigizeta.aio64.bookgen

import com.github.luben.zstd.ZstdInputStream
import java.io.File
import java.io.InputStream
import java.util.zip.GZIPInputStream
import java.util.zip.ZipFile
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.tukaani.xz.XZInputStream

/** What the user can fix: shown without a stack trace. */
class InputException(message: String) : Exception(message)

/** A PGN collection, plain or compressed, told apart by the file's ending.
 * Every `.pgn` inside an archive belongs to it. */
class Collection(private val file: File) {
    private val ending = file.name.substringAfterLast('.', "").lowercase()

    init {
        if (!file.isFile) throw InputException("File not found: ${file.path}")
        if (ending !in ENDINGS) {
            throw InputException("Unknown kind of file: ${file.name}. Supported: ${ENDINGS.joinToString { ".$it" }}.")
        }
    }

    /** The file's name without its endings: "games" for "games.pgn.zst". */
    val name: String = file.name.dropLast(ending.length + 1).let { if (it.endsWith(".pgn", ignoreCase = true)) it.dropLast(4) else it }

    /** Every game, in the file's order. */
    fun forEachGame(action: (RawGame) -> Unit) {
        var found = false
        forEachStream { stream ->
            found = true
            // Byte by byte: PGN files come in several encodings, and what is
            // needed here (moves, results, ratings) is the same in all.
            val games = PgnStream(stream.reader(Charsets.ISO_8859_1))
            while (true) action(games.next() ?: break)
        }
        if (!found) throw InputException("No .pgn file inside ${file.name}.")
    }

    private fun forEachStream(use: (InputStream) -> Unit) {
        when (ending) {
            "zip" -> ZipFile(file).use { zip ->
                for (entry in zip.entries()) {
                    if (!entry.isDirectory && isPgn(entry.name)) zip.getInputStream(entry).use(use)
                }
            }
            "7z" -> SevenZFile.builder().setFile(file).get().use { archive ->
                while (true) {
                    val entry = archive.nextEntry ?: break
                    if (!entry.isDirectory && isPgn(entry.name)) use(CurrentEntry(archive))
                }
            }
            else -> file.inputStream().buffered(1 shl 16).use { raw ->
                when (ending) {
                    "gz" -> GZIPInputStream(raw, 1 shl 16)
                    "zst" -> ZstdInputStream(raw)
                    // true: a file made of several compressed parts is read whole.
                    "bz2" -> BZip2CompressorInputStream(raw, true)
                    "xz" -> XZInputStream(raw)
                    else -> raw
                }.use(use)
            }
        }
    }

    private fun isPgn(name: String) = name.endsWith(".pgn", ignoreCase = true)

    /** The entry a 7z archive is at, read in order: asking for entries by
     * name would decompress from the beginning each time. */
    private class CurrentEntry(private val archive: SevenZFile) : InputStream() {
        override fun read(): Int = archive.read()
        override fun read(b: ByteArray, off: Int, len: Int): Int = if (len == 0) 0 else archive.read(b, off, len)
    }

    private companion object {
        val ENDINGS = listOf("pgn", "gz", "zip", "zst", "7z", "bz2", "xz")
    }
}
