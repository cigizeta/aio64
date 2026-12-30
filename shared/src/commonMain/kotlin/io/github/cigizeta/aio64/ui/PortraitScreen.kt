package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.platform.LocalUriHandler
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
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
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import io.github.cigizeta.aio64.games.SiteSync
import io.github.cigizeta.aio64.games.title
import io.github.cigizeta.aio64.localDateTime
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

/** The board's share of the screen width: 87.5%, measured on a screenshot
 * of Lichess's mobile analysis board (807 of 923 pixels). */
private const val BOARD_SHARE = 0.875f

/** The vertical evaluation bar left of the board, as on the desktop. */
internal val BAR_WIDTH = 12.dp
private val BAR_GAP = 10.dp
private val BAR_SPACE = BAR_WIDTH + BAR_GAP
private val TAB_ROW = 48.dp
// Material's minimum touch target, as the top bar and tab row (developer).
internal val BOTTOM_BAR = 48.dp
private val SIDE = 8.dp
/** One engine line above the board: a score badge and the moves, one text
 * row of the small style with a little space between lines. */
private val ENGINE_ROW = 22.dp
/** Between the last engine line and the board (developer). */
private val ENGINE_GAP = 4.dp

/** A game's strip above the board, and the one below: a player and the time. */
private val PLAYER_STRIP = 22.dp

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
    // Review: Game review, moved from ☰ (developer, 2026-12-23).
    Moves, Explorer, Wikibook, Notes, AskAi, Review;

    /** Kept on the play screen: books and your own notes are fair in
     * correspondence; the engine and AI are not shown there. */
    val inPlay get() = this == Moves || this == Explorer || this == Wikibook || this == Notes

    fun title() = when (this) {
        Moves -> "Moves"
        Explorer -> "Explorer"
        Wikibook -> "Wikibook"
        Notes -> "Notes"
        AskAi -> "Ask AI"
        Review -> "Game review"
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
    // Moves tried in the ongoing game: the look of an analysis board, but
    // the ongoing game's tabs and symbol.
    val calculating = state.calculating
    val ownGame = live || calculating
    val ongoing = state.ongoingShown
    // A watched game, running or over; and whether the board has the
    // engine: not in your own games, nor in a watched one against a human.
    val watched = tree.watched != null
    val withEngine = state.engineAllowed
    // A stored finished game, not the Analysis board.
    val finished = state.reviewKey() != null
    // Saveable: kept while Settings is shown in place of this screen. The
    // Analysis board and the finished games each keep their last tab; the
    // playing board always opens on the moves (developer), and keeps its tab
    // into a calculation and back. They start from the state's, which the
    // desktop's session restores.
    var analysisTab by rememberSaveable { mutableStateOf(state.analysisTab) }
    var finishedTab by rememberSaveable { mutableStateOf(state.finishedTab) }
    SideEffect {
        state.analysisTab = analysisTab
        state.finishedTab = finishedTab
    }
    var playTab by remember(ownGame, ongoing, state.finishedShown) { mutableStateOf(PortraitTab.Moves) }
    // A board opened for one of its tabs (a note, a review): that tab, from
    // the first frame on, whatever was open.
    val wanted = state.wantedTab.takeIf { state.boardShown }
    val keepTab: (PortraitTab) -> Unit = {
        when {
            ownGame -> playTab = it
            finished -> finishedTab = it
            else -> analysisTab = it
        }
    }
    LaunchedEffect(wanted) {
        if (wanted == null) return@LaunchedEffect
        keepTab(wanted)
        state.wantedTab = null
    }
    val tab = when {
        // A watched game has only its moves.
        watched -> PortraitTab.Moves
        wanted != null -> wanted
        ownGame -> playTab
        finished -> finishedTab
        else -> analysisTab
    }
    // In Ask AI the keyboard covers the screen's lower part and nothing moves
    // (it jumped, developer) but the question's field, which rises on it. The
    // other tabs make room: the finished games' filter would be covered.
    // Nor in Notes, where only the editor stands on the keyboard: saving
    // closes the editor before the keyboard is gone, and the board under it
    // was seen small, then growing (developer, 2026-12-26).
    val still = tab == PortraitTab.AskAi || tab == PortraitTab.Notes
    val room = if (still) Modifier else Modifier.imePadding()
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
    WatchGame(state)

    BoxWithConstraints(modifier.fillMaxSize().then(room)) {
        // The play screen keeps the analysis layout, so the board and the
        // symbols line stay where they are on an analysis board.
        // The engine's lines above the board, one row each, as many as the
        // Lines setting (developer, 2026-12-23); none on the play board, where
        // they collapse: one more way to tell the two boards apart; none
        // either on a watched game with a human.
        val engineRoom = if (withEngine) ENGINE_ROW * state.engineLines + ENGINE_GAP else 0.dp
        // Paused, they go, as on Lichess (developer, 2026-12-26); a waiting
        // question that wakes the engine does not bring them back. In
        // portrait the tab gets their height. In landscape the tab is beside
        // the board and would gain nothing: their room stays empty, or the
        // board would change size at every pause.
        val linesShown = withEngine && !state.enginePaused
        val engineRows = if (linesShown || landscape) engineRoom else 0.dp
        val withStrips = tree.hasPlayerStrips
        val strips = if (withStrips) PLAYER_STRIP * 2 else 0.dp
        // Portrait: between the board and the symbols line; the lower strip
        // is room enough (developer, 2026-12-24).
        val underBoard = if (withStrips) 0.dp else SIDE
        // With the lines' room, shown or not: pausing never resizes the board.
        val fixed = TOP_BAR + SIDE + engineRoom + strips + underBoard + TAB_ROW + BOTTOM_BAR + MIN_CONTENT
        // As wide a share of the screen as the board in Lichess's mobile
        // analysis; the bar, its gap and the margins fit in the rest.
        // Landscape: as tall as the room between the bars, leaving the
        // symbols line and its panel at least RIGHT_MIN on the right.
        val boardSize = if (landscape) {
            // Margins above and below the board, and below the bar under it.
            minOf(maxHeight - TOP_BAR - BOTTOM_BAR - SIDE * 3 - engineRows - strips, maxWidth - SIDE * 2 - BAR_SPACE - RIGHT_MIN)
        } else {
            minOf(maxWidth * BOARD_SHARE, maxWidth - SIDE * 2 - BAR_SPACE, maxHeight - fixed)
        }.coerceAtLeast(200.dp)
        // The play screen has no evaluation bar, nor has any board while the
        // engine is off or paused, but at checkmate and stalemate: its place
        // stays empty.
        val boardRow = Modifier.width(boardSize + BAR_SPACE)
        val title = when {
            live -> playTitle(state)
            // Not a word of analysis: it must not be taken for the Analysis
            // board (developer, 2026-12-29).
            calculating -> "Calculation"
            // A watched game, once over too: its result is in the strips and
            // below the moves (developer, 2026-12-25). Named as the page it
            // was opened from; not "Playing", only for your own games.
            watched -> "TV"
            // A finished game: its players are in the strips, its result
            // below the moves (developer, 2026-12-24).
            tree.isPlayedGame -> "Post-game analysis"
            else -> "Analysis"
        }
        // The symbol of the place the board was opened from; the boards for
        // analysis, a finished game's too, that of the Analysis board in
        // More (developer, 2026-12-25).
        val titleIcon: @Composable () -> Unit = {
            when {
                ownGame -> PostcardIcon()
                watched -> TvIcon()
                else -> AnalysisIcon()
            }
        }
        // As wide as the board, its corner the evaluation bar's width.
        val player: @Composable (Boolean) -> Unit = { white ->
            val color = if (white) io.github.cigizeta.aio64.chess.Color.WHITE else io.github.cigizeta.aio64.chess.Color.BLACK
            PlayerStrip(state, color, corner = BAR_SPACE, boardRow.height(PLAYER_STRIP))
        }
        val boardWithBar: @Composable () -> Unit = {
            Column {
                if (withStrips) player(tree.flipped)
                Row(boardRow) {
                    // Its place stays empty without it: the board never moves.
                    if (state.evalBarShown) {
                        EvalBar(state, Modifier.width(BAR_WIDTH).height(boardSize))
                        Spacer(Modifier.width(BAR_GAP))
                    } else {
                        Spacer(Modifier.width(BAR_SPACE))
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
                if (withStrips) player(!tree.flipped)
            }
        }
        // Over the board, lined up with it (past the evaluation bar).
        val engineLines: @Composable () -> Unit = {
            if (withEngine) {
                Box(boardRow.height(engineRows)) {
                    if (linesShown) EngineLines(state, Modifier.padding(start = BAR_SPACE, bottom = ENGINE_GAP).fillMaxWidth())
                }
            }
        }
        // Under the risen field only their tops would show.
        val tabs = Modifier.fillMaxWidth().height(TAB_ROW).alpha(if (writing) 0f else 1f)
        val select = { it: PortraitTab ->
            // The open tab's own symbol too: a way out of the field.
            focus.clearFocus()
            keepTab(it)
        }
        // The tab's area: the open tab, or what must be answered first.
        val panel: @Composable (Modifier) -> Unit = { area ->
            Box(area) {
                val content = Modifier.fillMaxSize()
                // A move made on the playing board: the tab's area empties to
                // Take back and Play alone, one of them must be pressed
                // (developer).
                // Sent, they stay until Lichess answers, Play reading
                // "Sending…", and through a failure's dialog until Close
                // (developer, 2026-12-23).
                val pending = (state.pendingMove ?: state.sendingMove()).takeIf { live }
                // The opponent's draw offer, the same way: Decline and Accept
                // alone, one of them must be pressed.
                val offer = live && pending == null && !state.liveIsOver() && state.opponentOffersDraw()
                if (pending != null) {
                    PendingMove(state, pending.san.orEmpty(), content)
                } else if (offer) {
                    DrawOffer(state, content)
                } else when (tab) {
                    PortraitTab.Moves -> Column(content) {
                        // Above the moves, not scrolling with them: Live
                        // stays within reach.
                        if (tree.isWatching) WatchedStatus(state, Modifier.fillMaxWidth())
                        PgnText(
                            state,
                            Modifier.fillMaxWidth().weight(1f),
                            players = true,
                            copyButton = false,
                        )
                    }
                    PortraitTab.Notes -> NotesTab(state, content)
                    PortraitTab.Explorer -> ExplorerTab(state, content)
                    PortraitTab.Wikibook -> WikibookTab(state, content)
                    PortraitTab.AskAi -> AskMessage(state, content)
                    PortraitTab.Review -> ReviewTab(state, content)
                }
                // The play screen's ☰: a centered dialog.
                if (live && state.playCardOpen && pending == null && !offer) PlayCard(state)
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
                TopBar(title, titleIcon, studied = state.isStudied() == true, onBack = { state.portraitBack() })
                Row(Modifier.fillMaxWidth().weight(1f)) {
                    // The bottom bar's buttons act on the board: they stay
                    // under it, the panel runs down to the bottom
                    // (developer, 2026-12-22).
                    Column(Modifier.width(boardSize + BAR_SPACE + SIDE * 2).fillMaxHeight()) {
                        if (withEngine) Box(Modifier.padding(start = SIDE, end = SIDE, top = SIDE)) { engineLines() }
                        Box(Modifier.padding(start = SIDE, end = SIDE, bottom = SIDE, top = if (withEngine) 0.dp else SIDE).weight(1f)) { boardWithBar() }
                        // Inset as the board: its edges line up with the
                        // evaluation bar's left and the board's right.
                        val under = Modifier.padding(start = SIDE, end = SIDE, bottom = SIDE)
                            .fillMaxWidth().height(BOTTOM_BAR).background(MaterialTheme.colorScheme.surfaceVariant)
                        if (live) PlayBottomBar(state, under) else BottomBar(state, under)
                    }
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        PortraitTabs(state, tab, onSelect = select, tabs)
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
                    // so Save stays in sight.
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
            // board's name: a finished game "Post-game analysis", the Analysis
            // board "Analysis", the play board whose turn it is, seen from every
            // tab (developer).
            TopBar(title, titleIcon, studied = state.isStudied() == true, onBack = { state.portraitBack() })
            Spacer(Modifier.height(SIDE))
            engineLines()
            boardWithBar()
            Spacer(Modifier.height(underBoard))
            PortraitTabs(state, tab, onSelect = select, tabs)
            // The tab's area always takes the rest of the height, so the
            // bottom bar stays at the bottom even when a tab draws nothing.
            panel(Modifier.fillMaxWidth().weight(1f))
            if (live) PlayBottomBar(state, bar) else BottomBar(state, bar)
        }
        // Over the rest: it fills the tab's area, or stands on the keyboard.
        if (tab == PortraitTab.AskAi) {
            val area = maxHeight - TOP_BAR - SIDE - engineRows - strips - boardSize - underBoard - TAB_ROW - BOTTOM_BAR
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
            NoteEditor(notes, keyboardOpen, Modifier.fillMaxSize().imePadding())
        }
    }

    state.notes?.let { NoteDialogs(it) }
    ScreenDialogs(state)
}

/** The portrait dialogs' frame: centered, rounded, tinted, [DIALOG_SHARE]
 * of the screen's width up to [DIALOG_MAX_WIDTH] (a desktop window is far
 * wider than a phone), as tall as its content, scrolling when too tall.
 *
 * For menus: a tap outside, Back or Esc calls [onDismiss]. The dialogs that
 * ask or tell something are modal instead, closed by their buttons alone
 * (developer, 2026-12-24). */
@Composable
internal fun PortraitDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            Modifier.widthIn(max = DIALOG_MAX_WIDTH).fillMaxWidth(DIALOG_SHARE),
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
    onSelect: (PortraitTab) -> Unit,
    modifier: Modifier,
) {
    // What the board is can change without a new state object.
    state.revision
    // No Engine tab: its lines are above the board, its chip in the bottom
    // bar (developer, 2026-12-23). The same six symbols on every board, each
    // in its place; those the board lacks, for now or for good, are greyed
    // out, never left blank (developer, 2026-12-24).
    // Material's own indicator did not show on the phone: ours is drawn with
    // the symbol, below it.
    PrimaryTabRow(selectedTabIndex = tab.ordinal, modifier = modifier, indicator = {}) {
        PortraitTab.entries.forEach {
            val enabled = state.hasTab(it)
            // The names stay, for screen readers.
            Tab(
                selected = tab == it,
                onClick = { onSelect(it) },
                enabled = enabled,
                modifier = Modifier.semantics { contentDescription = it.title() },
                icon = {
                    val color = LocalContentColor.current
                    Box((if (tab == it) Modifier.drawBehind { underline(color) } else Modifier).alpha(if (enabled) 1f else 0.38f)) {
                        when {
                            it == PortraitTab.Notes -> NotesTabIcon(state)
                            else -> TabIcon(it, lit = it == PortraitTab.Review && state.boardReview() != null)
                        }
                    }
                },
            )
        }
    }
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
 * The engine's chip, in the bottom bar between < and > (developer,
 * 2026-12-23), showing the engine at work (as Lichess's app does): the depth
 * reached for the board's position inside it (0 at mate and stalemate),
 * pause bars while paused, empty for the moment before the first result.
 * [blank] (the engine is off, or the play board): the box alone, never a
 * depth or a pause; greyed out by the caller.
 */
@Composable
private fun EngineChip(state: AnalysisState, blank: Boolean = false) {
    // The board's move is not observable by itself.
    state.revision
    val position = state.tree.current.position
    val depth = when {
        blank -> null
        // No legal moves, nothing to search: 0, as Stockfish itself says, or
        // the engine would look off (developer, 2026-12-25).
        gameOver(position) != null -> 0
        else -> state.resultFor(position.fen)?.depth
    }
    val paused = !blank && state.enginePaused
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
                // Three digits do not fit.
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
private fun TabIcon(tab: PortraitTab, lit: Boolean = false) {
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
            // One large star and two small, as Material's "auto awesome": three,
            // not to be taken for Gemini's logo (developer, 2026-12-24).
            PortraitTab.AskAi -> {
                // Four points [r] from the center, the sides meeting at
                // [waist] from it; on Material's grid of 24.
                fun star(cx: Float, cy: Float, r: Float, waist: Float) {
                    val points = listOf(
                        0f to -r, waist to -waist, r to 0f, waist to waist,
                        0f to r, -waist to waist, -r to 0f, -waist to -waist,
                    )
                    val star = Path()
                    points.forEachIndexed { i, (dx, dy) ->
                        val x = (cx + dx) * w / 24
                        val y = (cy + dy) * w / 24
                        if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
                    }
                    star.close()
                    drawPath(star, color)
                }
                star(9f, 12f, 8f, 2.5f)
                star(19f, 5f, 4f, 1.25f)
                star(19f, 19f, 4f, 1.25f)
            }
            // A lightbulb, as ☰'s Game review had, at the tabs' size and
            // stroke: a ring for the glass, two short bars for the base. Lit,
            // with rays, once the board's game has a review (developer).
            PortraitTab.Review -> {
                val glass = Offset(w / 2, w * 0.42f)
                drawCircle(color, radius = w * 0.22f, center = glass, style = line)
                if (lit) {
                    // Left, upper left, up, upper right, right.
                    for (deg in listOf(180.0, 225.0, 270.0, 315.0, 0.0)) {
                        val a = deg * PI / 180
                        val dx = cos(a).toFloat()
                        val dy = sin(a).toFloat()
                        drawLine(color, glass + Offset(dx, dy) * (w * 0.31f), glass + Offset(dx, dy) * (w * 0.42f), stroke, StrokeCap.Round)
                    }
                }
                drawLine(color, Offset(w * 0.38f, w * 0.76f), Offset(w * 0.62f, w * 0.76f), stroke, StrokeCap.Round)
                drawLine(color, Offset(w * 0.42f, w * 0.9f), Offset(w * 0.58f, w * 0.9f), stroke, StrokeCap.Round)
            }
        }
    }
}

/** TV, and the board of a watched game: an old TV set, on a grid of 24. The
 * screen on the left, two knobs beside it, feet, and two antennas: without
 * the knobs and the feet, it looked like a devil's head (developer,
 * 2026-12-25). */
@Composable
internal fun TvIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val u = size.width / 24
        val stroke = u * 2
        drawRoundRect(color, Offset(u * 2, u * 7.75f), Size(u * 20, u * 12.25f), CornerRadius(u * 1.5f), style = Stroke(stroke))
        // Between the screen and the knobs.
        drawLine(color, Offset(u * 15.5f, u * 7.75f), Offset(u * 15.5f, u * 20), stroke)
        listOf(12f, 15.8f).forEach { y -> drawCircle(color, u * 1.2f, Offset(u * 18.75f, u * y)) }
        listOf(8.2f, 15.8f).forEach { x ->
            drawLine(color, Offset(u * 12, u * 7.25f), Offset(u * x, u * 2.2f), u * 1.6f, StrokeCap.Round)
        }
        listOf(6f, 18f).forEach { x -> drawLine(color, Offset(u * x, u * 20), Offset(u * x, u * 22.2f), stroke, StrokeCap.Round) }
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

/** Exactly seven buttons: Flip, |<, <, chip, >, >|, ☰, each a seventh of
 * the width: the arrows around the engine's chip, a board action on either
 * side; ☰ on the right (developer). */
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
        // Pauses or resumes the engine; the chip shows which, and the depth.
        // Greyed out whenever the engine is off, whatever the reason: one
        // look for it on every board (developer, 2026-12-25).
        val off = state.engineOff
        TextButton(
            onClick = state::toggleEnginePause,
            enabled = !off,
            modifier = fill.weight(1f).semantics {
                contentDescription = when {
                    off -> "The engine is off"
                    state.enginePaused -> "Resume the engine"
                    else -> "Pause the engine"
                }
            },
            contentPadding = NO_PADDING,
        ) {
            EngineChip(state, blank = off)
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
        // When each list last came from the sites, below its title
        // (developer, 2026-12-23): the last sync of the finished games, a
        // line per site, always both (developer, 2026-12-24); the last update
        // of the ongoing ones (they are not synced). Re-read after every sync.
        val finishedSynced by produceState<List<SiteSync>?>(null, state.gamesRevision) { value = state.games?.lastSyncs() }
        val ongoingSynced = state.correspondence?.lastRead
            ?.takeIf { state.lichessOwner() != null }
            ?.let(::localDateTime)
        when (state.homeTab) {
            HomeTab.Finished -> {
                if (titleBar) TopBar("Finished games", { DatabaseIcon() })
                FinishedGames(state, Modifier.fillMaxWidth().weight(1f), header = finishedSynced?.let { sites -> { Column { sites.forEach { ListTime(it.line) } } } })
            }
            HomeTab.Ongoing -> {
                if (titleBar) TopBar(ongoingText, { PostcardIcon() }, badge = myTurn)
                OngoingTab(state, Modifier.fillMaxWidth().weight(1f), header = ongoingSynced?.let { { ListTime("Last updated at $it") } })
            }
            HomeTab.More -> {
                if (titleBar) TopBar("More", { MoreIcon() })
                MoreScreen(state, Modifier.fillMaxWidth().weight(1f))
            }
        }
    }
}

/** "Lichess last synced at 2026-12-23 15:42:07" (local time, no zone), small
 * and muted, in the first item of a list, scrolling with it. Finished games
 * are synced; ongoing ones are "updated" (developer). The lists already have
 * their side margins. */
@Composable
private fun ListTime(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 4.dp),
    )
}

