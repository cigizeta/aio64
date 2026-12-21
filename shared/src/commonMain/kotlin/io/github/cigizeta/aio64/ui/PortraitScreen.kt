package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.clickable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.Canvas
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.Pgn
import io.github.cigizeta.aio64.copyToClipboard
import io.github.cigizeta.aio64.supportsDrag
import io.github.cigizeta.aio64.ui.board.Board
import io.github.cigizeta.aio64.ui.board.BoardColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * The portrait layout (phones, tablets held upright), after the analysis
 * screen of Lichess's mobile app: a slim top bar, a horizontal evaluation
 * bar, the board at full width, tabs below it (the engine in a tab of its
 * own), and five buttons at the bottom. A screen of its own, reusing the
 * desktop screen's pieces: first the look is settled, then the two screens
 * are tidied together.
 */

private val TOP_BAR = 48.dp
/** The board's share of the screen width: 87.5%, measured on a screenshot
 * of Lichess's mobile analysis board (807 of 923 pixels). */
private const val BOARD_SHARE = 0.875f

/** The vertical evaluation bar left of the board, as on the desktop. */
private val BAR_WIDTH = 12.dp
private val BAR_GAP = 10.dp
private val BAR_SPACE = BAR_WIDTH + BAR_GAP
private val TAB_ROW = 48.dp
private val BOTTOM_BAR = 56.dp
private val SIDE = 8.dp

/** The least height left to the selected tab's content: the board shrinks
 * below full width rather than leave less. */
private val MIN_CONTENT = 160.dp

/** In display order: first what is about the position on the board, then the
 * lists of other games. */
private enum class PortraitTab {
    Moves, Engine, Explorer, Wikibook, Notes, AskAi, AllGames, Ongoing;

    /** Behind the last slot, the three dots: eight symbols do not fit a
     * phone's width. */
    val inOverflow get() = this == AllGames || this == Ongoing

    /** The engine's place shows the game's controls on a live game. */
    fun title(live: Boolean) = when (this) {
        Moves -> "Moves"
        Engine -> if (live) "Play" else "Engine"
        Explorer -> "Explorer"
        Wikibook -> "Wikibook"
        Notes -> "Notes"
        AskAi -> "Ask AI"
        AllGames -> "Most recent games at this position"
        Ongoing -> "Ongoing games"
    }
}

