package io.github.cigizeta.aio64.notes

import io.github.cigizeta.aio64.chess.Position

/*
 * A note as a file, plain text named ".md", in the repository the book is made from: its
 * name, which is its position, and its content. The names and the header are
 * an agreement with the exporter that makes the book: not to be changed here
 * alone.
 */

/** A position's note key, which is its file's name without ".md": the
 * position's FEN without the move clocks, "/" written as "-" and spaces as
 * "_". However the position was reached, the key is the same: also from a FEN
 * (a thematic game's, a PGN's) that claims a castling right the board
 * contradicts, its king or rook being elsewhere. */
fun noteKey(position: Position): String = position.sanitized().noteFen.replace('/', '-').replace(' ', '_')

/** The position of [key], or null when it is not a note's key. */
fun notePosition(key: String): Position? {
    val fields = key.split('_')
    if (fields.size != 4) return null
    // Only the first field has slashes: a "-" in the others means "none".
    val fen = "${fields[0].replace('-', '/')} ${fields[1]} ${fields[2]} ${fields[3]} 0 1"
    val position = Position.fromFen(fen)?.sanitized() ?: return null
    // Written another way (castling as "qkQK"), no board would ever find it.
    return position.takeIf { it.problem() == null && noteKey(it) == key }
}

private const val FOLDER = "notes/"
private const val SUFFIX = ".md"

/** Where [key]'s note is in the repository. */
fun notePath(key: String): String = "$FOLDER$key$SUFFIX"

/** The key of the note at [path] in the repository, or null when the file is
 * not a note: it is then left alone. */
fun noteKeyAt(path: String): String? {
    if (!path.startsWith(FOLDER) || !path.endsWith(SUFFIX)) return null
    return path.removePrefix(FOLDER).removeSuffix(SUFFIX).takeIf { notePosition(it) != null }
}

/** A text as it is stored: no blank lines at the start or the end, no spaces at
 * the end of a line (developer, 2026-12-29); the rest as typed. */
fun noteText(typed: String): String =
    typed.replace("\r\n", "\n").split('\n').joinToString("\n") { it.trimEnd() }.trim('\n')

/**
 * What a note's file holds: its [text], and the [header]'s lines, which Aio64
 * does not know and writes back as they were. The header is there even empty:
 * it is what tells a note from another file.
 */
data class NoteContent(val text: String, val header: List<String> = emptyList()) {
    fun write(): String = buildString {
        append("---\n")
        header.forEach { append(it).append('\n') }
        append("---\n")
        val stored = noteText(text)
        if (stored.isNotEmpty()) append('\n').append(stored).append('\n')
    }

    companion object {
        private const val FENCE = "---"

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
                header = lines.subList(1, end).filterNot { it.startsWith(OLD_FIELD) },
            )
        }
    }
}