/** A bottom tab's icon, Ongoing with the red count of games where it is
 * your turn: the same in the portrait bar and the landscape rail. */
@Composable
internal fun HomeTabIcon(tab: HomeTab, myTurn: Int) {
    when (tab) {
        HomeTab.Finished -> DatabaseIcon()
        // Red, as the title's count: urgent, and one count.
        // Further right than usual, clear of the postcard's stamp (developer,
        // 2026-12-25).
        HomeTab.Ongoing -> BadgedBox(badge = { if (myTurn > 0) Badge(Modifier.offset(x = 8.dp)) { Text("$myTurn") } }) { PostcardIcon() }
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

/** The Analysis board: a magnifying glass over a board of two by two
 * squares, the two dark ones cut by its rim (the developer's drawing,
 * 2026-12-25, on a grid of 24). */
@Composable
private fun AnalysisIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val u = size.width / 24
        val stroke = u * 2
        val lens = Offset(u * 10, u * 10)
        drawCircle(color, radius = u * 7.5f, center = lens, style = Stroke(stroke))
        drawLine(color, Offset(u * 15.5f, u * 15.5f), Offset(u * 21, u * 21), stroke, StrokeCap.Round)
        // The upper right quarter and the lower left one.
        for (start in listOf(-90f, 90f)) {
            drawArc(
                color, start, 90f, useCenter = true,
                topLeft = Offset(u * 3, u * 3),
                size = Size(u * 14, u * 14),
            )
        }
    }
}

