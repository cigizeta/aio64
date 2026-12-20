package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import io.github.cigizeta.aio64.VerticalScrollbarFor
import com.mikepenz.markdown.m3.Markdown
import com.mikepenz.markdown.m3.markdownTypography
import com.mikepenz.markdown.model.rememberMarkdownState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.ui.text.TextStyle
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.CompositionLocalProvider
import io.github.cigizeta.aio64.copyToClipboard
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.window.DialogProperties
import io.github.cigizeta.aio64.appVersion
import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.Piece
import io.github.cigizeta.aio64.chess.PieceType
import io.github.cigizeta.aio64.chess.Status
import io.github.cigizeta.aio64.lichess.LiveSync
import kotlinx.coroutines.delay
import io.github.cigizeta.aio64.engine.Uci
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.Pgn
import io.github.cigizeta.aio64.chess.Node
import io.github.cigizeta.aio64.ShareApp
import io.github.cigizeta.aio64.aiApps
import io.github.cigizeta.aio64.shareText
import io.github.cigizeta.aio64.sharesText
import io.github.cigizeta.aio64.supportsDrag
import io.github.cigizeta.aio64.ui.board.Board
import io.github.cigizeta.aio64.ui.board.BoardColors
import io.github.cigizeta.aio64.ui.board.pieceIcon

private val PADDING = 12.dp
private val ROW_HEIGHT = 36.dp
/** One engine line's height: three lines fit the panel's former 64 dp. */
private val ENGINE_LINE = 21.dp
private val GAP = 6.dp

/** The evaluation bar's width, its gap to the board, and the two together. */
private val BAR_WIDTH = 12.dp
private val BAR_GAP = 6.dp
private val BAR_SPACE = BAR_WIDTH + BAR_GAP

/** The engine panel's height for [lines] lines (at least one, for messages). */
// At least two lines: room for the one row of a live game's buttons, and the
// board keeps its size whichever tree is on it.
// At least 3 lines: a live game needs a row of buttons (32 dp) plus the
// connection line under it.
private fun engineHeight(lines: Int) = ENGINE_LINE * lines.coerceAtLeast(3) + 1.dp

/** Buttons in the live game's row: as compact as the controls row's. */
private val LIVE_BUTTON = Modifier.height(32.dp)

/** A player strip above or below the board, on every tree. */
private val STRIP = 26.dp
/** Between a strip and the board. */
private val STRIP_GAP = 8.dp
/** Extra room under the bottom strip (a spacer, plus the column's gap). */
private val AFTER_STRIP = 2.dp

/** Height taken on the left by everything except the board. */
private fun leftReserved(lines: Int) =
    PADDING * 2 + ROW_HEIGHT * 2 + (STRIP + STRIP_GAP) * 2 + AFTER_STRIP + engineHeight(lines) + GAP * 4
private val RIGHT_MIN = 320.dp
private val COMPACT = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
/** Room on the right for a scroll bar. */
private val SCROLLBAR_GAP = 12.dp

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
        val boardSize = minOf(maxHeight - leftReserved(state.engineLines), maxWidth - RIGHT_MIN - PADDING * 2 - BAR_SPACE)
            .coerceAtLeast(200.dp)
        Row(Modifier.fillMaxSize()) {
            BoardColumn(state, boardSize, Modifier.width(boardSize + PADDING * 2 + BAR_SPACE).fillMaxHeight())
            VerticalDivider()
            RightSide(state, Modifier.weight(1f).fillMaxHeight())
        }
    }

    ScreenDialogs(state)
}

/** The dialogs shown over either screen: promotion, a player's profile, a notice. */
@Composable
internal fun ScreenDialogs(state: AnalysisState) {
    if (state.promotionChoices.isNotEmpty()) PromotionDialog(state)
    ProfileHost(state)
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
        // The board between its two player strips, each set off from the
        // board by a small gap, as in Lichess's mobile app. Top: the side
        // playing down the board.
        Column(verticalArrangement = Arrangement.spacedBy(STRIP_GAP)) {
        PlayerStrip(state, white = tree.flipped, Modifier.padding(start = BAR_SPACE).width(boardSize).height(STRIP))
        Row {
        // A live game gets no engine help, so no bar; its room stays empty,
        // so the board keeps the same size and place.
        if (state.isLive) Spacer(Modifier.width(BAR_SPACE))
        else {
            EvalBar(state, Modifier.width(BAR_WIDTH).height(boardSize))
            Spacer(Modifier.width(BAR_GAP))
        }
        Board(
            position = node.position,
            flipped = tree.flipped,
            lastMove = node.move,
            selected = state.selected,
            targets = state.targets(),
            dragEnabled = supportsDrag && state.canMoveHere(),
            onPress = state::press,
            onRelease = state::release,
            modifier = Modifier.size(boardSize),
            // Blue only where moves are real: a live game in play mode.
            colors = if (state.inPlayMode) BoardColors.Play else BoardColors.Analysis,
        )
        }
        PlayerStrip(state, white = !tree.flipped, Modifier.padding(start = BAR_SPACE).width(boardSize).height(STRIP))
        }
        // A little more room after the bottom strip, so it is not crowded
        // by the line below.
        Spacer(Modifier.height(AFTER_STRIP))
        EngineLines(state, Modifier.fillMaxWidth().height(engineHeight(state.engineLines)))
        Controls(state, Modifier.fillMaxWidth().height(ROW_HEIGHT))
    }
}

