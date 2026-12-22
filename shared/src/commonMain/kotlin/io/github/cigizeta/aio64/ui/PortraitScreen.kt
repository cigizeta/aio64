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
import androidx.compose.foundation.layout.wrapContentSize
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
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.cigizeta.aio64.chess.Pgn
import io.github.cigizeta.aio64.copyToClipboard
import io.github.cigizeta.aio64.softKeyboard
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
internal val BOTTOM_BAR = 56.dp
private val SIDE = 8.dp

/** Landscape: the least width left right of the board, for the symbols
 * line and its panel. */
private val RIGHT_MIN = 360.dp

/** The least height left to the selected tab's content: the board shrinks
 * below full width rather than leave less. */
private val MIN_CONTENT = 160.dp

/** In display order. Ongoing games are not a tab here: they are a bottom
 * tab, with their own screen. Nor are the games at the board's position:
 * tapping one had no good default, it was dropped (developer, 2026-12-22). */
enum class PortraitTab {
    Moves, Engine, Explorer, Wikibook, Notes, AskAi;

    /** Kept on the play screen: books and your own notes are fair in
     * correspondence; the engine and AI are not shown there. */
    val inPlay get() = this == Moves || this == Explorer || this == Wikibook || this == Notes

    fun title() = when (this) {
        Moves -> "Moves"
        Engine -> "Engine"
        Explorer -> "Explorer"
        Wikibook -> "Wikibook"
        Notes -> "Notes"
        AskAi -> "Ask AI"
    }
}