@Composable
fun PortraitScreen(state: AnalysisState, modifier: Modifier = Modifier) {
    // Read so that every change redraws the screen.
    state.revision
    val tree = state.tree
    val node = tree.current
    val live = state.isLive
    // Saveable: kept while Settings is shown in place of this screen.
    var tab by rememberSaveable { mutableStateOf(PortraitTab.Moves) }
    var boardsOpen by remember { mutableStateOf(false) }
    // Opening a live game shows its controls.
    LaunchedEffect(live) { if (live) tab = PortraitTab.Engine }
    // In Ask AI the keyboard covers the screen's lower part and nothing moves
    // (it jumped, developer) but the question's field, which rises on it. The
    // other tabs make room: the finished games' filter would be covered.
    val room = if (tab == PortraitTab.AskAi) Modifier else Modifier.imePadding()
    val density = LocalDensity.current
    val keyboard = with(density) {
        (WindowInsets.ime.getBottom(density) - WindowInsets.navigationBars.getBottom(density)).coerceAtLeast(0).toDp()
    }
    val writing = tab == PortraitTab.AskAi && state.typing && keyboard > BOTTOM_BAR
    // Closing the keyboard leaves the focus, and a blinking cursor, in the
    // field: it ends the typing too.
    val focus = LocalFocusManager.current
    val keyboardOpen = keyboard > 0.dp
    LaunchedEffect(keyboardOpen) { if (!keyboardOpen && state.typing) focus.clearFocus() }

    BoxWithConstraints(modifier.fillMaxSize().then(room)) {
        val fixed = TOP_BAR + SIDE * 2 + TAB_ROW + BOTTOM_BAR + MIN_CONTENT
        // As wide a share of the screen as the board in Lichess's mobile
        // analysis; the bar, its gap and the margins fit in the rest.
        val boardSize = minOf(maxWidth * BOARD_SHARE, maxWidth - SIDE * 2 - BAR_SPACE, maxHeight - fixed)
            .coerceAtLeast(200.dp)
        val boardRow = Modifier.width(boardSize + BAR_SPACE)
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            // A tinted strip, so the top bar reads as a bar.
            TreeRow(
                state,
                Modifier
                    .fillMaxWidth()
                    .height(TOP_BAR)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 4.dp),
                selectorOnly = true,
                onOpenList = { boardsOpen = true },
            )
            Spacer(Modifier.height(SIDE))
            // No player strips above and below the board (developer: they
            // had no good place in portrait).
            Row(boardRow) {
                // As on the desktop: no bar on a live game, its room kept.
                if (live) {
                    Spacer(Modifier.width(BAR_SPACE))
                } else {
                    EvalBar(state, Modifier.width(BAR_WIDTH).height(boardSize), dimWhenPaused = false)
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
                    colors = if (state.inPlayMode) BoardColors.Play else BoardColors.Analysis,
                )
            }
            Spacer(Modifier.height(SIDE))
            // Under the risen field only their tops would show.
            val tabs = Modifier.fillMaxWidth().height(TAB_ROW).alpha(if (writing) 0f else 1f)
            val select = { it: PortraitTab ->
                // The open tab's own symbol too: a way out of the field.
                focus.clearFocus()
                tab = it
            }
            PortraitTabs(state, tab, live, onSelect = select, tabs)
            // The tab's area always takes the rest of the height, so the
            // bottom bar stays at the bottom even when a tab draws nothing
            // (All Games without a games database).
            Box(Modifier.fillMaxWidth().weight(1f)) {
                val content = Modifier.fillMaxSize()
                when (tab) {
                    PortraitTab.Moves -> PgnText(state, content, players = true, copyButton = false, onNote = { select(PortraitTab.Notes) })
                    PortraitTab.Notes -> NotesTab(state, content)
                    PortraitTab.Engine -> EngineTab(state, content)
                    PortraitTab.Explorer -> ExplorerTab(state, content)
                    PortraitTab.Wikibook -> WikibookTab(state, content)
                    // Only the games at the board's position; the search
                    // with filters is a ☰ item of its own (to come).
                    PortraitTab.AllGames -> GamesAtTab(state, content)
                    PortraitTab.Ongoing -> OngoingTab(state, content)
                    PortraitTab.AskAi -> AskMessage(state, content)
                }
            }
            // Tinted like the top bar, so both read as bars.
            BottomBar(
                state,
                Modifier.fillMaxWidth().height(BOTTOM_BAR).background(MaterialTheme.colorScheme.surfaceVariant),
            )
        }
        // Over the rest: it fills the tab's area, or stands on the keyboard.
        if (tab == PortraitTab.AskAi) {
            val area = maxHeight - TOP_BAR - SIDE * 2 - boardSize - TAB_ROW - BOTTOM_BAR
            // As tall on the keyboard (developer: the same lines in view), at
            // the price of the board's lower part.
            AskField(
                state,
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (writing) keyboard else BOTTOM_BAR)
                    .fillMaxWidth()
                    .height(area),
                cursor = keyboardOpen,
            )
        }
        // Over everything, above the keyboard: the board steps aside while a
        // note is written.
        val notes = state.notes
        if (tab == PortraitTab.Notes && notes?.editing != null) {
            NoteEditor(notes, keyboardOpen, Modifier.fillMaxSize())
        }
    }

    if (boardsOpen) BoardsDialog(state, onClose = { boardsOpen = false })
    state.notes?.let { NoteDialogs(it) }
    ScreenDialogs(state)
}

/** The portrait dialogs' frame: centered, rounded, tinted, [DIALOG_SHARE]
 * of the screen's width, its content scrolling when too tall. */
@Composable
private fun PortraitDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            Modifier.fillMaxWidth(DIALOG_SHARE),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp)) { content() }
        }
    }
}

/**
 * The boards, from the top bar's triangle: in the dropdown's groups (the
 * live game, analyses, finished games), the board shown in bold; tap one
 * to show it. New board and Close this board at the bottom: everything
 * about boards where the boards are, as + and × sit by the selector on
 * the desktop.
 */