/**
 * The evaluation bar left of the board: White's expected score from the
 * engine's first line (Elo's formula, see [Uci.whiteExpected]) as the light
 * grey share, from the bottom, or from the top when the board is flipped.
 * No numbers. Without a result for this position it keeps its last value,
 * so it does not jump to the middle on every move; faded while paused.
 * Portrait uses it too, beside its board, never faded ([dimWhenPaused]
 * false: its chip's pause bars say it, developer).
 */
@Composable
internal fun EvalBar(state: AnalysisState, modifier: Modifier, dimWhenPaused: Boolean = true) {
    state.revision
    val position = state.tree.current.position
    val best = state.resultFor(position.fen)?.lines?.minByOrNull { it.multipv }
    val target = best?.let { Uci.whiteExpected(it, position.sideToMove).toFloat() }
    val lastKnown = remember { mutableStateOf(0.5f) }
    if (target != null) SideEffect { lastKnown.value = target }
    val shown by animateFloatAsState(target ?: lastKnown.value, tween(300))
    val flipped = state.tree.flipped
    val white = androidx.compose.ui.graphics.Color(0xFFDDDDDD)
    val black = androidx.compose.ui.graphics.Color.Black
    Canvas(modifier.alpha(if (dimWhenPaused && state.enginePaused) 0.38f else 1f).clip(RoundedCornerShape(3.dp))) {
        drawRect(black)
        val h = size.height * shown
        drawRect(white, Offset(0f, if (flipped) 0f else size.height - h), Size(size.width, h))
    }
}

/** The engine's lines (1 to 5, from Settings): White-side score and the
 * line in SAN. Game over or no engine: a one-line message instead.
 * [full] (portrait's Engine tab): two rows per line instead of one. */