@Composable
fun PortraitScreen(
    state: AnalysisState,
    modifier: Modifier = Modifier,
    /** The board screen turned for a wide window (LandscapeScreen): the
     * board on the left, the symbols line and panel on its right. */
    landscape: Boolean = false,
) {
    // Read so that every change redraws the screen.
    state.revision
    val tree = state.tree
    val node = tree.current
    val live = state.isLive
    val ongoing = state.ongoingShown
    // Saveable: kept while Settings is shown in place of this screen. The
    // analysis boards keep their last tab; the playing board always opens on
    // the moves, where the game's status and a draw offer are (developer).
    // Starts from the state's, which the desktop's session restores.
    var analysisTab by rememberSaveable { mutableStateOf(state.analysisTab) }
    SideEffect { state.analysisTab = analysisTab }
    var playTab by remember(live, ongoing, state.finishedShown) { mutableStateOf(PortraitTab.Moves) }
    // Notes left open on a game shows Moves on an analysis, which has none.
    val tab = (if (live) playTab else analysisTab)
        .let { if (it == PortraitTab.Notes && state.noteGame == null) PortraitTab.Moves else it }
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
    // The desktop's keyboard is always there: the cursor shows and the
    // focus stays as in any desktop field.
    val keyboardOpen = !softKeyboard || keyboard > 0.dp
    LaunchedEffect(keyboardOpen) { if (!keyboardOpen && state.typing) focus.clearFocus() }

    // A tinted strip, so the top bar reads as a bar.
    val topBar = Modifier
        .fillMaxWidth()
        .height(TOP_BAR)
        .background(MaterialTheme.colorScheme.surfaceVariant)
        .padding(horizontal = 4.dp)

    // A bottom tab (Finished, Ongoing, More) in place of the board, the
    // tabs at the bottom; the board, its own bottom bar, has none.
    if (!state.boardShown) {
        Column(modifier.fillMaxSize()) {
            HomeContent(state, Modifier.fillMaxWidth().weight(1f))
            HomeTabs(state, ongoingTitle(state).second)
        }
        ScreenDialogs(state)
        return
    }

    BoxWithConstraints(modifier.fillMaxSize().then(room)) {
        // The play screen keeps the analysis layout, so the board and the
        // symbols line stay where they are on an analysis board.
        val fixed = TOP_BAR + SIDE * 2 + TAB_ROW + BOTTOM_BAR + MIN_CONTENT
        // As wide a share of the screen as the board in Lichess's mobile
        // analysis; the bar, its gap and the margins fit in the rest.
        // Landscape: as tall as the room between the bars, leaving the
        // symbols line and its panel at least RIGHT_MIN on the right.
        val boardSize = if (landscape) {
            // Margins above and below the board, and below the bar under it.
            minOf(maxHeight - TOP_BAR - BOTTOM_BAR - SIDE * 3, maxWidth - SIDE * 2 - BAR_SPACE - RIGHT_MIN)
        } else {
            minOf(maxWidth * BOARD_SHARE, maxWidth - SIDE * 2 - BAR_SPACE, maxHeight - fixed)
        }.coerceAtLeast(200.dp)
        // The play screen has no evaluation bar: its place stays empty.
        val boardRow = Modifier.width(boardSize + BAR_SPACE)
        val title = when {
            live -> state.trees.label(state.trees.currentIndex)
            // A finished game: its players (developer, 2026-12-22).
            state.noteGame != null -> playersTitle(tree.headers)
            else -> "Analysis"
        }
        val boardWithBar: @Composable () -> Unit = {
            Row(boardRow) {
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
        }
        // Under the risen field only their tops would show.
        val tabs = Modifier.fillMaxWidth().height(TAB_ROW).alpha(if (writing) 0f else 1f)
        val select = { it: PortraitTab ->
            // The open tab's own symbol too: a way out of the field.
            focus.clearFocus()
            if (live) playTab = it else analysisTab = it
        }
        // The tab's area: the open tab, or what must be answered first.
        val panel: @Composable (Modifier) -> Unit = { area ->
            Box(area) {
                val content = Modifier.fillMaxSize()
                // A move made on the playing board: the tab's area empties to
                // Take back and Send alone, one of them must be pressed
                // (developer).
                val pending = state.pendingMove.takeIf { live }
                // The opponent's draw offer, the same way: Decline and Accept
                // alone, one of them must be pressed.
                val offer = live && pending == null && !state.liveIsOver() && state.opponentOffersDraw()
                if (pending != null) {
                    PendingMove(state, pending.san.orEmpty(), content)
                } else if (offer) {
                    DrawOffer(state, content)
                } else when (tab) {
                    // The play screen: the game's status (and a draw offer)
                    // heads the moves.
                    PortraitTab.Moves -> PgnText(
                        state,
                        content,
                        players = true,
                        copyButton = false,
                        header = { if (live) PlayStatus(state, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) },
                    )
                    PortraitTab.Notes -> NotesTab(state, content)
                    PortraitTab.Engine -> EngineTab(state, content)
                    PortraitTab.Explorer -> ExplorerTab(state, content)
                    PortraitTab.Wikibook -> WikibookTab(state, content)
                    PortraitTab.AskAi -> AskMessage(state, content)
                }
                // The play screen's ☰: a centered dialog.
                // Its dialogs are kept here: the card closes as they open.
                var sync by remember { mutableStateOf(false) }
                if (live && state.playCardOpen && pending == null && !offer) {
                    PlayCard(state, onSync = { sync = true }, onAbout = { state.aboutOpen = true })
                }
                if (sync) SyncGamesDialog(state, onClose = { sync = false })
            }
        }
        // Tinted like the top bar, so both read as bars.
        val bar = Modifier.fillMaxWidth().height(BOTTOM_BAR).background(MaterialTheme.colorScheme.surfaceVariant)
        if (landscape) {
            // The portrait parts turned: the board on the left, as tall as
            // the bars allow; the symbols line and its panel on the right
            // (developer, 2026-12-22).
            val rightWidth = maxWidth - SIDE * 2 - boardSize - BAR_SPACE
            Column(Modifier.fillMaxSize()) {
                PortraitTitle(topBar, title, icon = if (live) ({ PlayingIcon() }) else null, onBack = { state.portraitBack() })
                Row(Modifier.fillMaxWidth().weight(1f)) {
                    // The bottom bar's buttons act on the board: they stay
                    // under it, the panel runs down to the bottom
                    // (developer, 2026-12-22).
                    Column(Modifier.width(boardSize + BAR_SPACE + SIDE * 2).fillMaxHeight()) {
                        Box(Modifier.padding(SIDE).weight(1f)) { boardWithBar() }
                        // Inset as the board: its edges line up with the
                        // evaluation bar's left and the board's right.
                        val under = Modifier.padding(start = SIDE, end = SIDE, bottom = SIDE)
                            .fillMaxWidth().height(BOTTOM_BAR).background(MaterialTheme.colorScheme.surfaceVariant)
                        if (live) PlayBottomBar(state, under) else BottomBar(state, under)
                    }
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        PortraitTabs(state, tab, live, onSelect = select, tabs)
                        panel(Modifier.fillMaxWidth().weight(1f))
                    }
                }
            }
            // Over the panel: it fills the tab's area, or stands on the keyboard.
            if (tab == PortraitTab.AskAi) {
                AskField(
                    state,
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(bottom = if (writing) keyboard else 0.dp)
                        .width(rightWidth)
                        .height(maxHeight - TOP_BAR - TAB_ROW),
                    cursor = keyboardOpen,
                )
            }
            // Over the symbols line and panel only: there is room enough for
            // the board to stay in sight while a note is written
            // (developer, 2026-12-22).
            val notes = state.notes
            if (tab == PortraitTab.Notes && notes?.editing != null) {
                NoteEditor(
                    notes,
                    keyboardOpen,
                    // Under the tab row, which stays; above a soft keyboard,
                    // so Done stays in sight.
                    Modifier.align(Alignment.TopEnd)
                        .padding(top = TOP_BAR + TAB_ROW, bottom = if (keyboardOpen && softKeyboard) keyboard else 0.dp)
                        .width(rightWidth).fillMaxHeight(),
                    bar = false,
                )
            }
            return@BoxWithConstraints
        }
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            // The way back to its list, as the system's Back, and the
            // board's name: a finished game's players, the Analysis board
            // "Analysis", the play board "vs opponent (rating)", seen from
            // every tab (developer).
            PortraitTitle(topBar, title, icon = if (live) ({ PlayingIcon() }) else null, onBack = { state.portraitBack() })
            Spacer(Modifier.height(SIDE))
            boardWithBar()
            Spacer(Modifier.height(SIDE))
            PortraitTabs(state, tab, live, onSelect = select, tabs)
            // The tab's area always takes the rest of the height, so the
            // bottom bar stays at the bottom even when a tab draws nothing.
            panel(Modifier.fillMaxWidth().weight(1f))
            if (live) PlayBottomBar(state, bar) else BottomBar(state, bar)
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

    state.notes?.let { NoteDialogs(it) }
    ScreenDialogs(state)
}

/**
 * Portrait's title row: a back arrow when there is somewhere to go back
 * to ([onBack]: the board, as Settings and About), the screen's symbol,
 * its [title] ending in "…" when too long, and [badge] (Ongoing's games on
 * your turn) right after it.
 */
@Composable
private fun PortraitTitle(
    modifier: Modifier,
    title: String,
    badge: Int = 0,
    icon: (@Composable () -> Unit)? = null,
    onBack: (() -> Unit)? = null,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            TextButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = "Back" }) { BackIcon() }
        } else {
            Spacer(Modifier.width(12.dp))
        }
        if (icon != null) {
            icon()
            Spacer(Modifier.width(10.dp))
        }
        Text(
            title,
            Modifier.weight(1f, fill = false),
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            softWrap = false,
        )
        if (badge > 0) CircledCount(badge, Modifier.padding(start = 8.dp))
        Spacer(Modifier.width(8.dp))
    }
}

