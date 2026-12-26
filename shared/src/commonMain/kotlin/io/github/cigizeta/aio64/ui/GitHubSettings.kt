package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.localDateTime

/** GitHub's pages where a token limited to one repository is made, and where
 * the tokens are listed and deleted. */
private const val NEW_TOKEN = "https://github.com/settings/personal-access-tokens/new"
private const val TOKENS = "https://github.com/settings/personal-access-tokens"

/** Settings' "Notes on GitHub": until connected, how to do it, step by step
 * (developer, 2026-12-26); then the account, the repository and the sync. */
@Composable
internal fun GitHubSettings(github: GitHubState) {
    val login = github.login
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Your notes can be saved in a private repository of yours on GitHub, and so be the same on all your devices.",
            // On return to the app (from copying the token) with nothing
            // focused, Android focuses the first thing that takes it: this
            // text, unseen, not the repository's field (developer,
            // 2026-12-26). Not focusable(), which would also scroll to it.
            Modifier.focusTarget(),
            style = MaterialTheme.typography.bodyMedium,
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        if (login == null) Steps(github) else Connected(github, login)
    }
}

@Composable
private fun Steps(github: GitHubState) {
    val uri = LocalUriHandler.current
    val colors = MaterialTheme.colorScheme
    val body = MaterialTheme.typography.bodyMedium
    Text("1. Create a private repository on GitHub for your notes, with a README.", style = body)
    Text("2. Type its name here.", style = body)
    RepositoryField(github)
    Text(
        "3. Create a token on GitHub. Under Repository access, choose \"Only select repositories\" and that repository alone; " +
            "under Permissions, add Contents, \"Read and write\".",
        style = body,
    )
    OutlinedButton(onClick = { uri.openUri(NEW_TOKEN) }) { Text("Create a token on GitHub") }
    Text("4. Paste it here.", style = body)
    var token by remember { mutableStateOf("") }
    OutlinedTextField(
        value = token,
        onValueChange = { token = it },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("GitHub token") },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
    )
    Button(onClick = { github.connect(token) }, enabled = token.isNotBlank() && github.repository != null && !github.connecting) {
        Text(if (github.connecting) "Connecting..." else "Connect")
    }
    // Also why a token that worked was dropped: found out by a sync.
    (github.problem ?: github.notes.syncProblem)?.let { Text(it, color = colors.error) }
    Text(
        "The token is stored encrypted, on this device only. Anybody who has it can read and change that repository.",
        style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant,
    )
}

@Composable
private fun Connected(github: GitHubState, login: String) {
    val uri = LocalUriHandler.current
    Text("Connected as $login", fontWeight = FontWeight.Bold)
    RepositoryField(github)
    if (github.repository != null) SyncNotes(github.notes)
    // Asked first, as for the Lichess token: GitHub never shows a token
    // again, so one removed by mistake means making another.
    var removing by remember { mutableStateOf(false) }
    if (removing) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Remove the token?") },
            text = {
                Text(
                    "It is deleted from this device only. Your notes stay here and on GitHub, but are no longer synced. " +
                        "GitHub does not show a token again: without a copy, you will need a new one.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        removing = false
                        github.disconnect()
                    },
                    enabled = !github.notes.busy,
                ) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { removing = false }) { Text("Cancel") } },
        )
    }
    OutlinedButton(onClick = { removing = true }, enabled = !github.notes.busy) {
        Text("Remove token", color = MaterialTheme.colorScheme.error)
    }
    Text(
        "Removing the token leaves your notes here and on GitHub. To delete the token itself, use GitHub's page.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    TextButton(onClick = { uri.openUri(TOKENS) }, contentPadding = PaddingValues(vertical = 8.dp)) {
        Text("Tokens on GitHub")
    }
}

/** The repository's name, and "Use" while it is not the one in use. */
@Composable
private fun RepositoryField(github: GitHubState) {
    var typed by remember(github.repository) { mutableStateOf(github.repository.orEmpty()) }
    var wrong by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = typed,
            onValueChange = {
                typed = it
                wrong = false
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Repository (owner/name)") },
            singleLine = true,
            isError = wrong,
            supportingText = if (wrong) ({ Text("Type it as owner/name.") }) else null,
        )
        if (typed != github.repository.orEmpty()) {
            Button(onClick = { wrong = !github.choose(typed) }, enabled = typed.isNotBlank() && !github.notes.busy) {
                Text("Use this repository")
            }
        }
    }
}

/** "Sync notes", with when it was last done or why it failed: here and on
 * the Notes page. */
@Composable
internal fun SyncNotes(notes: NotesState, modifier: Modifier = Modifier) {
    val small = MaterialTheme.typography.bodySmall
    val colors = MaterialTheme.colorScheme
    Column(modifier) {
        OutlinedButton(onClick = notes::sync, enabled = !notes.syncing) {
            Text(if (notes.syncing) "Syncing..." else "Sync notes")
        }
        notes.syncProblem?.let { Text(it, style = small, color = colors.error) }
        val waiting = notes.all().count { !it.isSaved }
        Text(
            listOfNotNull(
                notes.synced?.let { "Last synced at ${localDateTime(it)}" } ?: "Not synced yet",
                if (waiting > 0) "$waiting not saved" else null,
            ).joinToString("; "),
            style = small,
            color = colors.onSurfaceVariant,
        )
    }
}