@Composable
internal fun EngineLines(state: AnalysisState, modifier: Modifier, full: Boolean = false) {
    state.revision
    val position = state.tree.current.position
    val small = MaterialTheme.typography.bodySmall
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier) {
        // A live game: no engine, whatever is known about the position. A
        // move made on the board waits here for confirmation.
        if (state.isLive) {
            val pending = state.pendingMove
            val sending = state.sending?.takeIf { it.isMainLine && state.tree.end === it }
            if (sending != null && state.inPlayMode) {
                // As tall as the button rows, so the line below does not jump.
                Row(Modifier.height(32.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Sending ${moveLabel(sending)}…", style = small, color = muted)
                }
            } else if (pending != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Your move: ${moveLabel(pending)}", Modifier.weight(1f), style = small)
                    OutlinedButton(onClick = state::cancelMove, modifier = LIVE_BUTTON, contentPadding = COMPACT) { Text("Cancel") }
                    Button(onClick = state::confirmMove, enabled = state.canPlay(), modifier = LIVE_BUTTON, contentPadding = COMPACT) {
                        Text("Confirm")
                    }
                }
            } else {
                LivePlay(state, small, muted)
            }
            // Below, only when not connected: what the connection is doing.
            ConnectionLine(state, small, muted)
            return@Column
        }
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
        val paused = state.enginePaused
        if (result == null) {
            // Portrait's pause is the Engine tab's chip, not a depth square.
            val resume = if (full) "tap the chip to resume" else "click the depth square to resume"
            Text(if (paused) "Engine paused: $resume." else "Analyzing...", style = small, color = muted)
            return@Column
        }
        // Paused: the known lines stay, greyed out; not in portrait
        // ([full]), where the Engine tab's chip shows the pause (developer).
        val dim = paused && !full
        CompositionLocalProvider(LocalContentColor provides if (dim) muted else LocalContentColor.current) {
        // Every badge has the same width, measured from the font: the widest
        // score text plus the horizontal padding, so it follows font scaling.
        val badgeStyle = small.copy(fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val badgeWidth = remember(badgeStyle, density) {
            with(density) { measurer.measure("-00.00", badgeStyle).size.width.toDp() } + 8.dp
        }
        result.lines.sortedBy { it.multipv }.take(state.engineLines).forEach { line ->
            // Portrait: a tap anywhere on a line plays its first move. Not the
            // move touched: they are too small for a finger.
            val first = if (full) line.pv.firstOrNull()?.let(position::moveFromUci) else null
            // Vertical padding keeps the badges of adjacent lines apart.
            Row(
                (if (first != null) Modifier.fillMaxWidth().clickable { state.play(first) } else Modifier)
                    .padding(vertical = if (full) 4.dp else 2.dp),
                verticalAlignment = if (full) Alignment.Top else Alignment.CenterVertically,
            ) {
                // Inverted colors: a light grey badge when White is at least
                // equal (grey, not white, so it shows on a light theme), a
                // black one otherwise; faded as a whole while paused.
                val whiteAhead = Uci.whiteAhead(line, position.sideToMove)
                val badgeBg = if (whiteAhead) androidx.compose.ui.graphics.Color(0xFFDDDDDD) else androidx.compose.ui.graphics.Color.Black
                val badgeFg = if (whiteAhead) androidx.compose.ui.graphics.Color.Black else androidx.compose.ui.graphics.Color.White
                val badgeShape = RoundedCornerShape(3.dp)
                Text(
                    Uci.whiteScore(line, position.sideToMove),
                    Modifier
                        .width(badgeWidth)
                        .alpha(if (dim) 0.38f else 1f)
                        .background(badgeBg, badgeShape)
                        .padding(horizontal = 4.dp),
                    color = badgeFg,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    style = badgeStyle,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    Uci.pvSan(position, line.pv, maxPlies = if (full) 30 else 12),
                    Modifier.weight(1f),
                    style = small,
                    // Portrait: always two rows, even for a short line, so the
                    // scores stay in place while the engine thinks.
                    minLines = if (full) 2 else 1,
                    maxLines = if (full) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        }
    }
}

/** "45s" under a minute, "1:30" above. */
internal fun countdown(millis: Long): String {
    val s = (millis + 999) / 1000
    return if (s < 60) "${s}s" else "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

/**
 * The live game's connection, on its own line under the mode line or the
 * waiting move; nothing while Live. As Gmail does: a countdown to the next
 * try, and Try now.
 */
@Composable
private fun ConnectionLine(state: AnalysisState, small: TextStyle, muted: androidx.compose.ui.graphics.Color) {
    val sync = state.liveSync() ?: return
    if (sync == LiveSync.Live || state.liveState()?.isOver == true) return
    val service = state.correspondence
    val retryAt = service?.retryAt
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(retryAt) {
        while (retryAt != null) {
            delay(1000)
            tick++
        }
    }
    tick
    val retryIn = service?.retryInMillis()
    // One text line, Try now a link in it (as Gmail has it): no button row.
    Row(Modifier.height(ENGINE_LINE), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val text = if (retryIn != null) "Not connected to Lichess, retrying in ${countdown(retryIn)}" else "Connecting to Lichess…"
        Text(text, style = small, color = muted)
        if (retryIn != null) {
            Text(
                "Try now",
                Modifier.clickable { service.tryNow() },
                style = small,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/**
 * The live game's actions, where the engine lines would be. The opponent's
 * draw offer replaces everything else: the offer, Decline and Accept
 * (making your move also declines it). Otherwise Offer draw ("Draw
 * offered" while Lichess shows it) and Resign, both confirmed on this
 * line as a move is; then "Offering a draw…" or "Resigning…" until
 * Lichess answers.
 */
@Composable
private fun LivePlay(state: AnalysisState, small: TextStyle, muted: androidx.compose.ui.graphics.Color) {
    val live = state.tree.live ?: return
    val liveState = state.liveState()
    // Nothing is sent unless the stream is live and the board in step with it.
    val canPlay = state.canPlay()
    val asking = state.asking?.takeIf { it.gameId == live.gameId }
    val sending = state.sendingAction?.takeIf { it.gameId == live.gameId }
    // As tall as a row of buttons, so the connection line below never jumps.
    Row(Modifier.height(32.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            // Over: no status line; in a moment the game becomes a finished
            // one and the Stockfish lines take this place.
            liveState?.isOver == true -> Unit
            sending != null -> Text(sending.action.sending, style = small, color = muted)
            // Offer draw and Resign wait for Confirm, as a move does.
            asking != null -> {
                Text(asking.action.asking, Modifier.weight(1f), style = small)
                OutlinedButton(onClick = state::cancelAction, modifier = LIVE_BUTTON, contentPadding = COMPACT) { Text("Cancel") }
                Button(onClick = state::confirmAction, enabled = canPlay, modifier = LIVE_BUTTON, contentPadding = COMPACT) {
                    Text("Confirm")
                }
            }
            // Accept and Decline need no Confirm.
            state.opponentOffersDraw() -> {
                Text("Your opponent offers a draw.", Modifier.weight(1f), style = small)
                OutlinedButton(
                    onClick = { state.answerDraw(false) },
                    enabled = canPlay,
                    modifier = LIVE_BUTTON,
                    contentPadding = COMPACT,
                ) { Text("Decline") }
                Button(
                    onClick = { state.answerDraw(true) },
                    enabled = canPlay,
                    modifier = LIVE_BUTTON,
                    contentPadding = COMPACT,
                ) { Text("Accept") }
            }
            else -> {
                Text("Ongoing Lichess correspondence game", Modifier.weight(1f), style = small, color = muted)
                // Offered as Lichess has it: never assumed from a click.
                val offered = state.iOfferDraw()
                OutlinedButton(
                    onClick = { state.ask(AnalysisState.PlayAction.OFFER_DRAW) },
                    enabled = !offered && canPlay,
                    modifier = LIVE_BUTTON,
                    contentPadding = COMPACT,
                ) { Text(if (offered) "Draw offered" else "Offer draw") }
                OutlinedButton(
                    onClick = { state.ask(AnalysisState.PlayAction.RESIGN) },
                    enabled = canPlay,
                    modifier = LIVE_BUTTON,
                    contentPadding = COMPACT,
                ) {
                    Text("Resign")
                }
            }
        }
    }
}

/** The analysis selector, +, × and the app menu. [selectorOnly] (portrait):
 * the selector alone, the rest being in the ☰ menu; there [onOpenList]
 * opens the portrait's boards dialog instead of the dropdown. */
@Composable
internal fun TreeRow(
    state: AnalysisState,
    modifier: Modifier,
    selectorOnly: Boolean = false,
    onOpenList: (() -> Unit)? = null,
) {
    // The trees are plain objects: reading revision is what redraws this
    // row when they change (label, count, close enabled).
    state.revision
    val trees = state.trees
    var expanded by remember { mutableStateOf(false) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            // Portrait: the whole strip is the button, the triangle at its
            // right end.
            TextButton(
                onClick = { if (onOpenList != null) onOpenList() else expanded = true },
                modifier = if (selectorOnly) Modifier.fillMaxWidth() else Modifier,
                contentPadding = COMPACT,
            ) {
                // No tree count here (developer: it was ambiguous next to a
                // live game); reaching the limit is said when it happens.
                // A long name ends in "…" (cut at a word, it left a dangling
                // comma); the ▾ stays visible.
                Text(
                    trees.label(trees.currentIndex),
                    Modifier.weight(1f, fill = selectorOnly),
                    // Portrait: larger, as the bar's title.
                    style = if (selectorOnly) MaterialTheme.typography.titleMedium else LocalTextStyle.current,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    softWrap = false,
                )
                if (selectorOnly) {
                    // Portrait: a drawn triangle, larger than the ▾
                    // character, which strained the eye on the phone.
                    DropTriangle()
                    Spacer(Modifier.width(8.dp))
                } else {
                    Text("  ▾", maxLines = 1)
                }
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                val order = trees.menuOrder()
                order.forEachIndexed { at, i ->
                    // A rule between sections: the live game, analyses,
                    // finished games (developer, 2026-12-01).
                    if (at > 0 && trees.menuSection(order[at - 1]) != trees.menuSection(i)) {
                        HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    }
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
        if (selectorOnly) return@Row
        TextButton(onClick = { state.open(GameTree()) }, contentPadding = COMPACT) { CrossIcon(rotated = false) }
        var confirmClose by remember { mutableStateOf(false) }
        TextButton(onClick = { confirmClose = true }, enabled = trees.canClose, contentPadding = COMPACT) {
            CrossIcon(rotated = true)
        }
        if (confirmClose) CloseBoardDialog(state, onClose = { confirmClose = false })
        AppMenu(state)
    }
}

/** A solid downward triangle, the selector's "opens a list" mark, in the
 * button's color. */
@Composable
internal fun DropTriangle() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(width = 14.dp, height = 9.dp)) {
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(0f, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width / 2, size.height)
            close()
        }
        drawPath(path, color)
    }
}

/** Asks before closing the board's tree, naming the trees renamed by it. */
@Composable
internal fun CloseBoardDialog(state: AnalysisState, onClose: () -> Unit) {
    val trees = state.trees
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Close this board?") },
        text = {
            // Numbers run without gaps, so later trees of the same
            // kind are renamed; said here, or the renamed tree on
            // the board would look as if nothing was closed.
            val renames = trees.renamesOnClose(trees.currentIndex)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // A live game has no variations.
                Text(
                    if (state.isLive) {
                        "\"${trees.label(trees.currentIndex)}\" will be closed."
                    } else {
                        "\"${trees.label(trees.currentIndex)}\" and all its variations will be closed."
                    },
                )
                if (renames.isNotEmpty()) {
                    Text("Renamed: " + renames.joinToString(", ") { (now, then) -> "$now becomes $then" } + ".")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onClose()
                state.closeTree()
            }) { Text("Close") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

/** The app menu (⋮): Paste PGN or FEN, Find player, Settings, About. More items enter only once each is designed. */
@Composable
private fun AppMenu(state: AnalysisState) {
    var open by remember { mutableStateOf(false) }
    var about by remember { mutableStateOf(false) }
    var paste by remember { mutableStateOf(false) }
    var find by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }, contentPadding = COMPACT) { DotsIcon() }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Paste PGN or FEN") },
                leadingIcon = { PasteIcon() },
                enabled = !state.isLive,
                onClick = {
                    open = false
                    if (state.canPaste()) paste = true
                },
            )
            // Allowed in a live game too: a profile is no help with it.
            DropdownMenuItem(
                text = { Text("Find player") },
                leadingIcon = { MagnifierIcon() },
                onClick = {
                    open = false
                    find = true
                },
            )
            DropdownMenuItem(
                text = { Text("Settings") },
                leadingIcon = { GearIcon() },
                onClick = {
                    open = false
                    state.settingsOpen = true
                },
            )
            DropdownMenuItem(
                text = { Text("About") },
                leadingIcon = { InfoIcon() },
                onClick = {
                    open = false
                    about = true
                },
            )
        }
    }
    if (about) AboutDialog(onClose = { about = false })
    if (paste) PasteDialog(onOpen = state::paste, onClose = { paste = false })
    if (find) FindPlayerDialog(state, onClose = { find = false })
}

/** "Find player": a magnifying glass (a ring and a handle). Same size,
 * stroke and color as [GearIcon]. */
@Composable
internal fun MagnifierIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(16.dp)) {
        val w = size.width
        val stroke = 2.dp.toPx()
        drawCircle(color, radius = w * 0.3f, center = Offset(w * 0.42f, w * 0.42f), style = Stroke(stroke))
        drawLine(color, Offset(w * 0.64f, w * 0.64f), Offset(w * 0.92f, w * 0.92f), stroke * 1.3f, StrokeCap.Round)
    }
}

/** A text area for a FEN or a PGN, focused on open. Open reads it: on
 * success the box closes and the new tree is current; otherwise the box
 * stays, with the reason under the text, which is kept for correcting. */
@Composable
internal fun PasteDialog(onOpen: (String) -> String?, onClose: () -> Unit) {
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Paste PGN or FEN") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it; error = null },
                placeholder = { Text("A PGN of one game, or a FEN") },
                minLines = 10,
                maxLines = 20,
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = {
            TextButton(
                enabled = text.isNotBlank(),
                onClick = {
                    error = onOpen(text)
                    if (error == null) onClose()
                },
            ) { Text("Open") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

/** Three dots in a column, the menu's glyph; same size and color as
 * [GearIcon]. */
@Composable
private fun DotsIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(16.dp)) {
        val r = size.width * 0.1f
        listOf(0.15f, 0.5f, 0.85f).forEach { y -> drawCircle(color, r, Offset(size.width / 2, size.width * y)) }
    }
}

/** "Paste": a clipboard, an outlined board with a filled clip on top.
 * Same size, stroke and color as [GearIcon]. */
@Composable
internal fun PasteIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(16.dp)) {
        val w = size.width
        val stroke = 2.dp.toPx()
        drawRoundRect(
            color,
            Offset(w * 0.15f, w * 0.12f),
            Size(w * 0.7f, w * 0.83f),
            CornerRadius(w * 0.1f),
            style = Stroke(stroke),
        )
        drawRoundRect(color, Offset(w * 0.33f, 0f), Size(w * 0.34f, w * 0.24f), CornerRadius(w * 0.06f))
    }
}

/** "About": an "i" in a ring (a dot over a bar). Same size, stroke and
 * color as [GearIcon]. */
@Composable
internal fun InfoIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(16.dp)) {
        val w = size.width
        val stroke = 2.dp.toPx()
        drawCircle(color, radius = w / 2 - stroke / 2, center = Offset(w / 2, w / 2), style = Stroke(stroke))
        drawCircle(color, radius = stroke * 0.65f, center = Offset(w / 2, w * 0.3f))
        drawLine(color, Offset(w / 2, w * 0.47f), Offset(w / 2, w * 0.74f), stroke, StrokeCap.Round)
    }
}

