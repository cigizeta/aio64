package io.github.cigizeta.aio64.notes

/*
 * The part of Markdown the notes use (developer, 2026-12-26): paragraphs,
 * headings, lists, quotes, bold, italic, links, and moves, between
 * backticks. Read as Pandoc does, which makes the book: a list, a heading or a
 * quote needs an empty line before it, and a single line break is a space.
 * Anything else is shown as typed.
 *
 * One difference: no numbered lists. "3. Bc4" at the start of a line is a move
 * typed out of habit, never an item.
 */

/** A stretch of text in one style. [link]: the address it opens. [moves]: a
 * line of moves, " | " after each of Black's. */
data class MarkdownRun(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val link: String? = null,
    val moves: Boolean = false,
)

enum class MarkdownKind { HEADING, PARAGRAPH, ITEM, QUOTE }

/** A heading (of [level] 1 to 6), a paragraph, a list's item ([level] 1 or
 * deeper) or a paragraph of a quote. */
data class MarkdownBlock(val kind: MarkdownKind, val runs: List<MarkdownRun>, val level: Int = 0) {
    val text: String get() = runs.joinToString("") { it.text }
}

private val HEADING = Regex("""(#{1,6})\s+(.*?)(?:\s+#+)?\s*""")
private val ITEM = Regex("""(\s*)[-*+]\s+(.*)""")

fun readMarkdown(text: String): List<MarkdownBlock> {
    val blocks = mutableListOf<MarkdownBlock>()
    // The open lists' indents, outermost first: kept over an empty line
    // between two items.
    val indents = mutableListOf<Int>()
    fun add(kind: MarkdownKind, text: String, level: Int = 0) {
        blocks += MarkdownBlock(kind, readRuns(text), level)
    }
    for (chunk in chunks(text.replace("\r\n", "\n").split('\n'))) {
        var lines = chunk
        // A heading is one line; what follows it starts anew.
        while (true) {
            val heading = lines.firstOrNull()?.let { HEADING.matchEntire(it) } ?: break
            add(MarkdownKind.HEADING, heading.groupValues[2], heading.groupValues[1].length)
            indents.clear()
            lines = lines.drop(1)
        }
        val first = lines.firstOrNull() ?: continue
        when {
            ITEM.matches(first) -> for ((level, item) in items(lines, indents)) add(MarkdownKind.ITEM, item, level)
            first.startsWith(">") -> {
                indents.clear()
                val inner = lines.map { it.removePrefix(">").removePrefix(" ") }
                for (paragraph in chunks(inner)) add(MarkdownKind.QUOTE, joined(paragraph))
            }
            else -> {
                indents.clear()
                add(MarkdownKind.PARAGRAPH, joined(lines))
            }
        }
    }
    return blocks
}

/** [lines] split at the empty ones. */
private fun chunks(lines: List<String>): List<List<String>> {
    val chunks = mutableListOf<MutableList<String>>()
    var open = false
    for (line in lines) {
        if (line.isBlank()) {
            open = false
        } else {
            if (!open) chunks += mutableListOf<String>()
            open = true
            chunks.last() += line
        }
    }
    return chunks
}

private fun joined(lines: List<String>): String = lines.joinToString(" ") { it.trim() }

/** A list's items with their levels. A line without a dash goes on with the
 * item before it. */
private fun items(lines: List<String>, indents: MutableList<Int>): List<Pair<Int, String>> {
    val items = mutableListOf<Pair<Int, String>>()
    for (line in lines) {
        val item = ITEM.matchEntire(line)
        if (item == null) {
            val (level, text) = items.removeAt(items.lastIndex)
            items += level to "$text ${line.trim()}"
            continue
        }
        val indent = item.groupValues[1].length
        while (indents.isNotEmpty() && indents.last() > indent) indents.removeAt(indents.lastIndex)
        if (indents.isEmpty() || indents.last() < indent) indents += indent
        items += indents.size to item.groupValues[2].trim()
    }
    return items
}