/** The Lichess seeks: a megaphone, a call to anyone who wants to play
 * (developer, 2026-12-25; crossed swords would be a challenge, to one
 * player). Tilted up, with straight rays: level, with curved waves, it is a
 * loudspeaker. On a grid of 24, at the other symbols' stroke. */
@Composable
internal fun SeeksIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val u = size.width / 24
        val stroke = size.width * 0.085f
        val line = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val horn = Path().apply {
            moveTo(u * 3, u * 10)
            lineTo(u * 3, u * 14)
            lineTo(u * 6.5f, u * 14)
            lineTo(u * 15.5f, u * 18)
            lineTo(u * 15.5f, u * 6)
            lineTo(u * 6.5f, u * 10)
            close()
        }
        val handle = Path().apply {
            moveTo(u * 7, u * 14.5f)
            lineTo(u * 8.2f, u * 19.5f)
            lineTo(u * 11, u * 19.5f)
            lineTo(u * 10, u * 16)
        }
        rotate(-20f) {
            drawPath(horn, color, style = line)
            drawPath(handle, color, style = line)
            drawLine(color, Offset(u * 18.6f, u * 7.8f), Offset(u * 21, u * 6.2f), stroke, StrokeCap.Round)
            drawLine(color, Offset(u * 19, u * 12), Offset(u * 22, u * 12), stroke, StrokeCap.Round)
            drawLine(color, Offset(u * 18.6f, u * 16.2f), Offset(u * 21, u * 17.8f), stroke, StrokeCap.Round)
        }
    }
}