/** A finished game's title: "White (1850) vs Black (1987)", without the
 * result, which the Moves tab gives at the end. */
private fun playersTitle(headers: Map<String, String>): String {
    fun side(name: String, elo: String) =
        (headers[name] ?: "?") + (headers[elo]?.takeIf { it.isNotBlank() && it != "?" }?.let { " ($it)" } ?: "")
    return "${side("White", "WhiteElo")} vs ${side("Black", "BlackElo")}"
}

/** The portrait dialogs' frame: centered, rounded, tinted, [DIALOG_SHARE]
 * of the screen's width, its content scrolling when too tall. */
@Composable
internal fun PortraitDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            Modifier.fillMaxWidth(DIALOG_SHARE),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            ScrollColumn(inner = Modifier.padding(vertical = 12.dp)) { content() }
        }
    }
}

/** Symbols, not words: six text labels do not fit a phone's width (as in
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
    // Six symbols fit, so no overflow. The play screen keeps all six
    // places, so the symbols do not move; the two it lacks stay blank.
    val slots = PortraitTab.entries
    val selected = slots.indexOf(tab).coerceAtLeast(0)
    // Material's own indicator did not show on the phone: ours is drawn with
    // the symbol, below it.
    PrimaryTabRow(selectedTabIndex = selected, modifier = modifier, indicator = {}) {
        slots.forEach {
            // An analysis has no game to write a note on: its place stays
            // blank too (developer, 2026-12-22).
            if (live && !it.inPlay || it == PortraitTab.Notes && state.noteGame == null) {
                Box(Modifier.height(TAB_ROW))
                return@forEach
            }
            // The names stay, for screen readers.
            Tab(
                selected = tab == it,
                // The Engine tab, tapped again once shown, pauses or resumes
                // the engine (its chip shows which).
                onClick = {
                    if (it == PortraitTab.Engine && tab == it && !live) state.toggleEnginePause() else onSelect(it)
                },
                modifier = Modifier.semantics { contentDescription = it.title() },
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
    }
}

/** The note symbol, with a dot when the board's game has a note. */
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
            // (Drawn by NoteIcon.)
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

/** A database, the Finished games symbol: a cylinder, its top and two bands. */
@Composable
private fun DatabaseIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val w = size.width
        val stroke = w * 0.085f
        val line = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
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
}


/**
 * The back of a postcard, as correspondence chess was played: the middle
 * line, the stamp (filled, to show when small) and the address. The
 * message's half stays empty, or it gets crowded. Ongoing games' symbol,
 * in its title row and its bottom tab.
 */