/** Only addresses of web pages: a note comes from a file that others could
 * have written. */
private val LINK = Regex("""\[([^\[\]]+)]\((https?://[^\s()]+)\)""")
private val SPACES = Regex("""\s+""")

private fun readRuns(text: String, style: MarkdownRun = MarkdownRun("")): List<MarkdownRun> {
    val runs = mutableListOf<MarkdownRun>()
    val plain = StringBuilder()
    fun flush() {
        if (plain.isNotEmpty()) runs += style.copy(text = plain.toString())
        plain.clear()
    }
    var i = 0
    while (i < text.length) {
        val c = text[i]
        val link = if (c == '[' && style.link == null) LINK.matchAt(text, i) else null
        when {
            c == '\\' && isEscape(text, i) -> {
                plain.append(text[i + 1])
                i += 2
            }
            c == '`' -> {
                val end = text.indexOf('`', i + 1)
                val moves = if (end < 0) "" else line(text.substring(i + 1, end))
                if (moves.isEmpty()) {
                    plain.append(c)
                    i++
                } else {
                    flush()
                    runs += style.copy(text = moves, moves = true)
                    i = end + 1
                }
            }
            link != null -> {
                flush()
                runs += readRuns(link.groupValues[1], style.copy(link = link.groupValues[2]))
                i = link.range.last + 1
            }
            c == '*' || c == '_' -> {
                val marks = markers(text, i)
                val end = if (opens(text, i, marks)) closing(text, i + marks, c, marks) else -1
                if (end < 0) {
                    repeat(marks) { plain.append(c) }
                    i += marks
                } else {
                    flush()
                    val inner = style.copy(bold = style.bold || marks >= 2, italic = style.italic || marks != 2)
                    runs += readRuns(text.substring(i + marks, end), inner)
                    i = end + marks
                }
            }
            else -> {
                plain.append(c)
                i++
            }
        }
    }
    flush()
    return runs
}

/** A line of moves, evenly spaced whatever was typed around the pipes. */
private fun line(typed: String): String =
    typed.split('|').joinToString(" | ") { it.trim().replace(SPACES, " ") }.trim()

/** A backslash before a symbol: the symbol itself, as in "\*". */
private fun isEscape(text: String, at: Int): Boolean {
    val next = text.getOrNull(at + 1) ?: return false
    return !next.isLetterOrDigit() && !next.isWhitespace()
}

/** How many of the same mark stand at [at]. */
private fun markers(text: String, at: Int): Int {
    var end = at
    while (end < text.length && text[end] == text[at]) end++
    return end - at
}

/** Whether the [marks] at [at] can start bold or italic: right before a word;
 * an underscore not inside one either. */
private fun opens(text: String, at: Int, marks: Int): Boolean {
    if (marks > 3) return false
    val next = text.getOrNull(at + marks) ?: return false
    if (next.isWhitespace()) return false
    return text[at] != '_' || at == 0 || !text[at - 1].isLetterOrDigit()
}

/** Where the [marks] times [mark] that close what starts at [from] are, or
 * -1. Marks inside moves or after a backslash do not count. */
private fun closing(text: String, from: Int, mark: Char, marks: Int): Int {
    var i = from
    while (i < text.length) {
        when {
            text[i] == '\\' && isEscape(text, i) -> i += 2
            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                i = if (end < 0) i + 1 else end + 1
            }
            text[i] == mark -> {
                val found = markers(text, i)
                val after = text.getOrNull(i + found)
                val ends = i > from && !text[i - 1].isWhitespace() &&
                    (mark != '_' || after == null || !after.isLetterOrDigit())
                // Three close italic inside bold, or the reverse: the outer
                // one's marks are the last.
                if (ends && (found == marks || found == 3)) return i + found - marks
                i += found
            }
            else -> i++
        }
    }
    return -1
}
