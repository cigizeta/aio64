package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import io.github.cigizeta.aio64.games.AccountSummary
import io.github.cigizeta.aio64.games.title
import io.github.cigizeta.aio64.settings.Account
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * ☰ Sync games: a confirmation, then the sync, its title's dots moving and
 * each site's new games counted one by one as they are stored; then "Sync
 * finished" with the counts and the problems, if any (no time: the dialog
 * is seen as it ends). While it runs, Stop ends it and closes the dialog
 * (the games stored so far stay); a tap outside does nothing, as the sync
 * lives with the dialog.
 */
@Composable
fun SyncGamesDialog(state: AnalysisState, onClose: () -> Unit) {
    val games = state.games
    val scope = rememberCoroutineScope()
    var phase by remember { mutableStateOf(Phase.Confirm) }
    var summaries by remember { mutableStateOf<List<AccountSummary>?>(null) }
    var problems by remember { mutableStateOf("") }
    // New games by account during the sync.
    var extra by remember { mutableStateOf(mapOf<Account, Int>()) }
    LaunchedEffect(games) {
        summaries = games?.summaries()
    }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val small = MaterialTheme.typography.bodySmall

    AlertDialog(
        onDismissRequest = { if (phase != Phase.Running) onClose() },
        title = {
            when (phase) {
                Phase.Confirm -> Text("Sync games?")
                Phase.Running -> MovingDots("Syncing games")
                Phase.Done -> Text("Sync finished")
            }
        },
        text = {
            Column {
                val list = summaries
                when {
                    games == null -> Text("Games are not available here.")
                    list != null && list.isEmpty() -> Text("No accounts: add them in Settings.")
                    phase == Phase.Confirm -> Text(
                        "Aio64 downloads the finished games of every account in Settings from Chess.com and Lichess. " +
                            "It also does so once a day by itself.",
                    )
                }
                if (phase != Phase.Confirm && list != null) {
                    // Sites in alphabetical order (developer): Chess.com, then Lichess.
                    list.groupBy { it.account.site }.toList().sortedBy { it.first.title.lowercase() }.forEach { (site, accounts) ->
                        // Only the games this sync added (developer): totals
                        // would climb past the limit, then drop at the end.
                        val new = accounts.sumOf { extra[it.account] ?: 0 }
                        Text("${site.title}: $new new game${if (new == 1) "" else "s"}", style = small, color = muted)
                    }
                }
                if (phase == Phase.Done && problems.isNotEmpty()) {
                    Text(problems, style = small, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            when (phase) {
                Phase.Confirm -> TextButton(
                    enabled = games != null && !summaries.isNullOrEmpty(),
                    onClick = {
                        val service = games ?: return@TextButton
                        phase = Phase.Running
                        scope.launch {
                            try {
                                // Each step is stored before it is reported:
                                // re-reading the totals makes them grow.
                                // Each new game adds one to its site's total, as
                                // it is stored.
                                problems = service.syncAll(added = { account ->
                                    scope.launch { extra = extra + (account to (extra[account] ?: 0) + 1) }
                                }) {}
                                phase = Phase.Done
                            } finally {
                                // Also when cancelled: the lists show what arrived.
                                state.gamesChanged()
                            }
                        }
                    },
                ) { Text("Sync") }
                // Leaving the dialog cancels its scope, and with it the sync.
                // Stop, not Cancel: what arrived stays (developer).
                Phase.Running -> TextButton(onClick = onClose) { Text("Stop") }
                Phase.Done -> TextButton(onClick = onClose) { Text("Close") }
            }
        },
        dismissButton = if (phase == Phase.Confirm) {
            { TextButton(onClick = onClose) { Text("Cancel") } }
        } else {
            null
        },
    )
}

/** [text] followed by one, two, three dots in turn; the dots not shown yet
 * take their room, so the text does not move. */
@Composable
private fun MovingDots(text: String) {
    var shown by remember { mutableIntStateOf(1) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(400)
            shown = shown % 3 + 1
        }
    }
    Text(
        buildAnnotatedString {
            append(text)
            append(".".repeat(shown))
            withStyle(SpanStyle(color = Color.Transparent)) { append(".".repeat(3 - shown)) }
        },
    )
}

private enum class Phase { Confirm, Running, Done }