@Composable
private fun PostcardIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val w = size.width
        val stroke = w * 0.085f
        val line = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(color, Offset(w * 0.05f, w * 0.18f), Size(w * 0.9f, w * 0.64f), CornerRadius(w * 0.06f), style = line)
        drawLine(color, Offset(w * 0.47f, w * 0.32f), Offset(w * 0.47f, w * 0.68f), stroke, StrokeCap.Round)
        drawRect(color, Offset(w * 0.66f, w * 0.29f), Size(w * 0.17f, w * 0.19f))
        listOf(0.58f, 0.7f).forEach { y ->
            drawLine(color, Offset(w * 0.6f, w * y), Offset(w * 0.82f, w * y), w * 0.06f, StrokeCap.Round)
        }
    }
}

/**
 * Two pawns, white (outlined) then black (filled): the playing board's symbol (you
 * against an opponent), in its title row. Not one pawn,
 * nor a knight: those read as other sites' logos (developer).
 */
@Composable
private fun PlayingIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val w = size.width
        // Each pawn is 10 units wide on a 16-unit grid: a stocky shape, a
        // big head, readable at this size.
        val s = w * 0.044f
        val oy = w * 0.19f - 0.9f * s
        // White first, as in a game's heading. Its outline is drawn half
        // outside the shape, so the shape shrinks by the stroke: both pawns
        // then take the same room, standing on the same line.
        val stroke = w * 0.06f
        val ws = s - stroke / 10
        val wy = oy + 15 * s - stroke / 2 - 15 * ws
        val white = pawnPath(w * 0.04f + stroke / 2 - 3 * ws, wy, ws)
        drawPath(white, color, style = Stroke(stroke, join = StrokeJoin.Round))
        drawPath(pawnPath(w * 0.52f - 3 * s, oy, s), color)
    }
}

/** A stocky pawn on a 16-unit grid (x 3 to 13, y 0.9 to 15), scaled by [s]
 * from ([ox], [oy]): head, collar, curved body and base as one outline. */
private fun pawnPath(ox: Float, oy: Float, s: Float): Path {
    fun x(u: Float) = ox + u * s
    fun y(u: Float) = oy + u * s
    val head = Path().apply { addOval(Rect(Offset(x(8f), y(3.9f)), 3 * s)) }
    val collar = Path().apply {
        addRoundRect(RoundRect(x(5f), y(6.4f), x(11f), y(7.8f), CornerRadius(0.5f * s)))
    }
    val body = Path().apply {
        moveTo(x(6.3f), y(7f))
        lineTo(x(9.7f), y(7f))
        cubicTo(x(9.9f), y(9.8f), x(11f), y(11.3f), x(12.5f), y(12.8f))
        lineTo(x(3.5f), y(12.8f))
        cubicTo(x(5f), y(11.3f), x(6.1f), y(9.8f), x(6.3f), y(7f))
        close()
    }
    val base = Path().apply {
        addRoundRect(RoundRect(x(3f), y(12.5f), x(13f), y(15f), CornerRadius(0.6f * s)))
    }
    return listOf(collar, body, base).fold(head) { acc, p -> Path.combine(PathOperation.Union, acc, p) }
}

/** All the engine's lines, two rows each; on a live game, the game's
 * controls instead. */
@Composable
private fun EngineTab(state: AnalysisState, modifier: Modifier) {
    ScrollColumn(modifier, Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        // The depth and the pause are on the tab's chip.
        if (state.isLive) {
            // Play: the clocks first, seen while deciding the move.
            LiveClocks(state, Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
        }
        EngineLines(state, Modifier.fillMaxWidth(), full = true)
    }
}

/** Exactly six buttons: Flip, |<, <, >, >|, ☰, each a sixth of the width:
 * the arrows together, a board action on either side; ☰ on the right
 * (developer). */
@Composable
private fun BottomBar(state: AnalysisState, modifier: Modifier) {
    // Read so that every move redraws the bar: which arrows are enabled
    // depends on the board's move (the tree itself is not observable).
    state.revision
    val node = state.tree.current
    val fill = Modifier.fillMaxHeight()
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        FlipButton(state, fill.weight(1f))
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
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { PortraitMenu(state) }
    }
}

private val NO_PADDING = PaddingValues(0.dp)

/** The open bottom tab's title bar and list (Finished, Ongoing, More), in
 * portrait above the tabs. In landscape, beside them, without the title
 * bar ([titleBar] false): the rail already shows the tab, its name and
 * the count, and the height is short (developer, 2026-12-22). */
