package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.lichess.BotGames
import io.github.cigizeta.aio64.lichess.MAX_WATCHED_BOTS
import kotlinx.coroutines.launch

/** The watched bots in Settings, laid out as the accounts: each with a trash
 * button, which asks nothing first (nothing is lost with a bot), and "Add
 * bot", which opens a dialog. */
@Composable
internal fun WatchedBotSettings(service: BotGames) {
    var adding by remember { mutableStateOf(false) }
    val bots = service.bots
    val small = MaterialTheme.typography.bodySmall
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column {
        Text(
            "Lichess bots whose games you can watch live, in More, Bots. Max $MAX_WATCHED_BOTS bots.",
            Modifier.padding(bottom = 8.dp),
            style = small,
            color = muted,
        )
        if (bots.isEmpty()) Text("No bots yet.", Modifier.padding(vertical = 8.dp), color = muted)
        bots.forEach { bot ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(bot, Modifier.weight(1f))
                TextButton(
                    onClick = { service.remove(bot) },
                    modifier = Modifier.semantics { contentDescription = "Remove $bot" },
                ) { TrashIcon() }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        val full = bots.size >= MAX_WATCHED_BOTS
        Button(onClick = { adding = true }, enabled = !full, modifier = Modifier.padding(top = 16.dp)) { Text("Add bot") }
        if (full) Text("$MAX_WATCHED_BOTS bots: remove one to add another.", style = small, color = muted)
    }
    if (adding) AddBotDialog(service, onClose = { adding = false })
}

/** Add asks Lichess first: the dialog closes when the player is a bot, else
 * it stays, with the reason and the name typed. */
@Composable
private fun AddBotDialog(service: BotGames, onClose: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    // Closing the dialog cancels a check under way: nothing is added.
    val scope = rememberCoroutineScope()
    fun add() {
        checking = true
        problem = null
        scope.launch {
            problem = service.add(name)
            checking = false
            if (problem == null) onClose()
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Add bot") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; problem = null },
                label = { Text("Lichess username") },
                singleLine = true,
                enabled = !checking,
                isError = problem != null,
                supportingText = (problem ?: if (checking) "Checking..." else null)?.let { { Text(it) } },
                // A username is not a sentence: no capital, no corrections.
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = ::add, enabled = name.isNotBlank() && !checking) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}
