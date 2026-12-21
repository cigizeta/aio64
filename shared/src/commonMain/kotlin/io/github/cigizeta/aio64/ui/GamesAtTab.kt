package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.games.GameAt
import io.github.cigizeta.aio64.games.toLine
import io.github.cigizeta.aio64.settings.Account
import kotlinx.coroutines.launch

/** How many games the tab lists: the most recent ones. */
private const val GAMES_AT = 10

/**
 * Games at this position: the [GAMES_AT] most recent games of the followed
 * accounts (the ones in Settings) that reached the board's position, each
 * once. No filters, totals or Sync here: Sync is in the ☰ menu. A followed
 * player's name is bold; the result square shows only when a single player
 * of the game is followed. A tap on the row opens the game on a new board, at its end.
 */
@Composable
fun GamesAtTab(state: AnalysisState, modifier: Modifier) {
    val games = state.games
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val scope = rememberCoroutineScope()
    // The board's move is not observable by itself.
    state.revision
    val hash = state.tree.current.position.zobrist
    var followed by remember { mutableStateOf<List<Account>?>(null) }
    var rows by remember { mutableStateOf<List<GameAt>?>(null) }
    LaunchedEffect(games, hash, state.gamesRevision) {
        if (games == null) return@LaunchedEffect
        // Never show the previous position's games while this one is read.
        rows = null
        followed = games.summaries().map { it.account }
        rows = games.gamesAt(hash, GAMES_AT)
    }

    // The heading is the list's first item, so it scrolls away with the games.
    val accounts = followed
    val list = rows
    LazyColumn(modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        item {
            Text(
                "Most recent games at this position",
                Modifier.padding(bottom = 6.dp),
                style = MaterialTheme.typography.titleSmall,
            )
        }
        when {
            games == null -> item { Text("Games are not available here.", color = muted) }
            accounts == null || list == null -> item { Text("Reading...", color = muted) }
            accounts.isEmpty() -> item { Text("No accounts: add them in Settings.", color = muted) }
            list.isEmpty() -> item { Text("No games of followed accounts at this position.", color = muted) }
            else -> items(list, key = { "${it.game.account.site}/${it.game.siteId}" }) { at ->
                val game = at.game
                GameLineRow(
                    game.toLine(accounts),
                    Modifier.fillMaxWidth(),
                    onOpen = {
                        scope.launch {
                            val record = games.game(game.account, game.siteId)
                            if (record == null) state.notice = "This game is no longer stored." else state.openPlayed(record)
                        }
                    },
                    onPlayer = state::showProfile,
                )
            }
        }
    }
}
