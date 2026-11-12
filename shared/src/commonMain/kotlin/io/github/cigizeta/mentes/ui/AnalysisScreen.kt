package io.github.cigizeta.mentes.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import io.github.cigizeta.mentes.VerticalScrollbarFor
import com.mikepenz.markdown.m3.Markdown
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import io.github.cigizeta.mentes.chess.Color
import io.github.cigizeta.mentes.chess.Status
import io.github.cigizeta.mentes.engine.Uci
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.cigizeta.mentes.chess.GameTree
import io.github.cigizeta.mentes.chess.Pgn
import io.github.cigizeta.mentes.supportsDrag
import io.github.cigizeta.mentes.ui.board.Board

private val PADDING = 12.dp
private val ROW_HEIGHT = 36.dp
private val ENGINE_HEIGHT = 64.dp
private val GAP = 6.dp
/** Height taken on the left by everything except the board. */
private val LEFT_RESERVED = PADDING * 2 + ROW_HEIGHT * 2 + ENGINE_HEIGHT + GAP * 3
private val RIGHT_MIN = 320.dp
private val COMPACT = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
/** Room on the right for a scroll bar. */
private val SCROLLBAR_GAP = 12.dp
/** Pixels from the bottom that still count as "at the bottom". */
private const val FOLLOW_SLACK = 40

/**
 * The analysis screen. Left: tree row, board (as tall as fits), engine
 * lines, controls. Right: the tabs on top and Explain below, split by a
 * draggable divider.
 */
