package io.github.cigizeta.aio64.notes

import io.github.cigizeta.aio64.chess.Position

/*
 * A note as a file, plain text named ".md", in the repository the book is made from: its
 * name, which is its position, and its content. The names and the header are
 * an agreement with the exporter that makes the book: not to be changed here
 * alone.
 */

/** A position's note key, inside Aio64 (its file's name on GitHub is
 * [notePath]): the position's FEN without the move clocks, "/" written as "-"
 * and spaces as "_". However the position was reached, the key is the same: also from a FEN
 * (a thematic game's, a PGN's) that claims a castling right the board
 * contradicts, its king or rook being elsewhere. */
fun noteKey(position: Position): String = position.sanitized().noteFen.replace('/', '-').replace(' ', '_')

/** The position of [key], or null when it is not a note's key. */
fun notePosition(key: String): Position? {
    if (key.count { it == '_' } != 3) return null
    val position = Position.fromFen("${keyFen(key)} 0 1")?.sanitized() ?: return null
    // Written another way (castling as "qkQK"), no board would ever find it.
    return position.takeIf { it.problem() == null && noteKey(it) == key }
}

/** The FEN [key] was made from, without the move clocks. */
private fun keyFen(key: String): String {
    // Only the first field has slashes: a "-" in the others means "none".
    val board = key.substringBefore('_')
    return board.replace('-', '/') + key.substring(board.length).replace('_', ' ')
}

private const val FOLDER = "notes/"
private const val SUFFIX = ".md"

/** Where [key]'s note is in the repository. The name is the FEN in Base32: in
 * a FEN capitals tell White's pieces from Black's, but Windows and the Mac do
 * not tell them apart in file names, and two notes would be one file in a
 * clone there. Being an encoding and not a hash, it still gives the position. */
fun notePath(key: String): String = "$FOLDER${base32(keyFen(key))}$SUFFIX"

/** The key of the note at [path] in the repository, or null when the file is
 * not a note: it is then left alone. */
fun noteKeyAt(path: String): String? {
    if (!path.startsWith(FOLDER) || !path.endsWith(SUFFIX)) return null
    val fen = fromBase32(path.removePrefix(FOLDER).removeSuffix(SUFFIX)) ?: return null
    val key = fen.replace('/', '-').replace(' ', '_')
    // Another name that decodes to the same FEN would be a second file for
    // one note.
    return key.takeIf { notePosition(it) != null && notePath(it) == path }
}

private const val BASE32 = "abcdefghijklmnopqrstuvwxyz234567"

/** [ascii] in Base32 (RFC 4648), in lower case and without the final "=". */
internal fun base32(ascii: String): String = buildString {
    var bits = 0
    var count = 0
    for (c in ascii) {
        bits = (bits shl 8) or (c.code and 0xff)
        count += 8
        while (count >= 5) {
            count -= 5
            append(BASE32[(bits shr count) and 31])
        }
        bits = bits and ((1 shl count) - 1)
    }
    if (count > 0) append(BASE32[(bits shl (5 - count)) and 31])
}

/** The text [encoded] by [base32], or null when it has other characters. Bits
 * left over at the end are ignored: the caller encodes again to compare. */
internal fun fromBase32(encoded: String): String? {
    val text = StringBuilder()
    var bits = 0
    var count = 0
    for (c in encoded) {
        val value = BASE32.indexOf(c)
        if (value < 0) return null
        bits = (bits shl 5) or value
        count += 5
        if (count >= 8) {
            count -= 8
            text.append((bits shr count).toChar())
        }
        bits = bits and ((1 shl count) - 1)
    }
    return text.toString()
}

/** A text as it is stored: no blank lines at the start or the end, no spaces at
 * the end of a line (developer, 2026-12-29); the rest as typed. */
fun noteText(typed: String): String =
    typed.replace("\r\n", "\n").split('\n').joinToString("\n") { it.trimEnd() }.trim('\n')

/**
 * What a note's file holds: its [text], and the [header]'s lines, which Aio64
 * does not know and writes back as they were. The position's FEN, which the
 * file's header has too, is not among them.
 */
data class NoteContent(val text: String, val header: List<String> = emptyList()) {
    /** The file of [key]'s note. Its FEN is written for whoever opens the
     * file, as the name does not show the position. */
    fun write(key: String): String = buildString {
        append("---\n")
        append(FEN_FIELD).append(' ').append(keyFen(key)).append('\n')
        header.forEach { append(it).append('\n') }
        append("---\n")
        val stored = noteText(text)
        if (stored.isNotEmpty()) append('\n').append(stored).append('\n')
    }

    companion object {
        private const val FENCE = "---"

        /** Left out when reading, whatever it says: the position is the
         * file's name, and [write] writes the line again. */
        private const val FEN_FIELD = "fen:"

        /** Written by Aio64 until 2026-12-29, when draft and fair copy were
         * dropped: left out, so that it goes at the note's next save. Not one
         * nested in another field, which is indented. */
        private const val OLD_FIELD = "draft:"

        /** Reads a file; null without a header, as it is then no note. */
        fun read(file: String): NoteContent? {
            val lines = file.replace("\r\n", "\n").split('\n')
            if (lines.first().trimEnd() != FENCE) return null
            val end = lines.drop(1).indexOfFirst { it.trimEnd() == FENCE } + 1
            if (end == 0) return null
            return NoteContent(
                text = noteText(lines.drop(end + 1).joinToString("\n")),
                header = lines.subList(1, end).filterNot { it.startsWith(FEN_FIELD) || it.startsWith(OLD_FIELD) },
            )
        }
    }
}