@Composable
private fun BoardsDialog(state: AnalysisState, onClose: () -> Unit) {
    state.revision
    val trees = state.trees
    var confirmClose by remember { mutableStateOf(false) }
    PortraitDialog(onClose) {
        // New and Close first, as menu lines with their symbols; then the boards.
        DropdownMenuItem(
            modifier = MENU_ITEM,
            contentPadding = MENU_PADDING,
            text = { Text("New board") },
            leadingIcon = { CrossIcon(rotated = false) },
            onClick = {
                state.open(GameTree())
                onClose()
            },
        )
        DropdownMenuItem(
            modifier = MENU_ITEM,
            contentPadding = MENU_PADDING,
            text = { Text("Close board") },
            leadingIcon = { CrossIcon(rotated = true) },
            enabled = trees.canClose,
            onClick = { confirmClose = true },
        )
        MenuRule()
        val order = trees.menuOrder()
        order.forEachIndexed { at, i ->
            if (at > 0 && trees.menuSection(order[at - 1]) != trees.menuSection(i)) MenuRule()
            DropdownMenuItem(
                modifier = MENU_ITEM,
                contentPadding = MENU_PADDING,
                text = {
                    Text(trees.label(i), fontWeight = if (i == trees.currentIndex) FontWeight.Bold else FontWeight.Normal)
                },
                onClick = {
                    state.selectTree(i)
                    onClose()
                },
            )
        }
    }
    // Over the list. Once a board is closed, the list goes too: the board
    // that takes its place is shown at once (Cancel leaves the list open).
    if (confirmClose) CloseBoardDialog(state, onClose = { confirmClose = false }, onClosed = onClose)
}

/** Symbols, not words: seven text labels do not fit a phone's width (as in
 * Lichess's app). Drawn by hand like the app's other icons. */
// PrimaryTabRow was experimental in some Material 3 releases.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PortraitTabs(
    state: AnalysisState,
    tab: PortraitTab,
    live: Boolean,
    onSelect: (PortraitTab) -> Unit,
    modifier: Modifier,
) {
    val slots = PortraitTab.entries.filterNot { it.inOverflow }
    val selected = if (tab.inOverflow) slots.size else slots.indexOf(tab)
    // Material's own indicator did not show on the phone: ours is drawn with
    // the symbol, below it.
    PrimaryTabRow(selectedTabIndex = selected, modifier = modifier, indicator = {}) {
        slots.forEach {
            // The names stay, for screen readers.
            Tab(
                selected = tab == it,
                // The Engine tab, tapped again once shown, pauses or resumes
                // the engine (its chip shows which).
                onClick = {
                    if (it == PortraitTab.Engine && tab == it && !live) state.toggleEnginePause() else onSelect(it)
                },
                modifier = Modifier.semantics { contentDescription = it.title(live) },
                icon = {
                    val color = LocalContentColor.current
                    Box(if (tab == it) Modifier.drawBehind { underline(color) } else Modifier) {
                        when {
                            it == PortraitTab.Engine && !live -> EngineTabIcon(state)
                            it == PortraitTab.Notes -> NotesTabIcon(state)
                            else -> TabIcon(it, live)
                        }
                    }
                },
            )
        }
        OverflowSlot(tab, live, onSelect)
    }
}

/**
 * The last slot: the tabs that do not fit the screen (developer: it stands
 * for all of them, not for the last one used). Three dots side by side, not
 * stacked like an app menu's. A tap always opens their list, symbols only
 * (the shown one underlined); the line under the dots only while one of
 * them is shown.
 */
@Composable
private fun OverflowSlot(tab: PortraitTab, live: Boolean, onSelect: (PortraitTab) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Tab(
        selected = tab.inOverflow,
        onClick = { open = true },
        modifier = Modifier.semantics { contentDescription = "More tabs" },
        icon = {
            val color = LocalContentColor.current
            Box(if (tab.inOverflow) Modifier.drawBehind { underline(color) } else Modifier) {
                Canvas(Modifier.size(24.dp)) {
                    val w = size.width
                    listOf(0.2f, 0.5f, 0.8f).forEach { x -> drawCircle(color, w * 0.09f, Offset(w * x, w / 2)) }
                }
            }
            DropdownMenu(open, onDismissRequest = { open = false }) {
                // Symbols only, as the tab row (developer); the shown one
                // underlined as there; the names for screen readers.
                // Square buttons, not menu items: those are at least 112 dp
                // wide, empty space around one symbol (developer).
                PortraitTab.entries.filter { it.inOverflow }.forEach {
                    Box(
                        Modifier
                            .size(56.dp)
                            .clickable(role = Role.Tab) {
                                open = false
                                onSelect(it)
                            }
                            .semantics { contentDescription = it.title(live) },
                        contentAlignment = Alignment.Center,
                    ) {
                        CompositionLocalProvider(LocalContentColor provides color) {
                            Box(if (tab == it) Modifier.drawBehind { underline(color) } else Modifier) { TabIcon(it, live) }
                        }
                    }
                }
            }
        },
    )
}