/** More: what belongs to no list, by kind (developer, 2026-12-24): boards
 * (Analysis board, the notes' positions, TV), exchanges with the sites
 * (Lichess seeks, Sync games), the app (Settings, About). Paste and Clear
 * analysis are on the Analysis board's ☰. */
@Composable
private fun MoreScreen(state: AnalysisState, modifier: Modifier) {
    var sync by remember { mutableStateOf(false) }
    Column(modifier.padding(vertical = 8.dp)) {
        // The Analysis board as left; Back returns here (developer,
        // 2026-12-22).
        DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING, text = { Text("Analysis") }, leadingIcon = { AnalysisIcon() }, onClick = state::showAnalysis)
        DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING, text = { Text("Notes") }, leadingIcon = { NoteIcon() }, onClick = state::openNotes)
        DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING, text = { Text("TV") }, leadingIcon = { TvIcon() }, onClick = { state.tvOpen = true })
        DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING, text = { Text("Lichess seeks") }, leadingIcon = { SeeksIcon() }, onClick = { state.seeksOpen = true })
        DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING, text = { Text("Sync games") }, leadingIcon = { SyncIcon() }, onClick = { sync = true })
        DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING, text = { Text("Settings") }, leadingIcon = { GearIcon(TOP_BAR_ICON) }, onClick = { state.settingsOpen = true })
        DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING, text = { Text("About") }, leadingIcon = { InfoIcon(TOP_BAR_ICON) }, onClick = { state.aboutOpen = true })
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
 * The play board's title: whose turn it is, seen from every tab (developer,
 * 2026-12-24); the players and the time left are in the strips. Once over,
 * it is nobody's turn: just "Game over", the result being in the dialog in
 * front (developer, 2026-12-26), whose OK turns the board to analysis
 * (developer, 2026-12-23). Never the connection: a send without one says so
 * in its dialog.
 */