@Composable
internal fun HomeContent(state: AnalysisState, modifier: Modifier = Modifier, titleBar: Boolean = true) {
    val topBar = Modifier
        .fillMaxWidth()
        .height(TOP_BAR)
        .background(MaterialTheme.colorScheme.surfaceVariant)
        .padding(horizontal = 4.dp)
    Column(modifier) {
        val (ongoingText, myTurn) = ongoingTitle(state)
        // Landscape: the bar's text as a header, larger, on the page's own
        // background; no icon, the rail has it (developer, 2026-12-22).
        if (!titleBar) {
            val (text, count) = when (state.homeTab) {
                HomeTab.Finished -> "Finished games" to 0
                HomeTab.Ongoing -> ongoingText to myTurn
                HomeTab.More -> "More" to 0
            }
            Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(text, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (count > 0) CircledCount(count, Modifier.padding(start = 10.dp))
            }
        }
        when (state.homeTab) {
            HomeTab.Finished -> {
                if (titleBar) PortraitTitle(topBar, "Finished games", icon = { DatabaseIcon() })
                FinishedGames(state, Modifier.fillMaxWidth().weight(1f))
            }
            HomeTab.Ongoing -> {
                if (titleBar) PortraitTitle(topBar, ongoingText, badge = myTurn, icon = { PostcardIcon() })
                OngoingTab(state, Modifier.fillMaxWidth().weight(1f), gamesOnly = true)
            }
            HomeTab.More -> {
                if (titleBar) PortraitTitle(topBar, "More", icon = { MoreIcon() })
                MoreScreen(state, Modifier.fillMaxWidth().weight(1f))
            }
        }
    }
}

/** A bottom tab's icon, Ongoing with the red count of games where it is
 * your turn: the same in the portrait bar and the landscape rail. */
@Composable
internal fun HomeTabIcon(tab: HomeTab, myTurn: Int) {
    when (tab) {
        HomeTab.Finished -> DatabaseIcon()
        // Red, as the title's count: urgent, and one count.
        HomeTab.Ongoing -> BadgedBox(badge = { if (myTurn > 0) Badge { Text("$myTurn") } }) { PostcardIcon() }
        HomeTab.More -> MoreIcon()
    }
}

/** The bottom tabs: Ongoing (games on your turn counted on it), Finished,
 * More. Tinted like the board's bars. */
@Composable
private fun HomeTabs(state: AnalysisState, myTurn: Int) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        // The activity already keeps the app above the system's bar.
        windowInsets = WindowInsets(0, 0, 0, 0),
    ) {
        HomeTab.entries.forEach { tab ->
            NavigationBarItem(
                selected = state.homeTab == tab,
                onClick = { if (state.homeTab != tab) state.showTab(tab) },
                icon = { HomeTabIcon(tab, myTurn) },
                label = { Text(tab.name, fontWeight = if (state.homeTab == tab) FontWeight.Bold else null) },
                // Material's pale pill vanished on the tinted bar: the active
                // tab gets the primary color, on a stronger pill.
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                    indicatorColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                ),
            )
        }
    }
}

/** More's tab: three bars, drawn at the other tabs' size and stroke (the
 * ☰ character sat lower than they do, and so did its label). */
@Composable
private fun MoreIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val w = size.width
        val stroke = w * 0.085f
        listOf(0.27f, 0.5f, 0.73f).forEach { y ->
            drawLine(color, Offset(w * 0.18f, w * y), Offset(w * 0.82f, w * y), stroke, StrokeCap.Round)
        }
    }
}

/** The Analysis board: a small board, two by two squares, two of them
 * filled, drawn at the other symbols' size and stroke. */
@Composable
private fun AnalysisIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val w = size.width
        val stroke = w * 0.085f
        val a = w * 0.17f
        val b = w * 0.83f
        val half = (b - a) / 2
        drawRect(color, Offset(a, a), androidx.compose.ui.geometry.Size(b - a, b - a), style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
        drawRect(color, Offset(a, a), androidx.compose.ui.geometry.Size(half, half))
        drawRect(color, Offset(a + half, a + half), androidx.compose.ui.geometry.Size(half, half))
    }
}

/** A plus, drawn at the other menu symbols' size and stroke. */
@Composable
private fun NewAnalysisIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val w = size.width
        val stroke = w * 0.085f
        drawLine(color, Offset(w * 0.5f, w * 0.2f), Offset(w * 0.5f, w * 0.8f), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.2f, w * 0.5f), Offset(w * 0.8f, w * 0.5f), stroke, StrokeCap.Round)
    }
}

/** More: what belongs to no list. Analysis board, Sync games, Settings,
 * About; New analysis and Paste are on the Analysis board's ☰. */
