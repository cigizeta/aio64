package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.lichess.LichessToken
import io.github.cigizeta.aio64.lichess.REQUIRED_SCOPES
import io.github.cigizeta.aio64.localDate
import io.github.cigizeta.aio64.localDayOf
import io.github.cigizeta.aio64.todayUtcMillis

/**
 * The Lichess token in the portrait Settings: what it is for, then one
 * button to get it, or whose it is and how to remove it. The token itself is never seen. [status] is
 * what is going on or went wrong, [busy] while it goes on.
 */
@Composable
internal fun TokenSettings(
    owner: String?,
    /** Epoch milliseconds, or null when not known. */
    expires: Long?,
    status: String?,
    busy: Boolean,
    onGet: () -> Unit,
    onRemove: () -> Unit,
) {
    var removing by remember { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // The same with and without a token: what it is for and what it
        // allows matter as much once it is there.
        Text(
            "A Lichess token lets Aio64 play your correspondence games on Lichess, as you. " +
                "It is optional: everything else in Aio64 works without it.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Permissions()
        Text(
            "It gives no access to your password, e-mail or messages. It is stored encrypted, on this phone only, " +
                "and lasts about a year. You can revoke it at any time, here or on Lichess.",
            style = MaterialTheme.typography.bodyMedium,
        )
        HorizontalDivider(color = colors.outlineVariant)
        val expired = isExpired(expires)
        if (owner != null && !expired) {
            Text("Active for Lichess user $owner", fontWeight = FontWeight.Bold)
            expires?.let { Text("Expires on ${localDate(it)}", style = MaterialTheme.typography.bodyMedium) }
            OutlinedButton(onClick = { removing = true }) { Text("Revoke token", color = colors.error) }
        } else {
            // A new token takes the expired one's place.
            Text(
                if (owner != null && expires != null) "Expired on ${localDate(expires)}: get a new one" else "No token",
                fontWeight = FontWeight.Bold,
            )
            Button(onClick = onGet, enabled = !busy) { Text("Get token from Lichess") }
            Text(
                "Opens Lichess in the browser. Authorize Aio64 there, and you come back here. " +
                    "The Lichess account you use is added to Accounts if missing.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
        status?.let { Text(it, color = if (busy) colors.onSurfaceVariant else colors.error) }
        // No side padding: its text lines up with the rest.
        TextButton(
            onClick = { uri.openUri(LichessToken.MANAGE_URL) },
            contentPadding = PaddingValues(vertical = 8.dp),
        ) { Text("Authorized apps on Lichess") }
    }

    if (removing) {
        AlertDialog(
            onDismissRequest = { removing = false },
            title = { Text("Revoke the token?") },
            text = { Text("It stops working on Lichess and is deleted from this phone. You can get a new one at any time.") },
            confirmButton = {
                TextButton(onClick = {
                    removing = false
                    onRemove()
                }) { Text("Revoke", color = colors.error) }
            },
            dismissButton = { TextButton(onClick = { removing = false }) { Text("Cancel") } },
        )
    }
}

/** True from the day after [expires]; an unknown date counts as valid. */
internal fun isExpired(expires: Long?): Boolean = expires != null && localDayOf(expires) < todayUtcMillis()

/** Every permission the token has, and what for. */
@Composable
private fun Permissions() {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("It has exactly these permissions:",style = MaterialTheme.typography.bodyMedium)
        REQUIRED_SCOPES.sorted().forEach { scope ->
            Column {
                Text(scope, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                val purpose = when (scope) {
                    "board:play" -> "play moves, resign, offer draws, seek games"
                    "challenge:read" -> "list your challenges"
                    "challenge:write" -> "send, accept, decline and cancel challenges"
                    else -> null
                }
                purpose?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