/** Version, copyright, license, and the credits the embedded parts
 * require (Stockfish's GPL with its exact source, the piece set's and the
 * opening names' licenses). Links open in the browser. */
@Composable
internal fun AboutDialog(onClose: () -> Unit, widthShare: Float? = null) {
    val link = SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline)
    fun AnnotatedString.Builder.url(text: String, url: String = text) {
        withLink(LinkAnnotation.Url(url, TextLinkStyles(link))) { append(text) }
    }
    AlertDialog(
        onDismissRequest = onClose,
        // Portrait: a share of the screen's width, as its ☰ dialog.
        modifier = if (widthShare != null) Modifier.fillMaxWidth(widthShare) else Modifier,
        properties = DialogProperties(usePlatformDefaultWidth = widthShare == null),
        title = { Text("Aio64 $appVersion") },
        text = {
            // One paragraph per subject, with clear gaps between them.
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Copyright (C) 2026-2027 Calogero Zarba\nFree software under the GNU Affero General Public License, version 3.")
                Text("Stockfish 19, under the GNU General Public License, version 3.")
                Text(
                    buildAnnotatedString {
                        append("Opening names: ")
                        url("lichess-org/chess-openings", "https://github.com/lichess-org/chess-openings")
                        append(", public domain (CC0).")
                    },
                )
                Text(
                    buildAnnotatedString {
                        append("Wikibook: texts of ")
                        url("Chess Opening Theory", "https://en.wikibooks.org/wiki/Chess_Opening_Theory")
                        append(" on Wikibooks, shortened, under ")
                        url("CC BY-SA 4.0", CC_BY_SA)
                        append(".")
                    },
                )
                Text("Pieces: cburnett set by Colin M.L. Burnett, GPLv2 or later.")
                Text("Built in Kotlin with Compose Multiplatform.")
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } },
    )
}