private fun playTitle(state: AnalysisState): String = when {
    state.liveIsOver() -> "Game over"
    state.liveTurn() == state.tree.live?.myColor -> "Your turn"
    else -> "Waiting for your opponent"
}

/**
 * A watched game's line above its moves, while it runs: that it is still
 * connecting, or Live, back to the latest move, when an earlier one is
 * shown. Nothing otherwise (developer, 2026-12-24).
 */
@Composable
private fun WatchedStatus(state: AnalysisState, modifier: Modifier) {
    state.revision
    val tree = state.tree
    val connecting = state.watchedClocks() == null
    if (!connecting && tree.current === tree.end) return
    Row(modifier.height(36.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (connecting) "Connecting to Lichess..." else "",
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (tree.current !== tree.end) {
            OutlinedButton(onClick = state::last, modifier = PLAY_BUTTON, contentPadding = PLAY_PADDING) { Text("Live") }
        }
    }
}

private val PLAY_BUTTON = Modifier.height(32.dp)
private val PLAY_PADDING = PaddingValues(horizontal = 10.dp, vertical = 0.dp)

/**
 * A move waiting on the playing board: the tab's area holds only Take back
 * and Play, so it is never sent by mistake (every move is confirmed,
 * developer) and never left unanswered.
 */
@Composable
private fun PendingMove(state: AnalysisState, san: String, modifier: Modifier) {
    Row(
        modifier.padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Sent: both off, Play reading "Sending…" until Lichess answers.
        val sending = state.sendingMove() != null
        OutlinedButton(onClick = state::takeBack, enabled = !sending, modifier = Modifier.weight(1f).height(48.dp)) { Text("Take back") }
        Button(onClick = state::confirmMove, enabled = !sending && state.canPlay(), modifier = Modifier.weight(1f).height(48.dp)) {
            Text(if (sending) "Sending…" else "Play $san")
        }
    }
}

/** The opponent's draw offer: the tab's area holds only the question,
 * Decline and Accept. */
@Composable
private fun DrawOffer(state: AnalysisState, modifier: Modifier) {
    val canPlay = state.canPlay()
    // The pressed one reads "Accepting…" or "Declining…" until Lichess answers.
    val waiting = state.waiting()?.action
    Column(
        modifier.padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Your opponent offers a draw.", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            OutlinedButton(onClick = { state.answerDraw(false) }, enabled = canPlay, modifier = Modifier.weight(1f).height(48.dp)) {
                Text(if (waiting == AnalysisState.PlayAction.DECLINE_DRAW) "Declining…" else "Decline")
            }
            Button(onClick = { state.answerDraw(true) }, enabled = canPlay, modifier = Modifier.weight(1f).height(48.dp)) {
                Text(if (waiting == AnalysisState.PlayAction.ACCEPT_DRAW) "Accepting…" else "Accept")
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
        // The chip's place, as on the analysis board: the box alone, no
        // engine in a live game (fair play).
        Box(fill.weight(1f), contentAlignment = Alignment.Center) {
            CompositionLocalProvider(LocalContentColor provides LocalContentColor.current.copy(alpha = 0.38f)) { EngineChip(state, blank = true) }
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
 * outgrew the space over the moves, developer): Calculate, to try moves
 * without sending any (developer, 2026-12-29), Offer draw and Resign, each
 * confirmed in the dialog before it is sent, and the move sounds. Nothing
 * that More has (Sync games, Settings, About; developer, 2026-12-23). A tap
 * outside closes the menu; the question is modal, closed by its Cancel (developer, 2026-12-24).
 */
@Composable
private fun PlayCard(state: AnalysisState) {
    state.revision
    val live = state.tree.live ?: return
    // Confirmed: the question stays, its button reading "Resigning…" or
    // "Offering a draw…", until Lichess answers; then the card closes.
    val sent = state.waiting()?.action?.takeIf {
        it == AnalysisState.PlayAction.OFFER_DRAW || it == AnalysisState.PlayAction.RESIGN
    }
    val asking = state.asking?.takeIf { it.gameId == live.gameId }?.action ?: sent
    PortraitDialog(onDismiss = { if (asking == null) state.closePlayCard() }) {
        val canPlay = state.canPlay()
        if (asking != null) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(asking.asking, style = MaterialTheme.typography.titleMedium)
                Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = state::closePlayCard, enabled = sent == null) { Text("Cancel") }
                    Button(onClick = state::confirmAction, enabled = sent == null && canPlay) {
                        Text(
                            when {
                                sent != null -> sent.sending
                                asking == AnalysisState.PlayAction.RESIGN -> "Resign"
                                else -> "Offer draw"
                            },
                        )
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
                text = { Text("Calculate") },
                leadingIcon = { TreeIcon() },
                enabled = state.canCalculate(),
                onClick = state::calculate,
            )
            MenuRule()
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
            SoundItem(state) {
                state.closePlayCard()
                state.toggleSound()
            }
        }
    }
}

/** Portrait dialogs' width (the ☰ menu, About), as a share of the
 * screen's: one width for all (developer). */
private const val DIALOG_SHARE = 0.75f

/** Portrait dialogs' widest: a phone's 75% stays below it, so only wide
 * windows (the desktop, a tablet) are capped (developer, 2026-12-23). */
private val DIALOG_MAX_WIDTH = 400.dp

/** The ☰ dialog's items: all as wide as the dialog. */
internal val MENU_ITEM = Modifier.fillMaxWidth()

/** A little more margin than a dropdown's 12dp. */
internal val MENU_PADDING = PaddingValues(horizontal = 20.dp)

/**
 * ☰: on a finished game, its mark as studied; on one from a site, its page
 * there; the clipboard (copy PGN, copy FEN); on the Analysis board, paste and
 * clear analysis; on every board, the move sounds. What is not allowed is
 * left out, never greyed, and the menu is never empty (developer,
 * 2026-12-25).
 */
@Composable
private fun PortraitMenu(state: AnalysisState) {
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    var open by remember { mutableStateOf(false) }
    var paste by remember { mutableStateOf(false) }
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
            // Flip board is in the bottom bar, first. Game review is a symbol
            // of its own, after Ask AI. No Raise line nor Delete from here:
            // they edited a board's tree, which opening the game again
            // rebuilds (developer, 2026-12-23).
            // One entry, saying what it will do; no confirmation, the same
            // entry undoes it (developer, 2026-12-25).
            state.isStudied()?.let { studied ->
                DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING,
                    text = { Text(if (studied) "Mark as not studied" else "Mark as studied") },
                    leadingIcon = { CheckIcon() },
                    onClick = { pick { scope.launch { state.markStudied(!studied) } } },
                )
                MenuRule()
            }
            // With the sound, all that TV with a human playing has.
            val page = state.gamePage()
            page?.let { (site, address) ->
                DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING,
                    text = { Text("Open on ${site.title}") },
                    leadingIcon = { OpenIcon() },
                    onClick = {
                        pick {
                            try {
                                uri.openUri(address)
                            } catch (e: Exception) {
                                // Nothing to open it with: each platform
                                // fails in its own way.
                                state.notice = "No browser to open ${site.title} with."
                            }
                        }
                    },
                )
            }
            // Clipboard. Never in a live game: one tap from an outside engine.
            if (state.copyAllowed) {
                if (page != null) MenuRule()
                DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING,
                    text = { Text("Copy PGN") },
                    leadingIcon = { CopyIcon() },
                    onClick = { pick { copyToClipboard(Pgn.write(state.tree)) } },
                )
                DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING,
                    text = { Text("Copy FEN") },
                    leadingIcon = { CopyIcon() },
                    onClick = { pick { copyToClipboard(state.tree.current.position.fen) } },
                )
            }
            // The Analysis board's alone, each replacing its content: a
            // finished game's ☰ acts on that game only (developer,
            // 2026-12-22). Paste with the clipboard's others; Clear last,
            // apart (developer, 2026-12-25).
            if (state.onAnalysisBoard) {
                DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING,
                    text = { Text("Paste PGN or FEN") },
                    leadingIcon = { PasteIcon() },
                    onClick = { pick { if (state.canPaste()) paste = true } },
                )
            }
            // Last, a preference and no action on the game; but Clear stays
            // apart below it (developer, 2026-12-25). A calculation has the
            // sounds alone: no rule above them.
            if (!state.calculating) MenuRule()
            SoundItem(state) { pick(state::toggleSound) }
            if (state.onAnalysisBoard) {
                MenuRule()
                DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING,
                    text = { Text("Clear analysis") },
                    leadingIcon = { EraserIcon() },
                    onClick = { pick(state::clearAnalysis) },
                )
            }
            // Sync games, Settings and About are More's alone (developer,
            // 2026-12-23). Searching games is Finished games' filter; notes
            // will be found through a repertoire slot, to be designed.
    }
    if (paste) PasteDialog(onOpen = state::paste, onClose = { paste = false })
}

