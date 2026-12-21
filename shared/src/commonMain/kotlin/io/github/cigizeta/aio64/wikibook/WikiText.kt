package io.github.cigizeta.aio64.wikibook

/** A piece of text in one style. */
data class WikiRun(val text: String, val bold: Boolean = false, val italic: Boolean = false)

enum class WikiKind { HEADING, PARAGRAPH, ITEM, QUOTE }

/** A heading (of [level] 1 to 6), a paragraph, an item of a list ([level] 1
 * or deeper, with its [marker]: a bullet or a number) or a quotation. */
data class WikiBlock(val kind: WikiKind, val runs: List<WikiRun>, val level: Int = 0, val marker: String = "") {
    val text: String get() = runs.joinToString("") { it.text }
}

private class Section(val heading: WikiBlock?) {
    val level = heading?.level ?: 0
    val blocks = mutableListOf<WikiBlock>()
}

/** What these sections hold is tables, lists and links: nothing to read on a
 * phone. By how the heading starts: the wiki words them in several ways. */
private val DROPPED = listOf("theory table", "all possible", "references", "see also", "external links")

/** A note to the wiki's writers, at the end of many pages. */
private const val TO_WRITERS = "When contributing to this Wikibook"

/** What is shown of a page. Left out: the sections of [DROPPED] with all they
 * contain, and those with nothing in them. */
fun worthReading(page: List<WikiBlock>): List<WikiBlock> {
    val sections = mutableListOf(Section(null))
    for (block in page) {
        when {
            block.kind == WikiKind.HEADING -> sections += Section(block)
            !block.text.startsWith(TO_WRITERS) -> sections.last().blocks += block
        }
    }

    // A dropped section goes with those inside it, whose level is deeper.
    var dropping: Int? = null
    val wanted = sections.filter { section ->
        dropping?.let { if (section.level <= it) dropping = null }
        val heading = section.heading?.text.orEmpty()
        if (dropping == null && DROPPED.any { heading.startsWith(it, ignoreCase = true) }) dropping = section.level
        dropping == null
    }

    // From the end: an empty section stays only for one inside it that does.
    val kept = ArrayDeque<Section>()
    for (section in wanted.asReversed()) {
        val inside = kept.firstOrNull()?.let { it.level > section.level } ?: false
        if (section.blocks.isNotEmpty() || inside) kept.addFirst(section)
    }
    return kept.flatMap { listOfNotNull(it.heading) + it.blocks }
}
