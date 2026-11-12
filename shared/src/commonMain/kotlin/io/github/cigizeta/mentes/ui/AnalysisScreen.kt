package io.github.cigizeta.mentes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.cigizeta.mentes.chess.GameTree
import io.github.cigizeta.mentes.chess.Pgn
import io.github.cigizeta.mentes.supportsDrag
import io.github.cigizeta.mentes.ui.board.Board

private val EXPLAIN_WIDTH = 380.dp

/** The analysis screen: the board column on the left, Explain on the right. */
@Composable
fun AnalysisScreen(state: AnalysisState, modifier: Modifier = Modifier) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    Row(
        modifier
            .fillMaxSize()
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionLeft -> state.back()
                    Key.DirectionRight -> state.forward()
                    Key.DirectionUp, Key.MoveHome -> state.first()
                    Key.DirectionDown, Key.MoveEnd -> state.last()
                    else -> return@onPreviewKeyEvent false
                }
                true
            },
    ) {
        BoardColumn(state, Modifier.weight(1f).fillMaxHeight())
        VerticalDivider()
        ExplainPane(Modifier.width(EXPLAIN_WIDTH).fillMaxHeight())
    }

    if (state.promotionChoices.isNotEmpty()) PromotionDialog(state)
    state.notice?.let { message ->
        AlertDialog(
            onDismissRequest = { state.notice = null },
            confirmButton = { TextButton(onClick = { state.notice = null }) { Text("OK") } },
            text = { Text(message) },
        )
    }
}

@Composable
private fun BoardColumn(state: AnalysisState, modifier: Modifier) {
    // Read so that every change redraws this column.
    state.revision
    val tree = state.tree
    val node = tree.current

    BoxWithConstraints(modifier.padding(12.dp)) {
        // The board takes the column's width, but leaves at least a third
        // of the height for the rows and tabs below it.
        val boardSize = minOf(maxWidth, maxHeight * 2 / 3)
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            EngineLinesPlaceholder(Modifier.width(boardSize))
            Board(
                position = node.position,
                flipped = tree.flipped,
                lastMove = node.move,
                selected = state.selected,
                targets = state.targets(),
                dragEnabled = supportsDrag,
                onTap = state::tap,
                onDrag = state::drag,
                modifier = Modifier.size(boardSize),
            )
            TreeRow(state, Modifier.width(boardSize))
            Controls(state, Modifier.width(boardSize))
            Tabs(state, Modifier.width(boardSize).weight(1f))
        }
    }
}

@Composable
private fun EngineLinesPlaceholder(modifier: Modifier) {
    Text(
        "Engine: not set up yet",
        modifier.padding(vertical = 4.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun TreeRow(state: AnalysisState, modifier: Modifier) {
    val trees = state.trees
    var expanded by remember { mutableStateOf(false) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            TextButton(onClick = { expanded = true }) {
                Text(
                    "${trees.label(trees.currentIndex)}  ▾ (${trees.list.size})",
                    maxLines = 1,
                )
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                trees.list.indices.forEach { i ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                trees.label(i),
                                fontWeight = if (i == trees.currentIndex) FontWeight.Bold else FontWeight.Normal,
                            )
                        },
                        onClick = {
                            state.selectTree(i)
                            expanded = false
                        },
                    )
                }
            }
        }
        TextButton(onClick = { state.open(GameTree()) }) { Text("+") }
        TextButton(onClick = state::closeTree, enabled = trees.canClose) { Text("✕") }
    }
}

@Composable
private fun Controls(state: AnalysisState, modifier: Modifier) {
    val node = state.tree.current
    Row(modifier, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = state::flip) { Text("⇅") }
        TextButton(onClick = state::first, enabled = node.parent != null) { Text("|<") }
        TextButton(onClick = state::back, enabled = node.parent != null) { Text("<") }
        TextButton(onClick = state::forward, enabled = node.children.isNotEmpty()) { Text(">") }
        TextButton(onClick = state::last, enabled = node.children.isNotEmpty()) { Text(">|") }
        TextButton(onClick = state::promoteToMainLine, enabled = !node.isMainLine) { Text("Main line") }
        TextButton(onClick = {}, enabled = false) { Text("Explain") }
    }
}

private enum class AnalysisTab(val title: String) { Pgn("PGN") }

@Composable
private fun Tabs(state: AnalysisState, modifier: Modifier) {
    var tab by remember { mutableStateOf(AnalysisTab.Pgn) }
    Column(modifier) {
        TabRow(selectedTabIndex = tab.ordinal) {
            AnalysisTab.entries.forEach {
                Tab(selected = tab == it, onClick = { tab = it }, text = { Text(it.title) })
            }
        }
        when (tab) {
            AnalysisTab.Pgn -> PgnText(state, Modifier.fillMaxWidth().weight(1f))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PgnText(state: AnalysisState, modifier: Modifier) {
    state.revision
    val tree = state.tree
    val tokens = Pgn.tokens(tree)
    Box(modifier.verticalScroll(rememberScrollState()).padding(8.dp)) {
        if (tokens.isEmpty()) {
            Text("Play a move on the board.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            for (token in tokens) {
                val node = token.node
                if (node == null) {
                    Text(token.text, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    continue
                }
                val current = node === tree.current
                Text(
                    token.text,
                    modifier = Modifier
                        .then(if (current) Modifier.background(MaterialTheme.colorScheme.primaryContainer) else Modifier)
                        .clickable { state.goTo(node) }
                        .padding(horizontal = 2.dp),
                    fontWeight = if (node.isMainLine) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
    }
}

@Composable
private fun ExplainPane(modifier: Modifier) {
    Column(modifier.padding(12.dp)) {
        Text("Explain", style = MaterialTheme.typography.titleMedium)
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Text(
            "Explanations will appear here.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PromotionDialog(state: AnalysisState) {
    AlertDialog(
        onDismissRequest = state::cancelPromotion,
        confirmButton = {},
        dismissButton = { TextButton(onClick = state::cancelPromotion) { Text("Cancel") } },
        title = { Text("Promote to") },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (move in state.promotionChoices) {
                    val name = move.promotion?.name?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "?"
                    TextButton(onClick = { state.play(move) }) { Text(name) }
                }
            }
        },
    )
}