@Composable
private fun Controls(state: AnalysisState, modifier: Modifier) {
    // Redraw on every change: which buttons are enabled depends on the move.
    state.revision
    val node = state.tree.current
    // A live game: flip and stepping through the moves only.
    val live = state.isLive
    // Two equal halves around the depth square, so it stays in the middle
    // whatever the number of buttons on each side.
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            // No review while a live game runs.
            TextButton(
                onClick = { state.notice = "Game review is not implemented yet." },
                enabled = !live,
                contentPadding = COMPACT,
            ) { ReviewIcon() }
            TextButton(onClick = state::flip, contentPadding = COMPACT) { Text("⇅") }
            TextButton(onClick = state::first, enabled = node.parent != null, contentPadding = COMPACT) { Text("|<") }
            TextButton(onClick = state::back, enabled = node.parent != null, contentPadding = COMPACT) { Text("<") }
        }
        DepthBox(state.resultFor(node.position.fen)?.depth, state.enginePaused, enabled = !live, onClick = state::toggleEnginePause)
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = state::forward, enabled = node.children.isNotEmpty(), contentPadding = COMPACT) { Text(">") }
            TextButton(onClick = state::last, enabled = node.children.isNotEmpty(), contentPadding = COMPACT) { Text(">|") }
            // Delete from here, after a confirmation naming what goes.
            var confirmDelete by remember { mutableStateOf(false) }
            TextButton(onClick = { confirmDelete = true }, enabled = state.canDeleteHere(), contentPadding = COMPACT) { TrashIcon() }
            if (confirmDelete) DeleteDialog(state, onClose = { confirmDelete = false })
            // Copies the board's FEN; a check mark stays until the board
            // shows another position (so it says "this position is copied").
            val fen = node.position.fen
            var copied by remember(fen) { mutableStateOf(false) }
            TextButton(
                onClick = {
                    copyToClipboard(fen)
                    copied = true
                },
                enabled = !live,
                contentPadding = COMPACT,
            ) { if (copied) CheckIcon() else CopyIcon() }
        }
    }
}