/** The move sounds, in every board's ☰: the symbol and the text both say
 * what a tap does (developer, 2026-12-25). */
@Composable
private fun SoundItem(state: AnalysisState, onClick: () -> Unit) {
    DropdownMenuItem(modifier = MENU_ITEM, contentPadding = MENU_PADDING,
        text = { Text(if (state.soundOn) "Turn sound off" else "Turn sound on") },
        leadingIcon = { SoundIcon(on = !state.soundOn) },
        onClick = onClick,
    )
}

/** "Sync games": two arcs, each ending in an arrowhead, chasing each other
 * round a circle. Same size and stroke as More's other symbols. */
@Composable
private fun SyncIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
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

/** "Calculate": a tree of moves, a position branching in two and one branch
 * in two again (the developer's idea, 2026-12-29). The branches go down, or
 * they would be a devil's horns; joined, or they would be the double arrow
 * for "to the top". The menu icons' size and stroke. */
@Composable
private fun TreeIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(16.dp)) {
        val w = size.width
        val stroke = 1.8.dp.toPx()
        val root = Offset(w * 0.62f, w * 0.08f)
        val branch = Offset(w * 0.36f, w * 0.5f)
        drawLine(color, root, Offset(w * 0.88f, w * 0.5f), stroke, StrokeCap.Round)
        // Straight on from the root to the lowest left.
        drawLine(color, root, Offset(w * 0.1f, w * 0.92f), stroke, StrokeCap.Round)
        drawLine(color, branch, Offset(w * 0.62f, w * 0.92f), stroke, StrokeCap.Round)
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

@Composable
private fun MenuRule() {
    HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
}
