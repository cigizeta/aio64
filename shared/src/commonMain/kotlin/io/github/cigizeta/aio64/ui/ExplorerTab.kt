package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.VerticalScrollbarFor
import io.github.cigizeta.aio64.book.BookMove
import io.github.cigizeta.aio64.book.text
import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.games.GameAt
import io.github.cigizeta.aio64.games.toLine
import kotlinx.coroutines.launch

/** How many games reaching the position the Explorer lists, newest first. */
private const val EXPLORER_GAMES = 50

/**
 * The Explorer, one screen: the opening's name; the engine book's moves for
 * the board's position, best first, each with its evaluation from White's
 * side (a click plays the move); then your games that reached the position
 * (a click opens the game there). No move statistics: the evaluations
 * already say which moves are good.
 */
@Composable
fun ExplorerTab(state: AnalysisState, modifier: Modifier) {
    val games = state.games ?: return
    val scope = rememberCoroutineScope()
    var shownView by remember { mutableStateOf<Shown?>(null) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    state.revision
    // A live game: the whole Explorer is off. The book holds engine
    // evaluations, and your games are personal books: both would help.
    if (state.isLive) {
        Text(
            "Live game on Lichess: the Explorer is off.",
            modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = muted,
        )
        return
    }
    val current = state.tree.current.position
    val hash = current.zobrist
    LaunchedEffect(hash, state.gamesRevision) {
        // Double buffering: the new position's book moves and games are read
        // together and replace the previous position's in one update. Clearing
        // first, or updating the moves before the games arrive, made the page
        // flash.
        val moves = if (state.book.available) state.book.moves(hash, current.sideToMove) else emptyList()
        val opening = state.openingName()
        shownView = Shown(current, opening, moves, games.gamesAt(hash, EXPLORER_GAMES))
    }
    val shownNow = shownView
    // Moves are written and played from the position they were read for.
    val position = shownNow?.position ?: current
    val bookMoves = shownNow?.bookMoves.orEmpty()
    val yours = shownNow?.games

    Column(modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            (if (shownNow != null) shownNow.opening else state.openingName())
                ?.let { (eco, name) -> "$eco $name" } ?: "Starting position or unnamed",
            style = MaterialTheme.typography.titleSmall,
        )
        HorizontalDivider()

        val listState = rememberLazyListState()
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(Modifier.fillMaxSize().padding(end = 12.dp), state = listState) {
                // The board's position may be a move ahead of what is shown for
                // a few milliseconds: clicks wait until they match.
                val upToDate = shownNow != null && position.zobrist == hash
                when {
                    !state.book.available -> item { Text("No book in this build.", color = muted) }
                    shownNow == null -> {}
                    // Nothing said: "Not in the book" under a named opening
                    // read as if the opening itself were unknown.
                    bookMoves.isEmpty() -> {}
                    else -> items(bookMoves, key = { "book/${it.move.uci}" }) { bm ->
                        val legal = position.legalMoves.firstOrNull { it == bm.move }
                        BookRow(
                            san = legal?.let { position.san(it) } ?: bm.move.uci,
                            eval = bm.eval.text(),
                            modifier = Modifier.fillMaxWidth()
                                .clickable(enabled = legal != null && upToDate) { legal?.let(state::play) },
                        )
                    }
                }
                val found = yours
                val shown = found?.size ?: 0
                // No header over "None of your games...": the line says it all.
                if (found == null || found.isNotEmpty()) item {
                    Text(
                        // "Most recent" only when the list was cut at the limit;
                        // below it, the list holds every game.
                        when (shown) {
                            0 -> "Games reaching this position"
                            1 -> "1 game reaching this position"
                            EXPLORER_GAMES -> "Most recent $shown games reaching this position"
                            else -> "$shown games reaching this position"
                        },
                        Modifier.padding(top = 12.dp, bottom = 6.dp),
                        // As All Games' count line.
                        color = muted,
                    )
                    HorizontalDivider()
                }
                when {
                    found == null -> item { Text("Reading...", color = muted) }
                    found.isEmpty() -> item {
                        // The header's gap, so it stands apart from the book's moves.
                        Text("None of your games reached this position.", Modifier.padding(top = 12.dp), color = muted)
                    }
                    else -> items(found, key = { "game/${it.game.account.site}/${it.game.siteId}" }) { at ->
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

/** What the Explorer shows, all for one position, swapped in at once. */
private class Shown(
    val position: Position,
    val opening: Pair<String, String>?,
    val bookMoves: List<BookMove>,
    val games: List<GameAt>,
)

/** A book move: SAN and its evaluation from White's side (as the engine
 * panel writes scores). Only the board's own opening name is shown, in the
 * title: a name per move was too much to follow. */
@Composable
private fun BookRow(san: String, eval: String, modifier: Modifier) {
    Row(modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(san, Modifier.width(72.dp), fontWeight = FontWeight.SemiBold)
        Text(
            eval,
            Modifier.width(64.dp).padding(end = 12.dp),
            textAlign = TextAlign.End,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
        )
    }
}