@Composable
private fun MoreScreen(state: AnalysisState, modifier: Modifier) {
    var sync by remember { mutableStateOf(false) }
    Column(modifier.padding(vertical = 8.dp)) {
        // The Analysis board as left; Back returns here (developer,
        // 2026-12-22).
        DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING, text = { Text("Analysis board") }, leadingIcon = { AnalysisIcon() }, onClick = state::showAnalysis)
        DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING, text = { Text("Sync games") }, leadingIcon = { SyncIcon() }, onClick = { sync = true })
        DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING, text = { Text("Settings") }, leadingIcon = { GearIcon() }, onClick = { state.settingsOpen = true })
        DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING, text = { Text("About") }, leadingIcon = { InfoIcon() }, onClick = { state.aboutOpen = true })
    }
    if (sync) SyncGamesDialog(state, onClose = { sync = false })
}

/** Flip board, in both bottom bars; never off. */
@Composable
private fun FlipButton(state: AnalysisState, modifier: Modifier) {
    TextButton(onClick = state::flip, modifier = modifier, contentPadding = NO_PADDING) {
        FlipIcon()
    }
}

/**
 * A navigation arrow: a chevron pointing [forward] or back; [toEnd] adds a
 * bar at its tip (to the first or the last move). The same size and stroke
 * as ☰'s three lines, in the button's color (grey when disabled).
 */
@Composable
internal fun ArrowIcon(forward: Boolean, toEnd: Boolean) {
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

/**
 * The play screen's status, at the head of the moves: the opponent's draw
 * offer (Decline, Accept) above, while it stands; then the game over (the
 * result, and Analyse), a move or an action being sent, a move to send, or
 * whose turn it is. The connection, while not connected, below them as
 * everywhere. Offer draw and Resign are confirmed in ☰'s card.
 */
@Composable
private fun PlayStatus(state: AnalysisState, modifier: Modifier) {
    state.revision
    val live = state.tree.live ?: return
    val small = MaterialTheme.typography.bodySmall
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val canPlay = state.canPlay()
    val scope = rememberCoroutineScope()
    val sendingAction = state.sendingAction?.takeIf { it.gameId == live.gameId }
    val sendingMove = state.sending?.takeIf { it.isMainLine && state.tree.end === it }
    // The time left counts down: redrawn every 15 seconds; the text may lag
    // by that much (the developer does not mind).
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(live.gameId) {
        while (true) {
            delay(15_000)
            tick++
        }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                state.liveIsOver() -> {
                    Text(resultLine(state), Modifier.weight(1f), style = small)
                    // A copy on an analysis board; the playing board stays
                    // as it is, ended (developer).
                    Button(onClick = { scope.launch { state.analyseEnded() } }, modifier = PLAY_BUTTON, contentPadding = PLAY_PADDING) {
                        Text("Analyse")
                    }
                }
                sendingMove != null -> Text("Sending ${moveLabel(sendingMove)}…", style = small, color = muted)
                sendingAction != null -> Text(sendingAction.action.sending, style = small, color = muted)
                else -> {
                    val yours = state.tree.end.position.sideToMove == live.myColor
                    val turn = if (yours) "Your turn" else "Waiting for your opponent"
                    // The side to move's time left, as in the Ongoing list;
                    // left out while the list is a move behind the board.
                    tick
                    val service = state.correspondence
                    val game = service?.games?.firstOrNull { it.gameId == live.gameId }?.takeIf { it.isMyTurn == yours }
                    val left = game?.let { service.secondsLeft(it) }?.let { " · ${leftText(it)}" }.orEmpty()
                    // Your own draw offer is not added: the line would wrap
                    // (☰'s card says "Draw offered").
                    Text(turn + left, style = small, color = muted)
                }
            }
        }
        ConnectionLine(state, small, muted)
    }
}

/** "You won · 1-0", "You lost · 0-1", "Draw · ½-½", from your side. */
private fun resultLine(state: AnalysisState): String {
    val live = state.tree.live ?: return ""
    val result = state.tree.headers["Result"] ?: "*"
    val white = live.myColor == io.github.cigizeta.aio64.chess.Color.WHITE
    return when (result) {
        "1-0" -> if (white) "Game over: you won · 1-0" else "Game over: you lost · 1-0"
        "0-1" -> if (white) "Game over: you lost · 0-1" else "Game over: you won · 0-1"
        "1/2-1/2" -> "Game over: draw · ½-½"
        else -> "Game over"
    }
}

private val PLAY_BUTTON = Modifier.height(32.dp)
private val PLAY_PADDING = PaddingValues(horizontal = 10.dp, vertical = 0.dp)

/**
 * A move waiting on the playing board: the tab's area holds only Take back
 * and Send, so it is never sent by mistake (every move is confirmed,
 * developer) and never left unanswered.
 */