/** The note symbol, with a dot when the board's position has a note. */
@Composable
private fun NotesTabIcon(state: AnalysisState) {
    state.revision
    val dot = state.hasNote()
    val color = LocalContentColor.current
    Box {
        NoteIcon()
        if (dot) {
            Canvas(Modifier.size(7.dp).align(Alignment.TopEnd).offset(x = 4.dp, y = (-2).dp)) {
                drawCircle(color)
            }
        }
    }
}

/** The shown tab's mark, in the symbols' own color. Measured from the symbol's center, so that it stays
 * at one height and width though the engine's chip is larger than the rest. */
private fun DrawScope.underline(color: Color) {
    val half = 16.dp.toPx()
    val y = center.y + 20.5.dp.toPx()
    drawLine(color,Offset(center.x - half, y), Offset(center.x + half, y), 3.dp.toPx(), StrokeCap.Round)
}

/**
 * The Engine tab's chip, showing the engine at work from any tab (as
 * Lichess's app does): the depth reached for the board's position inside
 * it, pause bars while paused, empty with no result or no engine.
 */
@Composable
private fun EngineTabIcon(state: AnalysisState) {
    // The board's move is not observable by itself.
    state.revision
    val depth = state.resultFor(state.tree.current.position.fen)?.depth
    val paused = state.enginePaused
    val color = LocalContentColor.current
    Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val stroke = w * 0.07f
            // A larger body than the plain chip's, so two digits fit.
            drawRoundRect(color, Offset(w * 0.14f, w * 0.14f), Size(w * 0.72f, w * 0.72f), CornerRadius(w * 0.08f), style = Stroke(stroke))
            listOf(0.35f, 0.5f, 0.65f).forEach { p ->
                drawLine(color, Offset(w * p, 0f), Offset(w * p, w * 0.14f), stroke)
                drawLine(color, Offset(w * p, w * 0.86f), Offset(w * p, w), stroke)
                drawLine(color, Offset(0f, w * p), Offset(w * 0.14f, w * p), stroke)
                drawLine(color, Offset(w * 0.86f, w * p), Offset(w, w * p), stroke)
            }
            if (paused) {
                drawRect(color, Offset(w * 0.38f, w * 0.36f), Size(w * 0.08f, w * 0.28f))
                drawRect(color, Offset(w * 0.54f, w * 0.36f), Size(w * 0.08f, w * 0.28f))
            }
        }
        if (!paused && depth != null) {
            Text(
                // Three digits do not fit; the Engine tab shows the real depth.
                minOf(depth, 99).toString(),
                color = color,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TabIcon(tab: PortraitTab, live: Boolean) {
    val color = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val w = size.width
        val stroke = w * 0.085f
        val line = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (tab) {
            // "e4" in calligraphy, a move as written by hand. (A pencil
            // suggested that comments can be written; lines of text looked
            // too much like the ☰ menu; plain letters looked like text.) As
            // with a broad nib held at 40 degrees: a thin line drawn many
            // times side by side along the nib's edge, so that strokes going
            // up to the right are thin and those going down are thick.
            PortraitTab.Moves -> {
                val thin = Stroke(w * 0.04f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val letters = Path().apply {
                    // The e in one stroke: the loop, then the tail going up.
                    moveTo(w * 0.09f, w * 0.64f)
                    cubicTo(w * 0.26f, w * 0.64f, w * 0.42f, w * 0.56f, w * 0.4f, w * 0.45f)
                    cubicTo(w * 0.38f, w * 0.34f, w * 0.24f, w * 0.35f, w * 0.16f, w * 0.46f)
                    cubicTo(w * 0.04f, w * 0.62f, w * 0.08f, w * 0.82f, w * 0.24f, w * 0.82f)
                    cubicTo(w * 0.33f, w * 0.82f, w * 0.39f, w * 0.77f, w * 0.44f, w * 0.7f)
                    // The 4, open at the top: the angle, then the slanted stem.
                    moveTo(w * 0.77f, w * 0.18f)
                    quadraticTo(w * 0.7f, w * 0.44f, w * 0.56f, w * 0.63f)
                    cubicTo(w * 0.68f, w * 0.58f, w * 0.82f, w * 0.67f, w * 0.96f, w * 0.6f)
                    moveTo(w * 0.89f, w * 0.38f)
                    lineTo(w * 0.79f, w * 0.82f)
                }
                for (i in -4..4) {
                    val along = w * 0.045f * i / 4
                    translate(along * 0.77f, -along * 0.64f) { drawPath(letters, color, style = thin) }
                }
            }
            PortraitTab.Engine -> if (live) {
                // Play: a triangle in a circle.
                drawCircle(color, w * 0.42f, Offset(w / 2, w / 2), style = line)
                val play = Path().apply {
                    moveTo(w * 0.4f, w * 0.3f)
                    lineTo(w * 0.72f, w * 0.5f)
                    lineTo(w * 0.4f, w * 0.7f)
                    close()
                }
                drawPath(play, color)
            }
            // (Not live: the chip with the depth, EngineTabIcon.)
            // An open book, as book moves are marked: two pages from the
            // spine, their outer edges sagging a little, as an opened book's do.
            PortraitTab.Explorer -> {
                listOf(-1f, 1f).forEach { side ->
                    fun x(f: Float) = w * (0.5f + side * f)
                    val page = Path().apply {
                        moveTo(x(0f), w * 0.3f)
                        quadraticTo(x(0.2f), w * 0.18f, x(0.42f), w * 0.24f)
                        lineTo(x(0.42f), w * 0.8f)
                        quadraticTo(x(0.2f), w * 0.74f, x(0f), w * 0.86f)
                        close()
                    }
                    drawPath(page, color, style = line)
                }
            }
            // (Drawn by NoteIcon, shared with the mark after a move.)
            PortraitTab.Notes -> {}
            // A W with serifs, as a printed letter.
            PortraitTab.Wikibook -> {
                val top = w * 0.2f
                val bottom = w * 0.82f
                val letter = Path().apply {
                    moveTo(w * 0.14f, top)
                    lineTo(w * 0.32f, bottom)
                    lineTo(w * 0.5f, top)
                    lineTo(w * 0.68f, bottom)
                    lineTo(w * 0.86f, top)
                }
                drawPath(letter, color, style = line)
                listOf(0.14f, 0.5f, 0.86f).forEach { x ->
                    drawLine(color, Offset(w * (x - 0.09f), top), Offset(w * (x + 0.09f), top), stroke, StrokeCap.Round)
                }
            }
            // A database: a cylinder, its top and two bands.
            PortraitTab.AllGames -> {
                val left = w * 0.18f
                val right = w * 0.82f
                val rim = w * 0.22f
                drawOval(color, Offset(left, w * 0.1f), Size(right - left, rim), style = line)
                drawLine(color, Offset(left, w * 0.21f), Offset(left, w * 0.79f), stroke)
                drawLine(color, Offset(right, w * 0.21f), Offset(right, w * 0.79f), stroke)
                listOf(0.5f, 0.79f).forEach { y ->
                    drawArc(color, 0f, 180f, false, Offset(left, w * y - rim / 2), Size(right - left, rim), style = line)
                }
            }
            // The back of a postcard, as correspondence chess was played: the
            // middle line, the stamp (filled, to show when small) and the
            // address. The message's half stays empty, or it gets crowded.
            PortraitTab.Ongoing -> {
                drawRoundRect(color, Offset(w * 0.05f, w * 0.18f), Size(w * 0.9f, w * 0.64f), CornerRadius(w * 0.06f), style = line)
                drawLine(color, Offset(w * 0.47f, w * 0.32f), Offset(w * 0.47f, w * 0.68f), stroke, StrokeCap.Round)
                drawRect(color, Offset(w * 0.66f, w * 0.29f), Size(w * 0.17f, w * 0.19f))
                listOf(0.58f, 0.7f).forEach { y ->
                    drawLine(color, Offset(w * 0.6f, w * y), Offset(w * 0.82f, w * y), w * 0.06f, StrokeCap.Round)
                }
            }
            // A robot's head: antenna, ears, eyes. (A speech bubble looked
            // like a chat, sparkles like Gemini's logo.) Wide and round, not
            // to be taken for the engine's chip.
            PortraitTab.AskAi -> {
                drawRoundRect(color, Offset(w * 0.15f, w * 0.32f), Size(w * 0.7f, w * 0.54f), CornerRadius(w * 0.18f), style = line)
                drawLine(color, Offset(w * 0.5f, w * 0.32f), Offset(w * 0.5f, w * 0.16f), stroke)
                drawCircle(color, w * 0.08f, Offset(w * 0.5f, w * 0.12f))
                listOf(0.03f, 0.97f).forEach { x ->
                    drawLine(color, Offset(w * x, w * 0.52f), Offset(w * x, w * 0.68f), stroke, StrokeCap.Round)
                }
                listOf(0.36f, 0.64f).forEach { x -> drawCircle(color, w * 0.075f, Offset(w * x, w * 0.58f)) }
            }
        }
    }
}

/** All the engine's lines, two rows each; on a live game, the game's
 * controls instead. */
@Composable
private fun EngineTab(state: AnalysisState, modifier: Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
        // The depth and the pause are on the tab's chip.
        if (state.isLive) {
            // Play: the clocks first, seen while deciding the move.
            LiveClocks(state, Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
        }
        EngineLines(state, Modifier.fillMaxWidth(), full = true)
    }
}

/** Exactly five buttons: ☰, then |<, <, >, >|, each a fifth of the width. */
@Composable
private fun BottomBar(state: AnalysisState, modifier: Modifier) {
    // Read so that every move redraws the bar: which arrows are enabled
    // depends on the board's move (the tree itself is not observable).
    state.revision
    val node = state.tree.current
    val fill = Modifier.fillMaxHeight()
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { PortraitMenu(state) }
        // Drawn, not the characters |< < > >|, which were thinner than ☰.
        TextButton(onClick = state::first, enabled = node.parent != null, modifier = fill.weight(1f), contentPadding = NO_PADDING) {
            ArrowIcon(forward = false, toEnd = true)
        }
        TextButton(onClick = state::back, enabled = node.parent != null, modifier = fill.weight(1f), contentPadding = NO_PADDING) {
            ArrowIcon(forward = false, toEnd = false)
        }
        TextButton(onClick = state::forward, enabled = node.children.isNotEmpty(), modifier = fill.weight(1f), contentPadding = NO_PADDING) {
            ArrowIcon(forward = true, toEnd = false)
        }
        TextButton(onClick = state::last, enabled = node.children.isNotEmpty(), modifier = fill.weight(1f), contentPadding = NO_PADDING) {
            ArrowIcon(forward = true, toEnd = true)
        }
    }
}

private val NO_PADDING = PaddingValues(0.dp)

/**
 * A navigation arrow: a chevron pointing [forward] or back; [toEnd] adds a
 * bar at its tip (to the first or the last move). The same size and stroke
 * as ☰'s three lines, in the button's color (grey when disabled).
 */
@Composable
private fun ArrowIcon(forward: Boolean, toEnd: Boolean) {
    val color = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val w = size.width
        val stroke = 2.5.dp.toPx()
        val dir = if (forward) 1f else -1f
        val c = w / 2
        // The chevron, shifted away from the bar so the pair stays centered.
        val shift = if (toEnd) -dir * w * 0.08f else 0f
        val tip = c + dir * w * 0.14f + shift
        val back = c - dir * w * 0.14f + shift
        drawLine(color, Offset(back, w * 0.22f), Offset(tip, w / 2), stroke, StrokeCap.Round)
        drawLine(color, Offset(tip, w / 2), Offset(back, w * 0.78f), stroke, StrokeCap.Round)
        if (toEnd) {
            val bar = tip + dir * w * 0.14f
            drawLine(color, Offset(bar, w * 0.22f), Offset(bar, w * 0.78f), stroke, StrokeCap.Round)
        }
    }
}

