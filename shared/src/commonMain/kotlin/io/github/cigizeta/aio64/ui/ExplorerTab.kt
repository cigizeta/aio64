package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.VerticalScrollbarFor
import io.github.cigizeta.aio64.book.MoveCounts
import io.github.cigizeta.aio64.book.grouped
import io.github.cigizeta.aio64.book.total
import io.github.cigizeta.aio64.chess.Move
import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.games.GameAt
import io.github.cigizeta.aio64.games.toLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** How many games reaching the position the Explorer lists, newest first. */
private const val EXPLORER_GAMES = 50

/**
 * The Explorer, one screen: the opening's name; the moves people played from
 * the board's position, from the book of games, the most played first, each
 * with its games, results and average rating (a click plays the move), and
 * their sum; then, with a games database, your games that reached the
 * position (a click opens the game there). No engine: its tab has it, live.
 */
@Composable
fun ExplorerTab(state: AnalysisState, modifier: Modifier) {
    val games = state.games
    val scope = rememberCoroutineScope()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    state.revision
    // A live game: the whole Explorer is off. Books, others' or your own,
    // would be help.
    if (state.isLive) {
        Text(
            "Live game on Lichess: the Explorer is off.",
            modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = muted,
        )
        return
    }
    // Null only for a moment, when the app has just started.
    val shown = state.explorer ?: return

    Column(modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // On as many lines as it needs: an opening's name is never cropped (developer).
        Text(
            shown.title,
            style = MaterialTheme.typography.titleSmall,
        )
        HorizontalDivider()

        val listState = shown.scroll
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(Modifier.fillMaxSize().padding(end = 12.dp), state = listState) {
                // The board's position may be a move ahead of what is shown for
                // a few milliseconds: clicks wait until they match.
                val upToDate = shown.position.zobrist == state.tree.current.position.zobrist
                when {
                    shown.minGames == null -> item { Text("No book in this build.", color = muted) }
                    // Not "Out of book": ours is only one book, not theory (developer).
                    shown.moves.isEmpty() -> item { Text("No moves in the book.", color = muted) }
                    else -> {
                        items(shown.moves, key = { "book/${it.move.uci}" }) { played ->
                            BookRow(
                                played.san,
                                played.counts,
                                Modifier.clickable(enabled = upToDate) { state.play(played.move) },
                            )
                        }
                        item {
                            HorizontalDivider()
                            BookRow("Total", shown.moves.map { it.counts }.total(), Modifier)
                        }
                    }
                }
                if (games != null) {
                    val found = shown.games.orEmpty()
                    // No header over "None of your games...": the line says it all.
                    if (found.isNotEmpty()) item {
                        Text(
                            // "Most recent" only when the list was cut at the limit;
                            // below it, the list holds every game.
                            when (found.size) {
                                1 -> "1 game of yours reaching this position"
                                EXPLORER_GAMES -> "Your most recent ${found.size} games reaching this position"
                                else -> "${found.size} games of yours reaching this position"
                            },
                            Modifier.padding(top = 12.dp, bottom = 6.dp),
                            // As All Games' count line.
                            color = muted,
                        )
                        HorizontalDivider()
                    } else item {
                        // The header's gap, so it stands apart from the book's moves.
                        Text("None of your games reached this position.", Modifier.padding(top = 12.dp), color = muted)
                    }
                    items(found, key = { "game/${it.game.account.site}/${it.game.siteId}" }) { at ->
                        GameLineRow(
                            at.game.toLine(),
                            Modifier.fillMaxWidth(),
                            onOpen = {
                                scope.launch {
                                    val record = games.game(at.game.account, at.game.siteId)
                                    if (record == null) state.notice = "This game is no longer stored." else state.openPlayed(record, at.ply)
                                }
                            },
                            onPlayer = state::showProfile,
                        )
                    }
                }
            }
            VerticalScrollbarFor(listState, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        }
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
    if (state.isLive) return
    val node = state.tree.current
    LaunchedEffect(node, state.gamesRevision) {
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
                games = state.games?.gamesAt(position.zobrist, EXPLORER_GAMES),
                scroll = state.explorer?.takeIf { it.position.zobrist == position.zobrist }?.scroll ?: LazyListState(),
            )
        }
        // The names take a moment after the app's start: the moves do not wait for them.
        if (!state.openingsRead) state.explorer = read
        val name = withContext(Dispatchers.Default) { state.openingName(node) }
        state.openingsRead = true
        state.explorer = read.titled(name?.let { (eco, name) -> "$eco $name" } ?: "Starting position or unnamed")
    }
}

/** What the Explorer shows, all for one position, swapped in at once.
 * [title] is the opening's name, empty until the names are read; [minGames]
 * is the book's, null without a book; [games] null without a games database.
 * A new position starts at the list's top ([scroll]). */
internal class ExplorerView(
    val position: Position,
    val title: String,
    val minGames: Int?,
    val moves: List<Played>,
    val games: List<GameAt>?,
    val scroll: LazyListState,
) {
    fun titled(title: String) = ExplorerView(position, title, minGames, moves, games, scroll)
}

internal class Played(val move: Move, val san: String, val counts: MoveCounts)

// The columns; the results' bar takes the rest.
private val MOVE_WIDTH = 64.dp
private val GAMES_WIDTH = 64.dp
private val RATING_WIDTH = 48.dp
private val BAR_MARGIN = 10.dp

/** A move of the book, or the sum of all. No column names above the rows:
 * they explain themselves, and the room is precious (developer). Only the
 * board's own opening name is shown, in the title: a name per move was too
 * much to follow. */
@Composable
private fun BookRow(label: String, counts: MoveCounts, modifier: Modifier) {
    val small = MaterialTheme.typography.bodySmall
    // Tall enough for a finger.
    Row(modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(MOVE_WIDTH), fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(grouped(counts.games), Modifier.width(GAMES_WIDTH), style = small, textAlign = TextAlign.End, maxLines = 1)
        ResultsBar(counts, Modifier.weight(1f).padding(horizontal = BAR_MARGIN))
        Text(
            if (counts.rated == 0) "" else "${counts.rating}",
            Modifier.width(RATING_WIDTH),
            style = small,
            textAlign = TextAlign.End,
            maxLines = 1,
        )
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