@Composable
private fun PendingMove(state: AnalysisState, san: String, modifier: Modifier) {
    Row(
        modifier.padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        OutlinedButton(onClick = state::cancelMove, modifier = Modifier.weight(1f).height(48.dp)) { Text("Take back") }
        Button(onClick = state::confirmMove, enabled = state.canPlay(), modifier = Modifier.weight(1f).height(48.dp)) {
            Text("Send $san")
        }
    }
}

/** The opponent's draw offer: the tab's area holds only the question,
 * Decline and Accept. */
@Composable
private fun DrawOffer(state: AnalysisState, modifier: Modifier) {
    val canPlay = state.canPlay()
    Column(
        modifier.padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Your opponent offers a draw.", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            OutlinedButton(onClick = { state.answerDraw(false) }, enabled = canPlay, modifier = Modifier.weight(1f).height(48.dp)) {
                Text("Decline")
            }
            Button(onClick = { state.answerDraw(true) }, enabled = canPlay, modifier = Modifier.weight(1f).height(48.dp)) {
                Text("Accept")
            }
        }
    }
}

/**
 * The play screen's bottom bar: Flip, |< < > >|, then its own ☰, always;
 * all but Flip off while a move or a draw offer waits for an answer (Flip
 * harms nothing: the position from the other side helps to answer).
 */
@Composable
private fun PlayBottomBar(state: AnalysisState, modifier: Modifier) {
    state.revision
    // Off while a move or the opponent's draw offer waits for an answer.
    val free = state.pendingMove == null && (state.liveIsOver() || !state.opponentOffersDraw())
    val node = state.tree.current
    val fill = Modifier.fillMaxHeight()
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        FlipButton(state, fill.weight(1f))
        TextButton(onClick = state::first, enabled = free && node.parent != null, modifier = fill.weight(1f), contentPadding = NO_PADDING) {
            ArrowIcon(forward = false, toEnd = true)
        }
        TextButton(onClick = state::back, enabled = free && node.parent != null, modifier = fill.weight(1f), contentPadding = NO_PADDING) {
            ArrowIcon(forward = false, toEnd = false)
        }
        TextButton(onClick = state::forward, enabled = free && node.children.isNotEmpty(), modifier = fill.weight(1f), contentPadding = NO_PADDING) {
            ArrowIcon(forward = true, toEnd = false)
        }
        TextButton(onClick = state::last, enabled = free && node.children.isNotEmpty(), modifier = fill.weight(1f), contentPadding = NO_PADDING) {
            ArrowIcon(forward = true, toEnd = true)
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { PlayMenu(state, enabled = free) }
    }
}

/** The play screen's ☰: opens its card, or closes it. */
@Composable
private fun PlayMenu(state: AnalysisState, enabled: Boolean) {
    TextButton(
        onClick = { if (state.playCardOpen) state.closePlayCard() else state.openPlayCard() },
        enabled = enabled,
        modifier = Modifier.fillMaxHeight(),
        contentPadding = NO_PADDING,
    ) {
        Text("☰", style = MaterialTheme.typography.titleLarge)
    }
}

/**
 * The play screen's ☰, centered on the screen as the other dialogs (it
 * outgrew the space over the moves, developer): Offer draw and Resign, each
 * confirmed in the dialog before it is sent; then Sync games, Settings,
 * About. A tap outside closes it.
 */
@Composable
private fun PlayCard(state: AnalysisState, onSync: () -> Unit, onAbout: () -> Unit) {
    state.revision
    val live = state.tree.live ?: return
    val asking = state.asking?.takeIf { it.gameId == live.gameId }
    PortraitDialog(onDismiss = state::closePlayCard) {
        val canPlay = state.canPlay()
        if (asking != null) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(asking.action.asking, style = MaterialTheme.typography.titleMedium)
                Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = state::closePlayCard) { Text("Cancel") }
                    Button(
                        onClick = {
                            state.confirmAction()
                            state.closePlayCard()
                        },
                        enabled = canPlay,
                    ) {
                        Text(if (asking.action == AnalysisState.PlayAction.RESIGN) "Resign" else "Offer draw")
                    }
                }
            }
            return@PortraitDialog
        }
        Column {
            val offered = state.iOfferDraw()
            DropdownMenuItem(
                modifier = MENU_ITEM,
                contentPadding = MENU_PADDING,
                text = { Text(if (offered) "Draw offered" else "Offer draw") },
                leadingIcon = { HalfIcon() },
                enabled = canPlay && !offered,
                onClick = { state.ask(AnalysisState.PlayAction.OFFER_DRAW) },
            )
            DropdownMenuItem(
                modifier = MENU_ITEM,
                contentPadding = MENU_PADDING,
                text = { Text("Resign") },
                leadingIcon = { FlagIcon() },
                enabled = canPlay,
                onClick = { state.ask(AnalysisState.PlayAction.RESIGN) },
            )
            MenuRule()
            // What harms no game: no copying (one tap from an outside
            // engine), no editing of the moves. Notes are allowed in
            // correspondence, as books are (developer).
            fun pick(action: () -> Unit) {
                state.closePlayCard()
                action()
            }
            DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING,
                text = { Text("Sync games") },
                leadingIcon = { SyncIcon() },
                onClick = { pick(onSync) },
            )
            DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING, text = { Text("Settings") }, leadingIcon = { GearIcon() }, onClick = { pick { state.settingsOpen = true } })
            DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING, text = { Text("About") }, leadingIcon = { InfoIcon() }, onClick = { pick(onAbout) })
        }
    }
}