/** Portrait dialogs' width (the ☰ menu, About), as a share of the
 * screen's: one width for all (developer). */
private const val DIALOG_SHARE = 0.75f

/** The ☰ dialog's items: all as wide as the dialog. */
private val MENU_ITEM = Modifier.fillMaxWidth()

/** A little more margin than a dropdown's 12dp. */
private val MENU_PADDING = PaddingValues(horizontal = 20.dp)

/**
 * ☰: everything that is not stepping through the moves, in groups: this
 * board (flip, game review); line (raise, delete); clipboard (copy PGN,
 * share PGN, copy FEN, paste); games and notes (sync games, search games,
 * search notes); app (find player, settings, about). Every planned item is
 * listed (developer): those not done yet say so when tapped.
 */
@Composable
private fun PortraitMenu(state: AnalysisState) {
    val live = state.isLive
    var open by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var paste by remember { mutableStateOf(false) }
    var find by remember { mutableStateOf(false) }
    var about by remember { mutableStateOf(false) }
    var sync by remember { mutableStateOf(false) }
    fun pick(action: () -> Unit) {
        open = false
        action()
    }
    Box {
        TextButton(onClick = { open = true }, modifier = Modifier.fillMaxHeight(), contentPadding = NO_PADDING) {
            Text("☰", style = MaterialTheme.typography.titleLarge)
        }
    }
    // A centered dialog with rounded corners (developer), not a dropdown.
    if (open) PortraitDialog(onDismiss = { open = false }) {
            // New board and Close board are in the boards dialog (the top
            // bar's triangle), where the boards are.
            // This board.
            DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING, text = { Text("Flip board") }, leadingIcon = { FlipIcon() }, onClick = { pick(state::flip) })
            // No review while a live game runs.
            DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING,
                text = { Text("Game review") },
                leadingIcon = { ReviewIcon() },
                enabled = !live,
                onClick = { pick { state.notice = "Game review is not implemented yet." } },
            )
            MenuRule()
            // Line: both change the tree; neither on a live game, neither
            // touching a played game's own moves.
            DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING,
                text = { Text("Raise line") },
                leadingIcon = { RaiseIcon() },
                enabled = state.canRaiseHere(),
                onClick = { pick(state::raiseHere) },
            )
            DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING,
                text = { Text("Delete from here") },
                leadingIcon = { TrashIcon() },
                enabled = state.canDeleteHere(),
                onClick = { pick { confirmDelete = true } },
            )
            MenuRule()
            // Clipboard. Never in a live game: one tap from an outside engine.
            DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING,
                text = { Text("Copy PGN") },
                leadingIcon = { CopyIcon() },
                enabled = !live,
                onClick = { pick { copyToClipboard(Pgn.write(state.tree)) } },
            )
            // To replace Copy PGN once it works.
            DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING,
                text = { Text("Share PGN") },
                leadingIcon = { ShareIcon() },
                enabled = !live,
                onClick = { pick { state.notice = "Share PGN is not implemented yet." } },
            )
            DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING,
                text = { Text("Copy FEN") },
                leadingIcon = { CopyIcon() },
                enabled = !live,
                onClick = { pick { copyToClipboard(state.tree.current.position.fen) } },
            )
            DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING,
                text = { Text("Paste PGN or FEN") },
                leadingIcon = { PasteIcon() },
                enabled = !live,
                onClick = { pick { if (state.canPaste()) paste = true } },
            )
            MenuRule()
            // Games and notes.
            DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING,
                text = { Text("Sync games") },
                leadingIcon = { SyncIcon() },
                onClick = { pick { sync = true } },
            )
            DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING,
                text = { Text("Search games") },
                leadingIcon = { MagnifierIcon() },
                onClick = { pick { state.notice = "Search games is not implemented yet." } },
            )
            DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING,
                text = { Text("Search notes") },
                leadingIcon = { MagnifierIcon() },
                onClick = { pick { state.notice = "Search notes is not implemented yet." } },
            )
            MenuRule()
            // App.
            DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING, text = { Text("Find player") }, leadingIcon = { MagnifierIcon() }, onClick = { pick { find = true } })
            DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING, text = { Text("Settings") }, leadingIcon = { GearIcon() }, onClick = { pick { state.settingsOpen = true } })
            DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING, text = { Text("About") }, leadingIcon = { InfoIcon() }, onClick = { pick { about = true } })
    }
    if (confirmDelete) DeleteDialog(state, onClose = { confirmDelete = false })
    if (paste) PasteDialog(onOpen = state::paste, onClose = { paste = false })
    if (find) FindPlayerDialog(state, onClose = { find = false })
    if (about) AboutDialog(onClose = { about = false }, widthShare = DIALOG_SHARE)
    if (sync) SyncGamesDialog(state, onClose = { sync = false })
}

