package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.VerticalScrollbarFor
import io.github.cigizeta.aio64.book.BookLine
import io.github.cigizeta.aio64.book.MoveCounts
import io.github.cigizeta.aio64.book.bookLines
import io.github.cigizeta.aio64.book.grouped
import io.github.cigizeta.aio64.book.total
import io.github.cigizeta.aio64.chess.Move
import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.chess.START_FEN
import io.github.cigizeta.aio64.chess.Color as PieceColor
import io.github.cigizeta.aio64.hasScrollbars
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The Explorer, one screen: the opening's name; the moves people played from
 * the board's position, from the book of games, the most played first, each
 * with its games and results, and their sum. Only read, on every board: a
 * click plays nothing, moves are made on the board (developer, 2026-12-29: in
 * an ongoing game a click proposed a move to send). Never your own games:
 * they belong to Finished games (developer).
 * No engine: its tab has it, live.
 * In place of the list, the main lines from the position, as a table
 * ([linesTable]): two icons beside the name choose.
 * Everything scrolls, the name too: nothing fixed takes the room (developer).
 */
@Composable
fun ExplorerTab(state: AnalysisState, modifier: Modifier) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    state.revision
    // On in a live game too: books were always fair in correspondence; only
    // engines and AI are help (developer, 2026-12-21).
    // Null for a moment when the app has just started, and on a watched
    // game's board.
    val shown = state.explorer ?: return

    // Just switched on, they take a moment: the list stays until then.
    val lines = shown.lines?.takeIf { state.explorerLines }
    val listState = shown.scroll
    BoxWithConstraints(modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        val scrollbar = if (hasScrollbars) 12.dp else 0.dp
        val columns = tableColumns(maxWidth - scrollbar)
        SideEffect { state.explorerColumns = columns }
        LazyColumn(Modifier.fillMaxSize().padding(end = scrollbar), state = listState) {
            item(key = "title") {
                Column(Modifier.padding(bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // On as many lines as it needs: an opening's name is never cropped (developer).
                        Text(
                            shown.title,
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        if (shown.minGames != null) ListOrLines(state)
                    }
                    HorizontalDivider()
                }
            }
            when {
                shown.minGames == null -> item { Text("No book in this build.", color = muted) }
                // Not "Out of book": ours is only one book, not theory (developer).
                shown.moves.isEmpty() -> item { Text("No moves in the book for this position.", color = muted, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic) }
                lines != null -> linesTable(shown.position, lines, shown.columns)
                else -> {
                    items(shown.moves, key = { "book/${it.move.uci}" }) { played ->
                        BookRow(played.san, played.counts)
                    }
                    item {
                        HorizontalDivider()
                        BookRow("Total", shown.moves.map { it.counts }.total())
                    }
                }
            }
        }
        VerticalScrollbarFor(listState, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

/**
 * Reads what the Explorer shows about the board's position, into
 * [AnalysisState.explorer], from the app's start and after every move,
 * whichever tab is open: the Explorer never has to wait, nor forgets when
 * another tab or Settings is shown. Draws nothing.
 */
@Composable
fun ExplorerReader(state: AnalysisState) {
    state.revision
    val node = state.tree.current
    // Nothing is read for a watched game, running or over.
    val allowed = state.booksAllowed
    val withLines = state.explorerLines
    val columns = state.explorerColumns
    LaunchedEffect(node, allowed, withLines, columns) {
        if (!allowed) {
            state.explorer = null
            return@LaunchedEffect
        }
        val position = node.position
        // Double buffering: everything about the new position is read first and
        // replaces the previous position's in one update. Clearing first, or
        // updating part by part, made the page flash.
        val read = withContext(Dispatchers.Default) {
            val book = state.book()
            ExplorerView(
                position = position,
                title = "",
                minGames = book?.minGames,
                moves = book?.moves(position).orEmpty().map { (move, counts) -> Played(move, position.san(move), counts) },
                scroll = state.explorer?.takeIf { it.position.zobrist == position.zobrist }?.scroll ?: LazyListState(),
                lines = if (book != null && withLines) bookLines(position, TABLE_ROWS, columns, book::moves) else null,
                columns = columns,
            )
        }
        // The names take a moment after the app's start: the moves do not wait for them.
        if (!state.openingsRead) state.explorer = read
        val name = withContext(Dispatchers.Default) { state.openingName(node) }
        state.openingsRead = true
        // The two cases without a name told apart (developer): the start
        // is known by its pieces, side, castling and en passant, the move
        // counters aside (a pasted FEN may number them otherwise).
        fun placement(fen: String) = fen.split(' ').take(4)
        val title = name?.let { (eco, name) -> "$eco $name" }
            ?: if (placement(position.fen) == placement(START_FEN)) "Starting position" else "Unknown opening"
        state.explorer = read.titled(title)
    }
}

/** What the Explorer shows, all for one position, swapped in at once.
 * [title] is the opening's name, empty until the names are read; [minGames]
 * is the book's, null without a book; [lines] are the table's, null while the
 * list is shown, up to [columns] move numbers long. A new position starts at the top ([scroll], one for both:
 * the icons just clicked stay in sight). */
internal class ExplorerView(
    val position: Position,
    val title: String,
    val minGames: Int?,
    val moves: List<Played>,
    val scroll: LazyListState,
    val lines: List<BookLine>?,
    val columns: Int,
) {
    fun titled(title: String) = ExplorerView(position, title, minGames, moves, scroll, lines, columns)
}

internal class Played(val move: Move, val san: String, val counts: MoveCounts)

private const val TABLE_ROWS = 10

/** Six move numbers fit a phone held upright; with a larger font, chosen in
 * the system's settings, fewer do ([tableColumns]). */
internal const val MAX_TABLE_COLUMNS = 6
private const val MIN_TABLE_COLUMNS = 3

/** How many of the table's columns fit in [width] at the current font size:
 * a move cut short could be read as another (developer, 2026-12-29). */
@Composable
private fun tableColumns(width: Dp): Int =
    (width / (widthOf("Nbxd5+") + 6.dp)).toInt().coerceIn(MIN_TABLE_COLUMNS, MAX_TABLE_COLUMNS)

/** The width of [text] in the table, at the current font size. */
@Composable
private fun widthOf(text: String): Dp {
    val width = rememberTextMeasurer().measure(text, MaterialTheme.typography.bodySmall).size.width
    return with(LocalDensity.current) { width.toDp() }
}

/** The list of moves or the table of lines. A choice between views shows all
 * of them, the current one underlined, as the tabs do: a single icon could
 * mean what is shown or what a click shows (developer, 2026-12-29). */
@Composable
private fun ListOrLines(state: AnalysisState) {
    Row {
        ViewChoice("Moves", selected = !state.explorerLines, onClick = { state.showExplorerLines(false) }) { ListIcon() }
        ViewChoice("Lines", selected = state.explorerLines, onClick = { state.showExplorerLines(true) }) { TableIcon() }
    }
}

@Composable
private fun ViewChoice(name: String, selected: Boolean, onClick: () -> Unit, icon: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val color = if (selected) colors.onSurface else colors.onSurfaceVariant
    Box(
        Modifier
            .size(width = 44.dp, height = 36.dp)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = name }
            .drawBehind {
                if (!selected) return@drawBehind
                val half = 10.dp.toPx()
                val y = center.y + 14.dp.toPx()
                drawLine(color, Offset(center.x - half, y), Offset(center.x + half, y), 2.5.dp.toPx(), StrokeCap.Round)
            },
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides color, content = icon)
    }
}

/**
 * The main lines from [position], as Chess Informant's encyclopedia prints
 * them: a column for each move number, a row for each line, White's move above
 * Black's. What a row shares with the one above is not repeated. No games and
 * no results, which the list has: the room is for the moves (developer).
 */
private fun LazyListScope.linesTable(position: Position, lines: List<BookLine>, columns: Int) {
    // With Black to move, the first column has no move of White's.
    val missing = if (position.sideToMove == PieceColor.BLACK) 1 else 0
    item {
        TableRow(columns, MaterialTheme.colorScheme.onSurfaceVariant, Modifier.padding(bottom = 4.dp)) { "${position.fullmoveNumber + it}" }
        HorizontalDivider()
    }
    items(lines) { line ->
        Column(Modifier.padding(vertical = 4.dp)) {
            for (side in 0..1) {
                TableRow(columns, MaterialTheme.colorScheme.onSurface) { column -> line.shownAt(column * 2 + side - missing) }
            }
        }
        HorizontalDivider()
    }
}

/** One text for each column. A move longer than usual (`exd8=Q+`) runs over
 * the gap after it, never cut. */
@Composable
private fun TableRow(columns: Int, color: Color, modifier: Modifier = Modifier, text: (Int) -> String) {
    Row(modifier.fillMaxWidth()) {
        repeat(columns) {
            Text(
                text(it), Modifier.weight(1f), color = color, style = MaterialTheme.typography.bodySmall,
                maxLines = 1, softWrap = false, overflow = TextOverflow.Visible,
            )
        }
    }
}

/** The line's move number [i], from 0, or "…" just before the first one not
 * shared with the row above, and nothing before that. */
private fun BookLine.shownAt(i: Int): String = when {
    i == shared - 1 -> "…"
    i < shared -> ""
    else -> moves.getOrElse(i) { "" }
}

// The columns; the results' bar takes the rest.
private val MOVE_WIDTH = 64.dp
private val GAMES_WIDTH = 64.dp
private val BAR_MARGIN = 10.dp

/** A move of the book, or the sum of all. No column names above the rows:
 * they explain themselves, and the room is precious (developer). Only the
 * board's own opening name is shown, in the title: a name per move was too
 * much to follow. */
@Composable
private fun BookRow(label: String, counts: MoveCounts) {
    val small = MaterialTheme.typography.bodySmall
    Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(MOVE_WIDTH), fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(grouped(counts.games), Modifier.width(GAMES_WIDTH), style = small, textAlign = TextAlign.End, maxLines = 1)
        ResultsBar(counts, Modifier.weight(1f).padding(start = BAR_MARGIN))
    }
}