/** Portrait dialogs' width (the ☰ menu, About), as a share of the
 * screen's: one width for all (developer). */
private const val DIALOG_SHARE = 0.75f

/** The ☰ dialog's items: all as wide as the dialog. */
internal val MENU_ITEM = Modifier.fillMaxWidth()

/** A little more margin than a dropdown's 12dp. */
internal val MENU_PADDING = PaddingValues(horizontal = 20.dp)

/**
 * ☰: everything that is not stepping through the moves or flipping, in
 * groups: game review; line (raise, delete); clipboard (copy PGN, copy
 * FEN, paste); then sync games, settings, about. Every planned item is
 * listed (developer): those not done yet say so when tapped.
 */
@Composable
private fun PortraitMenu(state: AnalysisState) {
    val live = state.isLive
    var open by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var paste by remember { mutableStateOf(false) }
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
            // Flip board is in the bottom bar, first.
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
            DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING,
                text = { Text("Copy FEN") },
                leadingIcon = { CopyIcon() },
                enabled = !live,
                onClick = { pick { copyToClipboard(state.tree.current.position.fen) } },
            )
            MenuRule()
            // The Analysis board's alone, each replacing its content: a
            // finished game's ☰ acts on that game only (developer,
            // 2026-12-22).
            if (state.onAnalysisBoard) {
                DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING,
                    text = { Text("New analysis") },
                    leadingIcon = { NewAnalysisIcon() },
                    onClick = { pick(state::newAnalysis) },
                )
                DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING,
                    text = { Text("Paste PGN or FEN") },
                    leadingIcon = { PasteIcon() },
                    onClick = { pick { if (state.canPaste()) paste = true } },
                )
                MenuRule()
            }
            // Games and notes.
            DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING,
                text = { Text("Sync games") },
                leadingIcon = { SyncIcon() },
                onClick = { pick { sync = true } },
            )
            // Searching games is Finished games' filter; notes will be
            // found through a repertoire slot, to be designed: no search
            // item here.
            // App: no rule before it (developer), one group with the above.
            DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING, text = { Text("Settings") }, leadingIcon = { GearIcon() }, onClick = { pick { state.settingsOpen = true } })
            DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING, text = { Text("About") }, leadingIcon = { InfoIcon() }, onClick = { pick { state.aboutOpen = true } })
    }
    if (confirmDelete) DeleteDialog(state, onClose = { confirmDelete = false })
    if (paste) PasteDialog(onOpen = state::paste, onClose = { paste = false })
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

/** "Offer draw": ½, the draw's score, centered on the menu icons' 16 dp;
 * the text unbounded by them (a 16 dp box cut its lower half). */
@Composable
private fun HalfIcon() {
    Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
        Text(
            "½",
            Modifier.wrapContentSize(unbounded = true),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** "Resign": a flag on a pole, as both sites draw it; ours an outlined
 * plain cloth (Chess.com's is filled, Lichess's waves). The menu icons'
 * size and stroke. */
@Composable
private fun FlagIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(16.dp)) {
        val w = size.width
        val stroke = 1.8.dp.toPx()
        val pole = w * 0.2f
        drawLine(color, Offset(pole, w * 0.08f), Offset(pole, w * 0.94f), stroke, StrokeCap.Round)
        val cloth = Path().apply {
            moveTo(pole, w * 0.12f)
            lineTo(w * 0.86f, w * 0.12f)
            lineTo(w * 0.86f, w * 0.56f)
            lineTo(pole, w * 0.56f)
        }
        drawPath(cloth, color, style = Stroke(stroke, join = StrokeJoin.Round))
    }
}

/** "Flip board": an up arrow and a down arrow side by side (the ⇅
 * character was barely visible). In the bottom bar, at the arrows' size
 * and stroke. */
@Composable
private fun FlipIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(20.dp)) {
        val stroke = 2.5.dp.toPx()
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
