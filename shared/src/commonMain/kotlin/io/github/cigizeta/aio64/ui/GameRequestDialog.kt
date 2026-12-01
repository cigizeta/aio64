package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.lichess.DAYS_PER_MOVE
import io.github.cigizeta.aio64.lichess.GameRequest

/**
 * The settings of a correspondence game Aio64 asks for, as a seek or a
 * challenge: days per move (never unlimited), rated or casual, color.
 * Standard chess only. Starts from [initial] (the last choices).
 */
@Composable
fun GameRequestDialog(
    title: String,
    send: String,
    initial: GameRequest,
    onSend: (GameRequest) -> Unit,
    onClose: () -> Unit,
) {
    var days by remember { mutableStateOf(initial.days) }
    var rated by remember { mutableStateOf(initial.rated) }
    var color by remember { mutableStateOf(initial.color) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Standard chess, correspondence.", style = MaterialTheme.typography.bodySmall)
                Choices("Days per move", DAYS_PER_MOVE, days, { it.toString() }) { days = it }
                Choices("Mode", listOf(true, false), rated, { if (it) "Rated" else "Casual" }) { rated = it }
                Choices("Color", listOf("random", "white", "black"), color, { it.replaceFirstChar(Char::uppercase) }) { color = it }
            }
        },
        confirmButton = { TextButton(onClick = { onSend(GameRequest(days, rated, color)) }) { Text(send) } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

@Composable
private fun <T> Choices(label: String, values: List<T>, selected: T, name: (T) -> String, onPick: (T) -> Unit) {
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Row(verticalAlignment = Alignment.CenterVertically) {
            values.forEach { v ->
                Row(Modifier.clickable { onPick(v) }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = v == selected, onClick = { onPick(v) })
                    Text(name(v))
                }
            }
        }
    }
}
