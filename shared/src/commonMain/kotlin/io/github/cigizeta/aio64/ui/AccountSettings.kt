package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.games.MAX_ACCOUNTS
import io.github.cigizeta.aio64.games.MAX_GAMES_PER_ACCOUNT
import io.github.cigizeta.aio64.games.inOrder
import io.github.cigizeta.aio64.games.label
import io.github.cigizeta.aio64.games.title
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.Site
import kotlinx.coroutines.launch

/**
 * The monitored accounts in the portrait Settings: each with a trash button, which
 * asks first, and "Add account", which opens a dialog. [checkAccount] gives
 * null when the account exists on its site, else a message.
 */
@Composable
internal fun AccountSettings(
    accounts: List<Account>,
    /** The Lichess account owning the Lichess token, or null. */
    tokenOwner: String?,
    checkAccount: suspend (Account) -> String?,
    onAdd: (Account) -> Unit,
    onDelete: (Account) -> Unit,
) {
    fun hasToken(account: Account) =
        account.site == Site.Lichess && account.username.equals(tokenOwner, ignoreCase = true)
    var adding by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<Account?>(null) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column {
        Text(
            "Accounts whose finished games are synced. Max $MAX_ACCOUNTS accounts. Max $MAX_GAMES_PER_ACCOUNT games per account.",
            Modifier.padding(bottom = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = muted,
        )
        if (accounts.isEmpty()) Text("No accounts yet.", Modifier.padding(vertical = 8.dp), color = muted)
        accounts.inOrder().forEach { account ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(account.label)
                    if (hasToken(account)) Text("Lichess token", style = MaterialTheme.typography.bodySmall, color = muted)
                }
                TextButton(
                    onClick = { toDelete = account },
                    modifier = Modifier.semantics { contentDescription = "Delete ${account.label}" },
                ) { TrashIcon() }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        Button(
            onClick = { adding = true },
            enabled = accounts.size < MAX_ACCOUNTS,
            modifier = Modifier.padding(top = 16.dp),
        ) { Text("Add account") }
        if (accounts.size >= MAX_ACCOUNTS) {
            Text("$MAX_ACCOUNTS accounts: delete one to add another.", style = MaterialTheme.typography.bodySmall, color = muted)
        }
    }

    if (adding) AddAccountDialog(accounts, checkAccount, onAdd, onClose = { adding = false })
    toDelete?.let { account ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Delete ${account.label}?") },
            text = {
                Text(
                    "Its games will be deleted from this phone. They stay on ${account.site.title}, " +
                        "and a later Sync can download them again." +
                        if (hasToken(account)) " Its Lichess token is revoked too." else "",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    toDelete = null
                    onDelete(account)
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } },
        )
    }
}

/** Site and username. Add asks the site first: the dialog closes when the
 * player exists, else it stays, with the reason and the text typed. */
@Composable
private fun AddAccountDialog(
    accounts: List<Account>,
    checkAccount: suspend (Account) -> String?,
    onAdd: (Account) -> Unit,
    onClose: () -> Unit,
) {
    var site by remember { mutableStateOf(Site.Lichess) }
    var name by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    // Closing the dialog cancels a check under way: nothing is added.
    val scope = rememberCoroutineScope()

    fun add() {
        val account = Account(site, name.trim())
        if (accounts.any { it.site == account.site && it.username.equals(account.username, ignoreCase = true) }) {
            problem = "Already in the list."
            return
        }
        checking = true
        problem = null
        scope.launch {
            val answer = checkAccount(account)
            checking = false
            if (answer == null) {
                onAdd(account)
                onClose()
            } else {
                problem = answer
            }
        }
    }

    AlertDialog(
        onDismissRequest = {},
        title = { Text("Add account") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Site.entries.forEach {
                        Row(
                            Modifier.heightIn(min = 48.dp).selectable(
                                selected = site == it,
                                enabled = !checking,
                                role = Role.RadioButton,
                                onClick = { site = it; problem = null },
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = site == it, onClick = null)
                            Text(it.title, Modifier.padding(start = 8.dp))
                        }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; problem = null },
                    label = { Text("Username") },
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
            }
        },
        confirmButton = {
            TextButton(onClick = ::add, enabled = name.isNotBlank() && !checking) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}