/** Asks before deleting the board's move and everything after it. */
@Composable
internal fun DeleteDialog(state: AnalysisState, onClose: () -> Unit) {
    val node = state.tree.current
    val n = state.movesFromHere()
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Delete from ${moveLabel(node)}?") },
        text = {
            Text(
                if (n == 1) {
                    "This move will be deleted."
                } else {
                    "This move and everything after it will be deleted: $n moves, variations included."
                },
            )
        },
        confirmButton = {
            TextButton(onClick = {
                onClose()
                state.deleteFromHere()
            }) { Text("Delete") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

/** "Game review": a light bulb (a ring for the glass, two short bars for
 * the base). Same size, stroke and color as [GearIcon]. */
@Composable
internal fun ReviewIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(16.dp)) {
        val w = size.width
        val stroke = 2.dp.toPx()
        drawCircle(color, radius = w * 0.3f, center = Offset(w / 2, w * 0.36f), style = Stroke(stroke))
        drawLine(color, Offset(w * 0.36f, w * 0.78f), Offset(w * 0.64f, w * 0.78f), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.4f, w * 0.95f), Offset(w * 0.6f, w * 0.95f), stroke, StrokeCap.Round)
    }
}

/** "Copy": two filled sheets, the front one (lower left) set off from the
 * back one (upper right) by a thin gap in the background color. Same size
 * and color as [GearIcon]. */
@Composable
internal fun CopyIcon() {
    val color = LocalContentColor.current
    val background = MaterialTheme.colorScheme.background
    Canvas(Modifier.size(16.dp)) {
        val w = size.width
        val sheet = Size(w * 0.62f, w * 0.72f)
        val corner = CornerRadius(w * 0.1f)
        val gap = 1.5.dp.toPx()
        val front = Offset(w * 0.05f, w * 0.23f)
        drawRoundRect(color, Offset(w * 0.33f, 0f), sheet, corner)
        drawRoundRect(
            background,
            Offset(front.x - gap, front.y - gap),
            Size(sheet.width + 2 * gap, sheet.height + 2 * gap),
            CornerRadius(corner.x + gap),
        )
        drawRoundRect(color, front, sheet, corner)
    }
}

/** "Share", as Android draws it: one dot joined to two others. */
@Composable
private fun ShareIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(16.dp)) {
        val w = size.width
        val from = Offset(w * 0.2f, w * 0.5f)
        for (to in listOf(Offset(w * 0.8f, w * 0.17f), Offset(w * 0.8f, w * 0.83f))) {
            drawLine(color, from, to, 1.5.dp.toPx())
            drawCircle(color, w * 0.17f, to)
        }
        drawCircle(color, w * 0.17f, from)
    }
}

/** Hands the question to another app. On the phone, a menu of the AI apps
 * installed, then "Other app..." for Android's own Share menu (at once when
 * there are none). On the desktop it is copied, and the check mark stays
 * until another move. Never disabled: a small gray icon looks like an active
 * one that does nothing, so a tap says why not instead. Smaller than
 * Material's icon button: the row is narrow. */
@Composable
private fun ShareQuestion(state: AnalysisState) {
    var copied by remember(state.tree.current) { mutableStateOf(false) }
    var refusal by remember { mutableStateOf<String?>(null) }
    // The apps outlast the menu: it still shows them while it fades out.
    var apps by remember { mutableStateOf(emptyList<ShareApp>()) }
    var choosing by remember { mutableStateOf(false) }

    fun share(app: ShareApp?) {
        choosing = false
        state.questionHere()?.let { shareText(it, app) }
    }

    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button) {
                refusal = state.shareRefusal()
                if (refusal != null) return@clickable
                if (sharesText) {
                    apps = aiApps()
                    if (apps.isEmpty()) share(null) else choosing = true
                } else {
                    state.questionHere()?.let { copyToClipboard(it) }
                    copied = true
                }
            }
            .semantics { contentDescription = if (sharesText) "Share question" else "Copy question" },
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) {
            if (sharesText) ShareIcon() else if (copied) CheckIcon() else CopyIcon()
        }
        DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
            apps.forEach { app ->
                DropdownMenuItem(
                    text = { Text(app.name) },
                    leadingIcon = { Image(app.icon, contentDescription = null, modifier = Modifier.size(24.dp)) },
                    onClick = { share(app) },
                )
            }
            DropdownMenuItem(text = { Text("Other app...") }, onClick = { share(null) })
        }
    }
    refusal?.let {
        AlertDialog(
            onDismissRequest = { refusal = null },
            confirmButton = { TextButton(onClick = { refusal = null }) { Text("OK") } },
            text = { Text(it) },
        )
    }
}

/** A check mark: the FEN was copied. */
@Composable
private fun CheckIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(16.dp)) {
        val w = size.width
        val stroke = 2.dp.toPx()
        drawLine(color, Offset(w * 0.1f, w * 0.55f), Offset(w * 0.4f, w * 0.85f), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.4f, w * 0.85f), Offset(w * 0.9f, w * 0.2f), stroke, StrokeCap.Round)
    }
}

/** The tree row's "+" (new tree) and, rotated 45°, "×" (close tree): two
 * equal strokes drawn in the button's color, so both match in size and
 * weight, and the disabled one greys out with its button. */
@Composable
internal fun CrossIcon(rotated: Boolean) {
    val color = LocalContentColor.current
    Canvas(Modifier.size(16.dp)) {
        rotate(if (rotated) 45f else 0f) {
            val stroke = 2.dp.toPx()
            val c = size.width / 2
            val half = size.width / 2 * if (rotated) 0.9f else 0.8f
            drawLine(color, Offset(c - half, c), Offset(c + half, c), stroke, StrokeCap.Round)
            drawLine(color, Offset(c, c - half), Offset(c, c + half), stroke, StrokeCap.Round)
        }
    }
}