/** White's wins, draws and Black's wins, always in this order whoever is to
 * move, as shares of a bar, with the percentages where they fit. */
@Composable
private fun ResultsBar(counts: MoveCounts, modifier: Modifier) {
    val shape = RoundedCornerShape(3.dp)
    val percents = counts.percents()
    if (percents.isEmpty()) {
        // No game with a result: the columns keep their places.
        Box(modifier)
        return
    }
    val (white, draws, black) = percents
    Row(modifier.height(20.dp).clip(shape).border(1.dp, MaterialTheme.colorScheme.outline, shape)) {
        Share(counts.white, white, Color.White, Color.Black)
        Share(counts.draws, draws, Color(0xFFBDBDBD), Color.Black)
        Share(counts.black, black, Color(0xFF212121), Color.White)
    }
}

@Composable
private fun RowScope.Share(games: Int, percent: Int, background: Color, text: Color) {
    if (games == 0) return
    Box(Modifier.weight(games.toFloat()).fillMaxHeight().background(background), contentAlignment = Alignment.Center) {
        Text("$percent%", Modifier.onlyIfItFits(), style = MaterialTheme.typography.labelSmall, color = text, maxLines = 1, softWrap = false)
    }
}

/** Draws the content only when its whole width, and a little air on both
 * sides, fits in the room there is: never a cut number. */
private fun Modifier.onlyIfItFits(): Modifier = layout { measurable, room ->
    val content = measurable.measure(Constraints())
    val fits = content.width + 2 * 2.dp.roundToPx() <= room.maxWidth
    val height = minOf(content.height, room.maxHeight)
    layout(minOf(content.width, room.maxWidth), height) {
        if (fits) content.place(0, (height - content.height) / 2)
    }
}
