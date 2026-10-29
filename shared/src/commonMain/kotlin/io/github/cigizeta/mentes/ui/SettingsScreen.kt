package io.github.cigizeta.mentes.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.cigizeta.mentes.lichess.LichessClient
import io.github.cigizeta.mentes.lichess.LichessException
import io.github.cigizeta.mentes.lichess.REQUIRED_SCOPE
import io.github.cigizeta.mentes.lichess.ScopeCheck
import io.github.cigizeta.mentes.lichess.checkScopes
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    token: String?,
    onTokenSaved: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    // The old token stays in use until a new one passes the check.
    var replacing by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var username by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(token) {
        username = null
        if (token == null) return@LaunchedEffect
        val client = LichessClient(token)
        try {
            username = client.account().username
        } catch (e: LichessException) {
            message = e.message
        } finally {
            client.close()
        }
    }

    Column(
        modifier = modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Lichess", style = MaterialTheme.typography.titleLarge)

        if (token != null) {
            Text(username?.let { "Signed in as $it" } ?: "Signed in")
        }
        if (token != null && !replacing) {
            OutlinedButton(onClick = {
                message = null
                replacing = true
            }) { Text("Replace token") }
        } else {
            Text("Paste a Lichess token created with only the $REQUIRED_SCOPE scope.")
            OutlinedTextField(
                value = input,
                onValueChange = { input = it.trim() },
                label = { Text("Token") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                enabled = input.isNotEmpty() && !busy,
                onClick = {
                    busy = true
                    message = null
                    val candidate = input
                    scope.launch {
                        val client = LichessClient(candidate)
                        try {
                            val info = client.testToken()
                            message = when {
                                info == null -> "Lichess does not know this token."
                                else -> when (val check = checkScopes(info.scopes)) {
                                    ScopeCheck.Accepted -> {
                                        input = ""
                                        replacing = false
                                        onTokenSaved(candidate)
                                        null
                                    }
                                    is ScopeCheck.Refused ->
                                        "Refused: this token has the scopes " +
                                            "[${check.scopes.joinToString()}]. Create a token with only " +
                                            "$REQUIRED_SCOPE at lichess.org/account/oauth/token."
                                }
                            }
                        } catch (e: LichessException) {
                            message = e.message
                        } finally {
                            client.close()
                            busy = false
                        }
                    }
                },
            ) { Text(if (busy) "Checking..." else "Save") }
            if (replacing) {
                OutlinedButton(enabled = !busy, onClick = {
                    input = ""
                    message = null
                    replacing = false
                }) { Text("Cancel") }
            }
        }

        message?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        Text("About", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 16.dp))
        Text("Mentes is free software under the GNU Affero General Public License, version 3.")
        Text("Chess pieces: \"cburnett\" set by Colin M.L. Burnett, GPLv2 or later, as distributed by Lichess.")
    }
}
