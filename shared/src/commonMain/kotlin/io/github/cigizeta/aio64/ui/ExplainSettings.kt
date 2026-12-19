package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.explain.EndpointUrl

/** Neither an address nor a model's name is a sentence: no capital, no
 * corrections. */
private val PLAIN_TEXT = KeyboardOptions(
    capitalization = KeyboardCapitalization.None,
    autoCorrectEnabled = false,
    imeAction = ImeAction.Done,
)

/**
 * Settings > Explain, on the desktop and on the phone: the server's address
 * and the model, chosen from the server's list. Two filled fields of the full
 * width, after Vesus's filters. It connects by itself, on opening and when
 * the address is finished, never while typing: that would try half-written
 * addresses, and bring up Android's permission question too early. With
 * [onPhone], what differs there is explained.
 */
@Composable
fun ExplainSettings(state: AnalysisState, onPhone: Boolean = false) {
    var baseUrl by remember { mutableStateOf(state.explainUrl) }
    var focused by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current

    /** The address is finished: saves it and connects. */
    fun submit(again: Boolean = false) {
        state.setExplain(baseUrl.trim(), state.explainModel)
        state.connectExplain(again)
    }
    LaunchedEffect(Unit) { state.connectExplain(again = true) }
    // Leaving with an address not finished: it is saved all the same.
    DisposableEffect(Unit) { onDispose { state.setExplain(baseUrl.trim(), state.explainModel) } }

    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val small = MaterialTheme.typography.bodySmall

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            "Any OpenAI-compatible server that needs no key, such as Ollama or LM Studio. Aio64 never uses API keys.",
            style = small,
            color = muted,
        )
        Column {
            val refusal = if (baseUrl.isBlank()) null else EndpointUrl.refusal(baseUrl)
            TextField(
                value = baseUrl,
                onValueChange = {
                    if (it.trim() != baseUrl.trim()) state.models.forget()
                    baseUrl = it
                },
                label = { Text("Base URL") },
                singleLine = true,
                isError = refusal != null,
                // On the phone the text at the bottom has the example. It is
                // no placeholder: that would go away once an address is typed.
                supportingText = (
                    refusal ?: EndpointUrl.note(baseUrl)
                        ?: if (onPhone) null else "Example: http://localhost:11434/v1"
                    )?.let { { Text(it) } },
                keyboardOptions = PLAIN_TEXT.copy(keyboardType = KeyboardType.Uri),
                keyboardActions = KeyboardActions(onDone = {
                    submit()
                    focus.clearFocus()
                }),
                modifier = Modifier.fillMaxWidth().onFocusChanged {
                    if (focused && !it.isFocused) submit()
                    focused = it.isFocused
                },
            )
            if (baseUrl.isNotBlank() && refusal == null) ConnectionLine(state.models.status, onRetry = { submit(again = true) })
        }
        // As typed, not as saved: an address just cleared has no model.
        val usable = baseUrl.isNotBlank() && EndpointUrl.refusal(baseUrl) == null
        ModelField(state, enabled = usable, onOpen = { submit() })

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

/** How the connection goes, under the address; nothing while the address is
 * being edited. Retry is for a server started, or repaired, meanwhile. */
@Composable
private fun ConnectionLine(status: ExplainModels.Status, onRetry: () -> Unit) {
    if (status == ExplainModels.Status.Idle) return
    val failed = status is ExplainModels.Status.Failed
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            when (status) {
                ExplainModels.Status.Idle -> ""
                ExplainModels.Status.Connecting -> "Connecting..."
                is ExplainModels.Status.Connected ->
                    if (status.models.size == 1) "Connected, 1 model." else "Connected, ${status.models.size} models."
                ExplainModels.Status.NoList ->
                    "The server answers, but lists no models. Most addresses end in /v1; if yours is " +
                        "right, type the model's name."
                is ExplainModels.Status.Failed -> status.message
            },
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (failed || status == ExplainModels.Status.NoList) TextButton(onClick = onRetry) { Text("Retry") }
    }
}

/**
 * The model: a field whose list drops down under it, as wide as the field.
 * Only when the server has no list is the name typed instead. [onOpen] is called before the list opens. Not
 * [enabled] (no usable address), it is empty and gray: a model is one of a
 * server's.
 */
@Composable
private fun ModelField(state: AnalysisState, enabled: Boolean, onOpen: () -> Unit) {
    if (!enabled) {
        TextField(
            value = "",
            onValueChange = {},
            enabled = false,
            label = { Text("Model") },
            singleLine = true,
            trailingIcon = { DropTriangle() },
            modifier = Modifier.fillMaxWidth(),
        )
        return
    }
    var open by remember { mutableStateOf(false) }
    val field = remember { FocusRequester() }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = maxWidth
        if (state.models.status == ExplainModels.Status.NoList) {
            TypedModel(state)
        } else {
            val missing = state.models.lacks(state.explainModel)
            TextField(
                value = state.explainModel,
                onValueChange = {},
                readOnly = true,
                label = { Text("Model") },
                singleLine = true,
                trailingIcon = { DropTriangle() },
                isError = missing,
                supportingText = if (missing) {
                    { Text("Not on this server.") }
                } else {
                    null
                },
                modifier = Modifier.fillMaxWidth().focusRequester(field),
            )
            // A read-only field keeps the taps for itself: this takes them,
            // so that the whole field opens the list. The focus goes to the
            // field by hand, or the cursor would stay in the address.
            Box(
                Modifier
                    .matchParentSize()
                    .semantics { contentDescription = "Choose the model" }
                    .clickable(role = Role.DropdownList) {
                        field.requestFocus()
                        onOpen()
                        open = true
                    },
            )
            ModelMenu(state, open, onClose = { open = false }, Modifier.width(width))
        }
    }
}

/** The model's name typed by hand, applied on Done and on leaving the
 * field. */
@Composable
private fun TypedModel(state: AnalysisState) {
    var name by remember { mutableStateOf(state.explainModel) }
    var focused by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current

    fun apply() = state.setExplain(state.explainUrl, name)
    DisposableEffect(Unit) { onDispose { apply() } }

    TextField(
        value = name,
        onValueChange = { name = it },
        label = { Text("Model") },
        singleLine = true,
        keyboardOptions = PLAIN_TEXT,
        keyboardActions = KeyboardActions(onDone = {
            apply()
            focus.clearFocus()
        }),
        modifier = Modifier.fillMaxWidth().onFocusChanged {
            if (focused && !it.isFocused) apply()
            focused = it.isFocused
        },
    )
}
