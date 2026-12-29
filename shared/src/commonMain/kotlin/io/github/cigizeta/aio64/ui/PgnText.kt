package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.VerticalScrollbarFor
import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.Node
import io.github.cigizeta.aio64.chess.Pgn
import io.github.cigizeta.aio64.copyToClipboard

private val PADDING = 12.dp

/** Room on the right for a scroll bar. */
private val SCROLLBAR_GAP = 12.dp

/** "3. Bb5" or "3... a6": a move as the PGN writes it. */
internal fun moveLabel(node: Node): String {
    // From the position before the move, so custom starts number right too.
    val before = node.parent?.position ?: return ""
    val number = before.fullmoveNumber
    return if (before.sideToMove == Color.WHITE) "$number. ${node.san}" else "$number... ${node.san}"
}

/** The tree's moves, the current one highlighted, a click going to it.
 * [players]: the players' line and the game's end too; [copyButton]: the
 * opening's name and a Copy PGN button above. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PgnText(
    state: AnalysisState,
    modifier: Modifier,
    players: Boolean = false,
    copyButton: Boolean = true,
) {
    state.revision
    val tree = state.tree
    val tokens = Pgn.tokens(tree)
    val scroll = rememberScrollState()
    Column(modifier) {
        // Top right: copy the tree's PGN (headers, moves, variations). As with
        // the FEN, the check mark stays until the PGN changes.
        val pgn = Pgn.write(tree)
        var copied by remember(pgn) { mutableStateOf(false) }
        // Portrait has neither: the opening's name belongs to the Explorer
        // (developer), and Copy PGN is in its ☰ menu.
        if (copyButton) Row(Modifier.fillMaxWidth().padding(end = SCROLLBAR_GAP), verticalAlignment = Alignment.CenterVertically) {
            // The opening of the board's position, as in the Explorer; its
            // name is no help in a live game, so it shows there too.
            Text(
                state.openingName()?.let { (eco, name) -> "$eco $name" }.orEmpty(),
                Modifier.weight(1f).padding(start = PADDING),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TextButton(
                onClick = {
                    copyToClipboard(pgn)
                    copied = true
                },
                // Never in a live game: one click from an outside engine.
                enabled = state.copyAllowed,
                contentPadding = COMPACT,
            ) { if (copied) CheckIcon() else CopyIcon() }
        }
        // The text never scrolls by itself (developer, 2026-12-24).
        val result = if (players) gameEnd(tree) else null
        Box(Modifier.fillMaxWidth().weight(1f)) {
            // The players scroll away with the moves (fixed, they took the
            // moves' room, developer).
            Column(Modifier.fillMaxSize().padding(end = SCROLLBAR_GAP).verticalScroll(scroll)) {
                // A game's players are beside its board; a pasted one has them here.
                if (players && !tree.hasPlayerStrips) PlayersLine(state, Modifier.fillMaxWidth().padding(start = PADDING, top = 8.dp, end = PADDING))
                PgnFlow(state, tokens, tree.current, result, Modifier.fillMaxWidth().padding(PADDING))
            }
            VerticalScrollbarFor(scroll, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PgnFlow(
    state: AnalysisState,
    tokens: List<Pgn.Token>,
    current: Node,
    result: String?,
    modifier: Modifier,
) {
    // [current] is a parameter, not read from the tree here: navigating
    // leaves the tokens equal, and Compose then skipped this function, so the
    // highlight stayed on the previous move.
    Column(modifier) {
        if (tokens.isEmpty() && state.tree.watched == null) {
            Text("Play a move on the board.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            for (token in tokens) {
                val node = token.node
                if (node == null) {
                    Text(token.text, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    continue
                }
                val isCurrent = node === current
                // A reviewed move's symbol (!!, !, ?!, ?, ??, *), shown here
                // only: Copy PGN writes none.
                // The move and its symbol in the class's color, as the Review
                // tab's table (developer, 2026-12-23); unmarked classes (best,
                // excellent, good) stay plain.
                val marked = state.classOf(node)?.takeIf { it.symbol != null }
                Row(
                    Modifier
                        .then(if (isCurrent) Modifier.background(MaterialTheme.colorScheme.primaryContainer) else Modifier)
                        .clickable { state.goTo(node) }
                        .padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        token.text + marked?.symbol.orEmpty(),
                        color = marked?.color() ?: androidx.compose.ui.graphics.Color.Unspecified,
                        // In a calculation only the game's own moves are bold,
                        // the tried ones as variations are (developer,
                        // 2026-12-29).
                        fontWeight = if (node.isMainLine && node.ply <= (state.tree.calculatedFrom ?: Int.MAX_VALUE)) FontWeight.SemiBold else FontWeight.Normal,
                    )
                    // Its position has a note, in variations too (developer,
                    // 2026-12-26).
                    if (state.hasNote(node)) {
                        NoteIcon(14.dp, Modifier.padding(start = 2.dp).semantics { contentDescription = "Has a note" })
                    }
                }
            }
        }
        // On its own line below everything, not after the last move: your own
        // moves may follow the game's.
        if (result != null) {
            Text(
                result,
                Modifier.fillMaxWidth().padding(top = 12.dp),
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
        }
    }
}
