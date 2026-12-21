package io.github.cigizeta.aio64.wikibook

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.safety.Cleaner
import org.jsoup.safety.Safelist

/** The only tags let through, all without attributes: no links, images,
 * styles or scripts. Of any other tag only the text is left. */
private val ALLOWED: Safelist = Safelist.none().addTags(
    "h1", "h2", "h3", "h4", "h5", "h6", "p", "div", "br", "b", "strong", "i", "em",
    "ul", "ol", "li", "dl", "dt", "dd", "blockquote",
)

/** Wikibooks' simplified HTML as text to draw ourselves: it never reaches
 * anything that would run or load what is in it. */
fun readWikiHtml(html: String): List<WikiBlock> {
    val page = Jsoup.parseBodyFragment(html)
    // A table's text without its cells would be a jumble.
    page.select("table").remove()
    return Reading().also { it.inside(Cleaner(ALLOWED).clean(page).body(), Place(WikiKind.PARAGRAPH), WikiRun("")) }.blocks()
}

/** Where a text stands; the marker goes to its first block only. */
private class Place(val kind: WikiKind, val level: Int = 0, var marker: String = "")

private class Reading {
    private val done = mutableListOf<WikiBlock>()
    private val runs = mutableListOf<WikiRun>()

    fun blocks(): List<WikiBlock> = done

    /** Reads what [parent] contains, in the style of [style], and ends the block. */
    fun inside(parent: Element, place: Place, style: WikiRun) {
        read(parent, place, style)
        end(place)
    }

    private fun read(parent: Element, place: Place, style: WikiRun) {
        for (node in parent.childNodes()) read(node, place, style)
    }

    private fun read(node: Node, place: Place, style: WikiRun) {
        if (node is TextNode) return add(style.copy(text = node.wholeText.replace(SPACES, " ")))
        if (node !is Element) return
        when (val tag = node.normalName()) {
            "br" -> add(style.copy(text = "\n"))
            "b", "strong" -> read(node, place, style.copy(bold = true))
            "i", "em" -> read(node, place, style.copy(italic = true))
            "h1", "h2", "h3", "h4", "h5", "h6" -> {
                end(place)
                val text = node.text()
                if (text.isNotEmpty()) done += WikiBlock(WikiKind.HEADING, listOf(WikiRun(text)), level = tag[1].digitToInt())
            }
            "ul", "ol" -> {
                end(place)
                val level = if (place.kind == WikiKind.ITEM) place.level + 1 else 1
                node.children().forEachIndexed { i, item ->
                    inside(item, Place(WikiKind.ITEM, level, if (tag == "ol") "${i + 1}." else "\u2022"), style)
                }
            }
            "dd" -> {
                end(place)
                inside(node, Place(WikiKind.ITEM, 1), style)
            }
            "blockquote" -> {
                end(place)
                inside(node, Place(WikiKind.QUOTE), style)
            }
            "p", "div", "dl", "dt" -> {
                end(place)
                inside(node, place, style)
            }
            else -> read(node, place, style)
        }
    }

    /** Adds a piece, without a space at a line's start or after another. */
    private fun add(run: WikiRun) {
        val last = runs.lastOrNull()?.text?.lastOrNull()
        val text = if (last == null || last == ' ' || last == '\n') run.text.trimStart() else run.text
        // Line breaks are text too, but not at a block's start.
        if (run.text == "\n") {
            if (last != null) runs += run
        } else if (text.isNotEmpty()) {
            runs += run.copy(text = text)
        }
    }

    private fun end(place: Place) {
        while (runs.isNotEmpty()) {
            val last = runs.removeAt(runs.lastIndex)
            val text = last.text.trimEnd()
            if (text.isEmpty()) continue
            runs += last.copy(text = text)
            break
        }
        if (runs.isEmpty()) return
        done += WikiBlock(place.kind, runs.toList(), place.level, place.marker)
        place.marker = ""
        runs.clear()
    }

    private companion object {
        val SPACES = Regex("\\s+")
    }
}