/** The settings gear, drawn like [CrossIcon] (same size, stroke and
 * color): a ring with eight teeth and a hole in the middle. */
@Composable
internal fun GearIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(16.dp)) {
        val stroke = 2.dp.toPx()
        val c = size.width / 2
        val ring = size.width * 0.3f
        drawCircle(color, radius = ring, center = Offset(c, c), style = Stroke(stroke))
        drawCircle(color, radius = size.width * 0.1f, center = Offset(c, c))
        repeat(8) { i ->
            rotate(i * 45f) {
                drawLine(
                    color,
                    Offset(c, c - ring),
                    Offset(c, c - size.width * 0.48f),
                    strokeWidth = stroke * 1.5f,
                    cap = StrokeCap.Butt,
                )
            }
        }
    }
}

/** A number in a filled circle (a badge), drawn rather than a Unicode
 * circled digit, which depends on the font. Ongoing's games on your turn. */
@Composable
internal fun CircledCount(count: Int, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(20.dp)
            .background(MaterialTheme.colorScheme.primary, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            count.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimary,
        )
    }
}

/** The depth reached on the current position, in a small square ("-"
 * without analysis); a click pauses or resumes the engine, as in Lichess's
 * mobile app. Paused, it shows a pause mark instead of the depth. */
@Composable
internal fun DepthBox(depth: Int?, paused: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(4.dp)
    Box(
        Modifier
            .size(30.dp)
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = if (enabled) 1f else 0.38f), shape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (paused) {
            PauseIcon()
        } else {
            Text(
                depth?.toString() ?: "-",
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}

/** Two bars: the engine is paused. */
@Composable
private fun PauseIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(12.dp)) {
        val w = size.width
        val bar = Size(w * 0.3f, w)
        drawRect(color, Offset(w * 0.1f, 0f), bar)
        drawRect(color, Offset(w * 0.6f, 0f), bar)
    }
}

/** "Delete from here": a bin with a lid and handle, drawn like [GearIcon]
 * (same size, stroke and color). */