@Composable
fun AnalysisScreen(state: AnalysisState, modifier: Modifier = Modifier) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    BoxWithConstraints(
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
        val boardSize = minOf(maxHeight - LEFT_RESERVED, maxWidth - RIGHT_MIN - PADDING * 2).coerceAtLeast(200.dp)
        Row(Modifier.fillMaxSize()) {
            BoardColumn(state, boardSize, Modifier.width(boardSize + PADDING * 2).fillMaxHeight())
            VerticalDivider()
            RightSide(state, Modifier.weight(1f).fillMaxHeight())
        }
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
private fun BoardColumn(state: AnalysisState, boardSize: Dp, modifier: Modifier) {
    // Read so that every change redraws this column.
    state.revision
    val tree = state.tree
    val node = tree.current
    Column(modifier.padding(PADDING), verticalArrangement = Arrangement.spacedBy(GAP)) {
        TreeRow(state, Modifier.fillMaxWidth().height(ROW_HEIGHT))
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
        EngineLines(state, Modifier.fillMaxWidth().height(ENGINE_HEIGHT))
        Controls(state, Modifier.fillMaxWidth().height(ROW_HEIGHT))
    }
}

/** Three lines: White-side score and the line in SAN; the depth on the
 * first. Game over or no engine: a one-line message instead. */
@Composable
private fun EngineLines(state: AnalysisState, modifier: Modifier) {
    state.revision
    val position = state.tree.current.position
    val small = MaterialTheme.typography.bodySmall
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier) {
        val over = when (position.status) {
            Status.CHECKMATE -> if (position.sideToMove == Color.WHITE) "Checkmate: Black wins." else "Checkmate: White wins."
            Status.STALEMATE -> "Stalemate: draw."
            else -> null
        }
        val message = over ?: state.engineStatus
        if (message != null) {
            Text(message, style = small, color = muted)
            return@Column
        }
        val result = state.resultFor(position.fen)
        if (result == null) {
            Text("Analyzing...", style = small, color = muted)
            return@Column
        }
        result.lines.sortedBy { it.multipv }.take(3).forEach { line ->
            Row {
                Text(
                    Uci.whiteScore(line, position.sideToMove),
                    Modifier.width(56.dp),
                    style = small,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                )
                Text(
                    Uci.pvSan(position, line.pv, maxPlies = 12),
                    Modifier.weight(1f),
                    style = small,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun TreeRow(state: AnalysisState, modifier: Modifier) {
    // The trees are plain objects: reading revision is what redraws this
    // row when they change (label, count, close enabled).
    state.revision
    val trees = state.trees
    var expanded by remember { mutableStateOf(false) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            TextButton(onClick = { expanded = true }, contentPadding = COMPACT) {
                Text("${trees.label(trees.currentIndex)}  ▾ (${trees.list.size})", maxLines = 1)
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
        TextButton(onClick = { state.open(GameTree()) }, contentPadding = COMPACT) { Text("+") }
        var confirmClose by remember { mutableStateOf(false) }
        TextButton(onClick = { confirmClose = true }, enabled = trees.canClose, contentPadding = COMPACT) { Text("✕") }
        if (confirmClose) {
            AlertDialog(
                onDismissRequest = { confirmClose = false },
                title = { Text("Close this tree?") },
                text = { Text("\"${trees.label(trees.currentIndex)}\" and all its variations will be closed.") },
                confirmButton = {
                    TextButton(onClick = {
                        confirmClose = false
                        state.closeTree()
                    }) { Text("Close") }
                },
                dismissButton = { TextButton(onClick = { confirmClose = false }) { Text("Cancel") } },
            )
        }
        TextButton(onClick = { state.settingsOpen = true }, contentPadding = COMPACT) { Text("⚙") }
    }
}

@Composable
private fun Controls(state: AnalysisState, modifier: Modifier) {
    // Redraw on every change: which buttons are enabled depends on the move.
    state.revision
    val node = state.tree.current
    Row(modifier, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = state::flip, contentPadding = COMPACT) { Text("⇅") }
        TextButton(onClick = state::first, enabled = node.parent != null, contentPadding = COMPACT) { Text("|<") }
        TextButton(onClick = state::back, enabled = node.parent != null, contentPadding = COMPACT) { Text("<") }
        DepthBox(state.resultFor(node.position.fen)?.depth)
        TextButton(onClick = state::forward, enabled = node.children.isNotEmpty(), contentPadding = COMPACT) { Text(">") }
        TextButton(onClick = state::last, enabled = node.children.isNotEmpty(), contentPadding = COMPACT) { Text(">|") }
        TextButton(onClick = state::promoteToMainLine, enabled = !node.isMainLine, contentPadding = COMPACT) {
            // Makes the line through this move the main line.
            Text("Raise", maxLines = 1)
        }
    }
}

/** The depth reached on the current position, in a small square ("-"
 * without analysis). */
@Composable
private fun DepthBox(depth: Int?) {
    Box(
        Modifier
            .size(30.dp)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            depth?.toString() ?: "-",
            style = MaterialTheme.typography.labelMedium,
            fontFamily = FontFamily.Monospace,
        )
    }
}

/** Tabs above, Explain below; the divider between them can be dragged. */
@Composable
private fun RightSide(state: AnalysisState, modifier: Modifier) {
    // Tabs' share of the height; Explain gets the rest, the larger part.
    var split by remember { mutableFloatStateOf(0.3f) }
    BoxWithConstraints(modifier) {
        val totalPx = constraints.maxHeight.toFloat()
        Column(Modifier.fillMaxSize()) {
            Tabs(state, Modifier.fillMaxWidth().weight(split))
            HorizontalDivider(
                Modifier
                    .fillMaxWidth()
                    .pointerHoverIcon(PointerIcon.Crosshair)
                    .pointerInput(totalPx) {
                        detectVerticalDragGestures { _, dy ->
                            if (totalPx > 0) split = (split + dy / totalPx).coerceIn(0.2f, 0.8f)
                        }
                    }
                    .padding(vertical = 3.dp),
                thickness = 2.dp,
            )
            ExplainPane(state, Modifier.fillMaxWidth().weight(1f - split))
        }
    }
}

private enum class AnalysisTab(val title: String) { Pgn("PGN"), AllGames("All Games") }

// PrimaryTabRow was experimental in some Material 3 releases.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Tabs(state: AnalysisState, modifier: Modifier) {
    var tab by remember { mutableStateOf(AnalysisTab.Pgn) }
    Column(modifier) {
        PrimaryTabRow(selectedTabIndex = tab.ordinal) {
            AnalysisTab.entries.forEach {
                Tab(selected = tab == it, onClick = { tab = it }, text = { Text(it.title) })
            }
        }
        when (tab) {
            AnalysisTab.Pgn -> PgnText(state, Modifier.fillMaxWidth().weight(1f))
            AnalysisTab.AllGames -> AllGamesTab(state, Modifier.fillMaxWidth().weight(1f))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PgnText(state: AnalysisState, modifier: Modifier) {
    state.revision
    val tree = state.tree
    val tokens = Pgn.tokens(tree)
    val scroll = rememberScrollState()
    Box(modifier) {
        PgnFlow(state, tokens, Modifier.fillMaxSize().padding(end = SCROLLBAR_GAP).verticalScroll(scroll).padding(PADDING))
        VerticalScrollbarFor(scroll, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PgnFlow(state: AnalysisState, tokens: List<Pgn.Token>, modifier: Modifier) {
    val tree = state.tree
    Box(modifier) {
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

/**
 * Keeps [scroll] at the bottom as content grows (text being typed), as
 * long as it was at the bottom before: scrolling up to reread stops the
 * following, scrolling back down resumes it.
 */
@Composable
private fun FollowBottom(scroll: ScrollState) {
    val lastMax = remember { intArrayOf(0) }
    LaunchedEffect(scroll.maxValue) {
        val wasAtBottom = scroll.value >= lastMax[0] - FOLLOW_SLACK
        lastMax[0] = scroll.maxValue
        if (wasAtBottom) scroll.scrollTo(scroll.maxValue)
    }
}

/**
 * The model's reasoning, as DeepSeek's chat shows it: a clickable header
 * ("Thinking..." while it runs, then "Thought for N seconds") that folds
 * the block, and the text in smaller grey type behind a thin line on its
 * left. It stays above the answer.
 */
@Composable
private fun ThinkingBlock(state: AnalysisState) {
    var expanded by remember { mutableStateOf(true) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val line = MaterialTheme.colorScheme.outlineVariant
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val seconds = state.thinkingSeconds
        val header = when {
            seconds != null -> "Thought for $seconds second${if (seconds == 1) "" else "s"}"
            state.explaining -> "Thinking..."
            else -> "Thoughts"
        }
        Text(
            "$header  ${if (expanded) "▴" else "▾"}",
            Modifier.clickable { expanded = !expanded },
            style = MaterialTheme.typography.labelMedium,
            color = muted,
        )
        if (expanded) {
            Text(
                state.explainThinking,
                Modifier
                    .drawBehind {
                        drawLine(line, Offset(1.dp.toPx(), 0f), Offset(1.dp.toPx(), size.height), strokeWidth = 2.dp.toPx())
                    }
                    .padding(start = 12.dp),
                style = MaterialTheme.typography.bodySmall,
                color = muted,
            )
        }
    }
}

/** The latest explanation: what it is about, progress or failure, and the
 * answer as it streams (selectable, to copy). */
@Composable
private fun ExplainPane(state: AnalysisState, modifier: Modifier) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier.padding(PADDING)) {
        // The pane's own button: Explain starts, Stop cancels while it runs.
        val scope = rememberCoroutineScope()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Explain", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (state.explaining) {
                OutlinedButton(onClick = state::stopExplain) { Text("Stop") }
            } else {
                Button(onClick = { state.explain(scope) }) { Text("Explain this position") }
            }
        }
        state.explainTitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = muted) }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        state.explainStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = muted) }
        if (state.explainText.isEmpty() && state.explainThinking.isEmpty() && state.explainStatus == null) {
            Text("Press Explain to have the position explained.", color = muted)
        }
        val scroll = rememberScrollState()
        FollowBottom(scroll)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            SelectionContainer(Modifier.fillMaxSize().padding(end = SCROLLBAR_GAP).verticalScroll(scroll)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (state.explainThinking.isNotEmpty()) ThinkingBlock(state)
                    if (state.explainText.isNotEmpty()) Markdown(state.explainText)
                }
            }
            VerticalScrollbarFor(scroll, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        }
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
