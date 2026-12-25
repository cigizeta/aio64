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
import io.github.cigizeta.aio64.lichess.MAX_WATCHED_ACCOUNTS
import io.github.cigizeta.aio64.lichess.TvGames
import kotlinx.coroutines.launch

/** The watched accounts in Settings, laid out as the monitored ones: each
 * with a trash button, which asks first (developer, 2026-12-25), and "Add
 * account", which opens a dialog. */
@Composable
internal fun WatchedAccountSettings(service: TvGames) {
    var adding by remember { mutableStateOf(false) }
    var toRemove by remember { mutableStateOf<String?>(null) }
    val accounts = service.accounts
    val small = MaterialTheme.typography.bodySmall
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column {
        Text(
            "Lichess accounts whose games you can watch live, in More, TV. Max $MAX_WATCHED_ACCOUNTS accounts.",
            Modifier.padding(bottom = 8.dp),
            style = small,
            color = muted,
        )
        if (accounts.isEmpty()) Text("No accounts yet.", Modifier.padding(vertical = 8.dp), color = muted)
        accounts.forEach { account ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(account, Modifier.weight(1f))
                TextButton(
                    onClick = { toRemove = account },
                    modifier = Modifier.semantics { contentDescription = "Remove $account" },
                ) { TrashIcon() }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        val full = accounts.size >= MAX_WATCHED_ACCOUNTS
        Button(onClick = { adding = true }, enabled = !full, modifier = Modifier.padding(top = 16.dp)) { Text("Add account") }
        if (full) Text("$MAX_WATCHED_ACCOUNTS accounts: remove one to add another.", style = small, color = muted)
    }
    if (adding) AddWatchedDialog(service, onClose = { adding = false })
    toRemove?.let { account ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Remove $account?") },
            text = { Text("Its games will no longer be shown on TV. You can add it again at any time.") },
            confirmButton = {
                TextButton(onClick = {
                    toRemove = null
                    service.remove(account)
                }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { toRemove = null }) { Text("Cancel") } },
        )
    }
}

/** Add asks Lichess first: the dialog closes when the player exists, else it
 * stays, with the reason and the name typed. */
@Composable
private fun AddWatchedDialog(service: TvGames, onClose: () -> Unit) {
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
        onDismissRequest = {},
        title = { Text("Add account") },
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
