package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.games.GameLine
import io.github.cigizeta.aio64.lichess.Player
import io.github.cigizeta.aio64.lichess.TvGame
import io.github.cigizeta.aio64.settings.Site
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** TV: the real-time games the watched accounts are playing (the accounts are
 * listed in Settings, developer, 2026-12-24): a screen in place of the app,
 * as About. Lichess is asked only while it is in sight. */
@Composable
internal fun TvScreen(state: AnalysisState, onBack: () -> Unit) {
    val service = state.tv
    Column(Modifier.fillMaxSize()) {
        TopBar("TV", { TvIcon() }, onBack = onBack)
        if (service == null) return@Column
        // Not a key of the effect: out of sight, Android draws nothing, so a
        // new key would not be seen and the reads would go on.
        LaunchedEffect(service) {
            snapshotFlow { state.inSight }.collectLatest { inSight -> if (inSight) service.poll() }
        }
        Column(
            // The other lists' margins.
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            val small = MaterialTheme.typography.bodySmall
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            val games = service.games
            val problem = service.problem
            when {
                service.accounts.isEmpty() ->
                    Text("No watched accounts yet. Add them in Settings, Watched accounts.", style = small, color = muted)
                problem != null ->
                    Text("The games could not be read. $problem", style = small, color = MaterialTheme.colorScheme.error)
                games == null -> Text("Reading...", style = small, color = muted)
                games.isEmpty() -> Text("No watched account is playing.", style = small, color = muted)
                else -> games.forEach { game ->
                    // A variant's game is listed only.
                    val open = { state.openWatched(game, service.accounts) }.takeIf { game.variant == null }
                    GameLineRow(game.toLine(service.accounts), Modifier.fillMaxWidth(), onOpen = open)
                }
            }
        }
    }
}

/** Reads the stream of the watched game on the board while it runs and is
 * in sight; nothing on any other board. */
@Composable
internal fun WatchGame(state: AnalysisState) {
    state.revision
    val service = state.tv ?: return
    val gameId = state.tree.watched?.takeIf { !it.over }?.gameId ?: return
    LaunchedEffect(service, gameId) {
        snapshotFlow { state.inSight }.collectLatest { inSight ->
            if (inSight) coroutineScope {
                var settling: Job? = null
                try {
                    service.watch(gameId, onDrop = state::watchedDropped) { update ->
                        settling?.cancel()
                        state.watchedArrived(update)
                        settling = launch {
                            delay(SETTLE_MILLIS)
                            state.watchedSettled()
                        }
                    }
                } finally {
                    // The game over, or its board left.
                    settling?.cancel()
                    state.watchedSettled()
                }
            }
        }
    }
}

/** Without a new line for this long, a stream has told all it had. */
private const val SETTLE_MILLIS = 250L

/** A watched account's game as a game row, as in the other two lists
 * (developer, 2026-12-24): the time control on line 1, the watched [accounts]
 * in bold. */
private fun TvGame.toLine(accounts: List<String>): GameLine {
    fun watched(player: Player?) = player != null && accounts.any { it.equals(player.name, ignoreCase = true) }
    val white = players?.white
    val black = players?.black
    return GameLine(
        date = clock,
        // The players not known yet, for a moment: the account alone,
        // without a title, as it may be a person's or a bot's.
        white = white?.name ?: account,
        whiteTitle = white?.title,
        whiteElo = white?.rating,
        black = black?.name.orEmpty(),
        blackTitle = black?.title,
        blackElo = black?.rating,
        result = "*",
        where = variant?.let { "${variantName(it)}, not supported" }.orEmpty(),
        mine = null,
        whiteIsYou = players == null || watched(white),
        blackIsYou = watched(black),
        site = Site.Lichess,
    )
}

/** Lichess's variant keys, in words. */
private fun variantName(key: String): String = when (key) {
    "chess960" -> "Chess960"
    "fromPosition" -> "From position"
    "kingOfTheHill" -> "King of the Hill"
    "threeCheck" -> "Three-check"
    "racingKings" -> "Racing Kings"
    else -> key.replaceFirstChar { it.uppercase() }
}