/** "Sync games": two arcs, each ending in an arrowhead, chasing each other
 * round a circle. Same size and stroke as the other menu icons. */
@Composable
private fun SyncIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(16.dp)) {
        val w = size.width
        val stroke = 2.dp.toPx()
        val r = w * 0.36f
        val c = Offset(w / 2, w / 2)
        val box = Size(r * 2, r * 2)
        val topLeft = Offset(c.x - r, c.y - r)
        // Upper arc from the left round to the right, lower arc back.
        drawArc(color, 200f, 130f, false, topLeft, box, style = Stroke(stroke, cap = StrokeCap.Round))
        drawArc(color, 20f, 130f, false, topLeft, box, style = Stroke(stroke, cap = StrokeCap.Round))
        // Arrowheads at the arcs' ends (330° and 150°), pointing on round.
        listOf(330f, 150f).forEach { deg ->
            val a = deg * PI.toFloat() / 180f
            val tip = Offset(c.x + r * cos(a), c.y + r * sin(a))
            // Angles grow clockwise: back along the arc is (sin, -cos);
            // the wings lean out and in from it, by the radius (cos, sin).
            val back = Offset(sin(a), -cos(a))
            val out = Offset(cos(a), sin(a))
            val head = w * 0.16f
            drawLine(color, tip, tip + (back + out) * head, stroke, StrokeCap.Round)
            drawLine(color, tip, tip + (back - out) * head, stroke, StrokeCap.Round)
        }
    }
}

