package io.github.cigizeta.mentes.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import io.github.cigizeta.mentes.VerticalScrollbarFor
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.cigizeta.mentes.games.AccountSummary
import io.github.cigizeta.mentes.games.label
import kotlinx.coroutines.launch

/**
 * All Games: for now the accounts with their game counts and the Sync
 * button (with a confirmation). Sync is never automatic: only the user
 * knows when a game has ended. The game list comes next.
 */
@Composable
fun AllGamesTab(state: AnalysisState, modifier: Modifier) {
    val games = state.games ?: return
    val scope = rememberCoroutineScope()
    var summaries by remember { mutableStateOf<List<AccountSummary>?>(null) }
    var syncing by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf(false) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    LaunchedEffect(state.gamesRevision) { summaries = games.summaries() }

    val scroll = rememberScrollState()
    Box(modifier) {
    Column(
        Modifier.fillMaxSize().padding(end = 12.dp).verticalScroll(scroll).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val list = summaries
            Text(
                when {
                    list == null -> "Reading..."
                    list.isEmpty() -> "No accounts: add your Lichess or Chess.com usernames in Settings (⚙)."
                    else -> "${list.sumOf { it.games }} games in ${list.size} account${if (list.size == 1) "" else "s"}"
                },
                Modifier.weight(1f),
                color = muted,
            )
            Button(onClick = { confirm = true }, enabled = !syncing && !summaries.isNullOrEmpty()) {
                Text(if (syncing) "Syncing..." else "Sync")
            }
        }
        summaries.orEmpty().forEach { Text("${it.account.label}: ${it.games} games") }
        progress?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = muted) }
    }
    VerticalScrollbarFor(scroll, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Sync your games?") },
            text = { Text("Mentes downloads the finished games of every account in Settings from Lichess and Chess.com.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    syncing = true
                    progress = "Starting..."
                    scope.launch {
                        try {
                            progress = games.syncAll { line -> progress = line }
                        } finally {
                            syncing = false
                            state.gamesChanged()
                        }
                    }
                }) { Text("Sync") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}
