package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.wikibook.WikiBlock
import io.github.cigizeta.aio64.wikibook.WikiKind
import io.github.cigizeta.aio64.wikibook.WikiShown
import io.github.cigizeta.aio64.wikibook.movesTo

/**
 * Wikibooks' "Chess Opening Theory" on the board's position: its page, or one
 * short message in the tab's own space, never a dialog (developer). Read only
 * while the tab is open.
 */
@Composable
fun WikibookTab(state: AnalysisState, modifier: Modifier) {
    state.revision
    // A watched game would download a page every few seconds.
    if (!state.booksAllowed) return
    val area = modifier.padding(horizontal = 12.dp, vertical = 8.dp)
    // On in a live game too: a book is fair in correspondence (developer).
    val reader = state.wikibook ?: return Message("No Wikibook in this build.", area)

    val node = state.tree.current
    var tries by remember { mutableIntStateOf(0) }
    LaunchedEffect(node, tries) { reader.read(node.position, movesTo(node)) }

    when (val shown = reader.shown) {
        null -> {}
        WikiShown.Loading -> Message("Loading...", area)
        WikiShown.NoPage -> Message("No page in the Wikibook for this position.", area, italic = true)
        is WikiShown.Failed -> Column(area) {
            Message(shown.message, Modifier)
            TextButton(onClick = { tries++ }, contentPadding = NO_SIDES) { Text("Retry") }
        }
        // Another page starts at its top.
        is WikiShown.Page -> key(shown.entry.id) { Page(shown, modifier) }
    }
}

@Composable
private fun Message(text: String, modifier: Modifier, italic: Boolean = false) {
    Text(
        text,
        modifier,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontStyle = if (italic) androidx.compose.ui.text.font.FontStyle.Italic else null,
    )
}

@Composable
private fun Page(page: WikiShown.Page, modifier: Modifier) {
    val uri = LocalUriHandler.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    ScrollColumn(modifier, Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        // Only for another order than the board's, which the text then speaks
        // of: pages start with a heading of their own (developer).
        if (page.otherOrder) {
            Text(
                "Same position, by ${page.entry.moves.ifEmpty { "no moves" }}",
                style = MaterialTheme.typography.bodySmall,
                color = muted,
            )
            Spacer(Modifier.height(8.dp))
        }
        if (page.blocks.isEmpty()) Message("This page has no text yet.", Modifier)
        page.blocks.forEach { Block(it) }
        // The credit to the page's authors, asked by the text's license; the
        // license itself, and that texts are shortened, are said in About.
        // By the page's number: no title to encode.
        TextButton(
            onClick = { uri.openUri("https://en.wikibooks.org/?curid=${page.entry.id}") },
            contentPadding = NO_SIDES,
        ) { Text("Read this page on Wikibooks") }
    }
}

@Composable
private fun Block(block: WikiBlock) {
    val text = buildAnnotatedString {
        block.runs.forEach { run ->
            val style = SpanStyle(
                fontWeight = if (run.bold) FontWeight.Bold else null,
                fontStyle = if (run.italic) FontStyle.Italic else null,
            )
            withStyle(style) { append(run.text) }
        }
    }
    val body = MaterialTheme.typography.bodyMedium
    when (block.kind) {
        WikiKind.HEADING -> Text(
            text,
            Modifier.padding(top = 8.dp, bottom = 4.dp),
            style = if (block.level <= 2) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        WikiKind.PARAGRAPH -> Text(text, Modifier.padding(bottom = 8.dp), style = body)
        WikiKind.ITEM -> Row(Modifier.padding(start = 16.dp * (block.level - 1), bottom = 4.dp)) {
            Text(block.marker, Modifier.widthIn(min = 16.dp).padding(end = 4.dp), style = body)
            Text(text, Modifier.weight(1f), style = body)
        }
        WikiKind.QUOTE -> Text(
            text,
            Modifier.padding(start = 16.dp, bottom = 8.dp),
            style = body,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The license of Wikibooks' texts. */
internal const val CC_BY_SA = "https://creativecommons.org/licenses/by-sa/4.0/"

/** Aligned with the text above; as tall as any button. */
private val NO_SIDES = PaddingValues(horizontal = 0.dp, vertical = 8.dp)
