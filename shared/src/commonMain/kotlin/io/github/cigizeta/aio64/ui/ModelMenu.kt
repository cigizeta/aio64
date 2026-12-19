package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.background
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight

/**
 * The list that drops down from Explain's model, in Settings and on the
 * Explain tab: the models the server lists, the chosen one marked. Connects
 * first when needed.
 */
@Composable
internal fun ModelMenu(
    state: AnalysisState,
    expanded: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(expanded) { if (expanded) state.connectExplain() }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    DropdownMenu(expanded = expanded, onDismissRequest = onClose, modifier = modifier) {
        when (val status = state.models.status) {
            is ExplainModels.Status.Connected -> status.models.forEach { model ->
                val chosen = model == state.explainModel
                DropdownMenuItem(
                    text = { Text(model, fontWeight = if (chosen) FontWeight.Bold else null) },
                    onClick = {
                        state.setExplain(state.explainUrl, model)
                        onClose()
                    },
                    modifier = if (chosen) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier,
                )
            }
            ExplainModels.Status.Connecting ->
                DropdownMenuItem(text = { Text("Connecting...", color = muted) }, onClick = {}, enabled = false)
            is ExplainModels.Status.Failed -> {
                DropdownMenuItem(
                    text = { Text(status.message, color = MaterialTheme.colorScheme.error) },
                    onClick = {},
                    enabled = false,
                )
                // The menu stays open, to show how it goes.
                DropdownMenuItem(text = { Text("Retry") }, onClick = { state.connectExplain(again = true) })
            }
            // On the Explain tab only: in Settings the name is typed then.
            ExplainModels.Status.NoList -> DropdownMenuItem(
                text = { Text("The server lists no models: type the name in Settings > Explain.", color = muted) },
                onClick = {},
                enabled = false,
            )
            ExplainModels.Status.Idle -> DropdownMenuItem(
                text = { Text("Check the address in Settings > Explain.", color = muted) },
                onClick = {},
                enabled = false,
            )
        }
    }
}
