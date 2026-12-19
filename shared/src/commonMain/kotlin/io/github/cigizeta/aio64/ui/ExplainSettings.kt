package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.explain.EndpointUrl
import io.github.cigizeta.aio64.explain.ExplainException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The fields are applied this long after the last keystroke. */
private const val APPLY_DELAY_MS = 600L

/**
 * Settings > Explain, on the desktop and on the phone: the base URL and the
 * model, applied shortly after typing stops and on leaving, and Test.
 * [test] gives a message when the server answers, else fails with
 * [ExplainException]. With [onPhone], what differs there is explained.
 */
@Composable
fun ExplainSettings(
    savedUrl: String,
    savedModel: String,
    onChange: (baseUrl: String, model: String) -> Unit,
    test: suspend (baseUrl: String, model: String) -> String,
    onPhone: Boolean = false,
) {
    var baseUrl by remember { mutableStateOf(savedUrl) }
    var model by remember { mutableStateOf(savedModel) }
    var applied by remember { mutableStateOf(savedUrl to savedModel) }
    var message by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val currentOnChange by rememberUpdatedState(onChange)

    fun apply() {
        val now = baseUrl.trim() to model.trim()
        if (now == applied) return
        applied = now
        currentOnChange(now.first, now.second)
    }
    LaunchedEffect(baseUrl, model) {
        delay(APPLY_DELAY_MS)
        apply()
    }
    DisposableEffect(Unit) { onDispose { apply() } }

    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val small = MaterialTheme.typography.bodySmall
    // Neither an address nor a model's name is a sentence.
    val plainText = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "Any OpenAI-compatible server that needs no key, such as Ollama or LM Studio. Aio64 never uses API keys.",
            style = small,
            color = muted,
        )
        val refusal = if (baseUrl.isBlank()) null else EndpointUrl.refusal(baseUrl)
        OutlinedTextField(
            value = baseUrl,
            onValueChange = { baseUrl = it; message = null },
            label = { Text("Base URL") },
            singleLine = true,
            enabled = !testing,
            isError = refusal != null,
            // The example stays while an address is typed or saved: a
            // placeholder would go away exactly when it is needed.
            supportingText = {
                Text(
                    refusal ?: EndpointUrl.note(baseUrl)
                        ?: if (onPhone) "Example: http://my-pc:11434/v1" else "Example: http://localhost:11434/v1",
                )
            },
            keyboardOptions = plainText.copy(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = model,
            onValueChange = { model = it; message = null },
            label = { Text("Model") },
            singleLine = true,
            enabled = !testing,
            keyboardOptions = plainText,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(
            enabled = baseUrl.isNotBlank() && refusal == null && !testing,
            onClick = {
                testing = true
                failed = false
                message = "Testing..."
                scope.launch {
                    try {
                        message = test(baseUrl.trim(), model.trim())
                    } catch (e: ExplainException) {
                        message = e.message
                        failed = true
                    } finally {
                        testing = false
                    }
                }
            },
        ) { Text("Test") }
        message?.let { Text(it, style = small, color = if (failed) MaterialTheme.colorScheme.error else muted) }
        if (onPhone) {
            Text(
                "For Ollama on your PC, write http://my-pc:11434/v1, with the PC's name or IP address in place of " +
                    "my-pc (localhost is the phone itself). The server must " +
                    "accept other devices, and the PC's firewall must let them in. Ollama does after setting " +
                    "OLLAMA_HOST to 0.0.0.0:11434 on the PC and restarting it. It asks for no password: do this " +
                    "only on a network you trust.",
                style = small,
                color = muted,
            )
        }
    }
}