/** "Share": three dots joined by two lines, the usual share symbol. */
@Composable
private fun ShareIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(16.dp)) {
        val w = size.width
        val stroke = 1.6.dp.toPx()
        val left = Offset(w * 0.22f, w / 2)
        val top = Offset(w * 0.78f, w * 0.18f)
        val bottom = Offset(w * 0.78f, w * 0.82f)
        drawLine(color, left, top, stroke)
        drawLine(color, left, bottom, stroke)
        listOf(left, top, bottom).forEach { drawCircle(color, w * 0.15f, it) }
    }
}

/** "Flip board": an up arrow and a down arrow side by side, drawn like the
 * other menu icons (the ⇅ character was barely visible). */
@Composable
private fun FlipIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(16.dp)) {
        val stroke = 2.dp.toPx()
        val w = size.width
        val head = w * 0.22f
        // Up on the left, down on the right.
        listOf(w * 0.3f to true, w * 0.7f to false).forEach { (x, up) ->
            val tip = if (up) stroke / 2 else w - stroke / 2
            val tail = if (up) w - stroke / 2 else stroke / 2
            val back = if (up) tip + head else tip - head
            drawLine(color, Offset(x, tail), Offset(x, tip), stroke, StrokeCap.Round)
            drawLine(color, Offset(x, tip), Offset(x - head, back), stroke, StrokeCap.Round)
            drawLine(color, Offset(x, tip), Offset(x + head, back), stroke, StrokeCap.Round)
        }
    }
}

/** "Raise line": an arrow pointing up over a short bar, the line moving
 * up a place. Same size and stroke as the other menu icons. */
@Composable
private fun RaiseIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(16.dp)) {
        val stroke = 2.dp.toPx()
        val w = size.width
        val c = w / 2
        drawLine(color, Offset(c, w * 0.72f), Offset(c, stroke / 2), stroke, StrokeCap.Round)
        drawLine(color, Offset(c, stroke / 2), Offset(c - w * 0.28f, w * 0.3f), stroke, StrokeCap.Round)
        drawLine(color, Offset(c, stroke / 2), Offset(c + w * 0.28f, w * 0.3f), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.15f, w - stroke / 2), Offset(w * 0.85f, w - stroke / 2), stroke, StrokeCap.Round)
    }
}

@Composable
private fun MenuRule() {
    HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
}