@Composable
internal fun TrashIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(16.dp)) {
        val w = size.width
        val stroke = 2.dp.toPx()
        // Lid and handle.
        drawLine(color, Offset(w * 0.08f, w * 0.22f), Offset(w * 0.92f, w * 0.22f), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.38f, w * 0.06f), Offset(w * 0.62f, w * 0.06f), stroke, StrokeCap.Round)
        // The bin, slightly narrower at the bottom.
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.2f, w * 0.32f)
            lineTo(w * 0.27f, w * 0.95f)
            lineTo(w * 0.73f, w * 0.95f)
            lineTo(w * 0.8f, w * 0.32f)
        }
        drawPath(path, color, style = Stroke(stroke, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}

/** "3. Bb5" or "3... a6": a move as the PGN writes it. */
private fun moveLabel(node: Node): String {
    // From the position before the move, so custom starts number right too.
    val before = node.parent?.position ?: return ""
    val number = before.fullmoveNumber
    return if (before.sideToMove == Color.WHITE) "$number. ${node.san}" else "$number... ${node.san}"
}

/** In display order, as on the phone: first what is about the position on
 * the board, then the lists of other games. */
private enum class AnalysisTab(val title: String) {
    Pgn("PGN"), Explorer("Explorer"), Explain("Explain"), AllGames("Finished games"), Ongoing("Ongoing games"),
}

/** The right side: tabs at full height. */
// PrimaryTabRow was experimental in some Material 3 releases.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RightSide(state: AnalysisState, modifier: Modifier) {
    var tab by remember { mutableStateOf(AnalysisTab.Pgn) }
    Column(modifier) {
        PrimaryTabRow(selectedTabIndex = tab.ordinal) {
            AnalysisTab.entries.forEach {
                Tab(selected = tab == it, onClick = { tab = it }, text = { Text(it.title) })
            }
        }
        val content = Modifier.fillMaxWidth().weight(1f)
        when (tab) {
            AnalysisTab.Pgn -> PgnText(state, content)
            AnalysisTab.Explain -> ExplainPane(state, content)
            AnalysisTab.Explorer -> ExplorerTab(state, content)
            AnalysisTab.AllGames -> AllGamesTab(state, content)
            AnalysisTab.Ongoing -> OngoingTab(state, content)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PgnText(state: AnalysisState, modifier: Modifier, players: Boolean = false, copyButton: Boolean = true) {
    state.revision
    val tree = state.tree
    val tokens = Pgn.tokens(tree)
    val scroll = rememberScrollState()
    Column(modifier) {
        // Top right: copy the tree's PGN (headers, moves, variations). As with
        // the FEN, the check mark stays until the PGN changes. Share will go
        // next to it, at the Android milestone.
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
                enabled = !state.isLive,
                contentPadding = COMPACT,
            ) { if (copied) CheckIcon() else CopyIcon() }
        }
        // Portrait: the players and the result, which have no strips there.
        if (players) PlayersLine(state, Modifier.fillMaxWidth().padding(start = PADDING, top = 8.dp, end = PADDING))
        val result = if (players) gameEnd(tree) else null
        Box(Modifier.fillMaxWidth().weight(1f)) {
            PgnFlow(state, tokens, tree.current, result, Modifier.fillMaxSize().padding(end = SCROLLBAR_GAP).verticalScroll(scroll).padding(PADDING))
            VerticalScrollbarFor(scroll, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PgnFlow(state: AnalysisState, tokens: List<Pgn.Token>, current: Node, result: String?, modifier: Modifier) {
    // [current] is a parameter, not read from the tree here: navigating
    // leaves the tokens equal, and Compose then skipped this function, so the
    // highlight stayed on the previous move.
    Column(modifier) {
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
                val isCurrent = node === current
                Text(
                    token.text,
                    modifier = Modifier
                        .then(if (isCurrent) Modifier.background(MaterialTheme.colorScheme.primaryContainer) else Modifier)
                        .clickable { state.goTo(node) }
                        .padding(horizontal = 2.dp),
                    fontWeight = if (node.isMainLine) FontWeight.SemiBold else FontWeight.Normal,
                )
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

/**
 * How the running request goes, as Claude Code shows it: a pulsing knight,
 * then what it waits for, or the time and the tokens so far, counting. The
 * model's reasoning is not shown, only counted.
 */
@Composable
private fun ExplainProgress(answer: ExplainAnswer, modifier: Modifier) {
    val sentAt = answer.sentAt
    var seconds by remember(sentAt) { mutableStateOf(sentAt?.elapsedNow()?.inWholeSeconds ?: 0L) }
    LaunchedEffect(sentAt) {
        while (sentAt != null) {
            seconds = sentAt.elapsedNow().inWholeSeconds
            delay(200)
        }
    }
    // Gently: much smaller, a knight is no longer a knight.
    val pulse by rememberInfiniteTransition().animateFloat(
        initialValue = 0.75f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
    )
    Row(
        modifier.padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // The board's own piece; black, to stand out on the light screen.
        Image(
            rememberVectorPainter(pieceIcon(Piece(Color.BLACK, PieceType.KNIGHT))),
            contentDescription = null,
            modifier = Modifier.size(22.dp).scale(pulse),
        )
        Text(
            answer.status ?: answer.progress(seconds),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The explanation of the board's move only: an answer belongs to one move
 * of one tree, and on another move it is not shown (it stays in memory,
 * and returns with its move). One request runs at a time; its Stop shows
 * on every move. The answer is selectable, to copy. */
@Composable
internal fun ExplainPane(state: AnalysisState, modifier: Modifier) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val answer = state.answerHere()
    val running = state.running
    val runningHere = state.runningHere()
    var choosingModel by remember { mutableStateOf(false) }
    Column(modifier.padding(PADDING)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // One row above the answer: room is scarce on a phone. No move
            // either: the answer is always about the move on the board.
            if (running != null) {
                ExplainProgress(running, Modifier.weight(1f).padding(end = 8.dp))
            } else Box(Modifier.weight(1f).padding(end = 8.dp)) {
                // The model that will be asked; a tap changes it. Not
                // without an address to ask.
                if (state.explainUrl.isNotEmpty() && !state.isLive) {
                    ModelMenu(state, choosingModel, onClose = { choosingModel = false })
                    Row(
                        Modifier.clickable { choosingModel = true }.padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            state.explainModel.ifEmpty { "Choose a model" },
                            Modifier.weight(1f, fill = false),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) { DropTriangle() }
                    }
                }
            }
            if (running != null) {
                OutlinedButton(onClick = state::stopExplain) { Text("Stop") }
            } else {
                // Disabled in a live game, and after an answer until asking
                // again can add something: a deeper engine, another model.
                val enabled = state.canExplainHere()
                Button(onClick = state::explain, enabled = enabled) {
                    Text(if (enabled && answer?.complete == true) "Explain again" else "Explain")
                }
                // Not while a request runs: the counter needs the room.
                ShareQuestion(state)
            }
        }
        if (running != null && !runningHere) {
            Text(
                "Wait: the answer for ${running.title} is still arriving.",
                Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = muted,
            )
        }
        Spacer(Modifier.height(4.dp))
        // Never asked: the button above says it all.
        if (answer == null) return@Column
        // While it runs, the row above says it.
        if (!runningHere) answer.status?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = muted) }
        // Who wrote it, only when the model above was changed since.
        if (answer.model != state.explainModel && answer.text.isNotEmpty()) {
            answer.model?.let { Text("Answer by $it", style = MaterialTheme.typography.bodySmall, color = muted) }
        }
        key(answer) {
            // Never scrolled by itself: the answer is read from its start
            // while the rest arrives below. Each answer keeps its own place.
            val scroll = answer.scroll
            Box(Modifier.weight(1f).fillMaxWidth()) {
                SelectionContainer(Modifier.fillMaxSize().padding(end = SCROLLBAR_GAP).verticalScroll(scroll)) {
                    if (answer.text.isNotEmpty()) {
                        // retainState: what is shown stays while the longer
                        // text is parsed; otherwise every token blanks it.
                        // immediate: the first text is there at once, since an
                        // empty first frame would reset the scroll to the top.
                        Markdown(
                            markdownState = rememberMarkdownState(answer.text, retainState = true, immediate = true),
                            typography = explainTypography(),
                        )
                    }
                }
                VerticalScrollbarFor(scroll, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
            }
        }
    }
}

/** The renderer's defaults make a `#` heading as large as a page title;
 * in a side pane, headings stay a step above the body text. */
@Composable
private fun explainTypography() = MaterialTheme.typography.let { t ->
    markdownTypography(
        h1 = t.titleMedium,
        h2 = t.titleSmall,
        h3 = t.titleSmall,
        h4 = t.labelLarge,
        h5 = t.labelLarge,
        h6 = t.labelLarge,
    )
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
