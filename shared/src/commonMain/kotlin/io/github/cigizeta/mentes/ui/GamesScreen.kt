package io.github.cigizeta.mentes.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.cigizeta.mentes.chess.Color
import io.github.cigizeta.mentes.lichess.LichessClient
import io.github.cigizeta.mentes.lichess.LichessException
import io.github.cigizeta.mentes.lichess.PlayingGame
import io.github.cigizeta.mentes.lichess.correspondenceGames

private sealed interface GamesState {
    data object Loading : GamesState
    data class Loaded(val games: List<PlayingGame>) : GamesState
    data class Failed(val message: String) : GamesState
}

@Composable
fun GamesScreen(
    token: String?,
    onOpenSettings: () -> Unit,
    /** The open game, held by the caller: opening one changes the app's layout. */
    opened: PlayingGame?,
    onOpen: (PlayingGame?) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (token == null) {
        Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("No Lichess token yet.")
            Button(onClick = onOpenSettings) { Text("Open Settings") }
        }
        return
    }

    var refresh by remember { mutableIntStateOf(0) }
    var state by remember { mutableStateOf<GamesState>(GamesState.Loading) }
    opened?.let { game ->
        GameScreen(
            token = token,
            gameId = game.gameId,
            myColor = if (game.color == "black") Color.BLACK else Color.WHITE,
            onBack = { onOpen(null) },
            modifier = modifier,
        )
        return
    }

    LaunchedEffect(token, refresh) {
        state = GamesState.Loading
        val client = LichessClient(token)
        state = try {
            GamesState.Loaded(correspondenceGames(client.playing()))
        } catch (e: LichessException) {
            GamesState.Failed(e.message ?: "Unknown error.")
        } finally {
            client.close()
        }
    }

    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val header = when (val s = state) {
                is GamesState.Loaded -> "Your turn in ${s.games.count { it.isMyTurn }} games"
                GamesState.Loading -> "Loading..."
                is GamesState.Failed -> "Games"
            }
            Text(header, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = { refresh++ }, enabled = state != GamesState.Loading) { Text("Refresh") }
        }

        when (val s = state) {
            GamesState.Loading -> {}
            is GamesState.Failed -> Text(s.message, color = MaterialTheme.colorScheme.error)
            is GamesState.Loaded ->
                if (s.games.isEmpty()) {
                    Text("No ongoing correspondence games.")
                } else {
                    LazyColumn {
                        items(s.games, key = { it.gameId }) { game ->
                            GameRow(game, onClick = { onOpen(game) })
                            HorizontalDivider()
                        }
                    }
                }
        }
    }
}

@Composable
private fun GameRow(game: PlayingGame, onClick: () -> Unit) {
    val opponent = game.opponent
    val name = opponent.ai?.let { "Stockfish level $it" } ?: opponent.username.ifEmpty { "Anonymous" }
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                name + (opponent.rating?.let { " ($it)" } ?: ""),
                fontWeight = if (game.isMyTurn) FontWeight.Bold else FontWeight.Normal,
            )
            Text(
                "You play ${game.color}" + (game.lastMove.takeIf { it.isNotEmpty() }?.let { " · last move $it" } ?: ""),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (game.isMyTurn) {
            Text("Your turn", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        }
    }
}
