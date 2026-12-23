package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.games.GameRecord
import io.github.cigizeta.aio64.lichess.endedText

/** The dialogs shown over either screen: promotion, game over, a notice. */
@Composable
internal fun ScreenDialogs(state: AnalysisState) {
    if (state.promotionChoices.isNotEmpty()) PromotionDialog(state)
    // A restored playing board whose game ended in an earlier run: its
    // record is read, so that the dialog below shows.
    val over = state.liveIsOver()
    LaunchedEffect(over, state.tree.live?.gameId) { if (over) state.loadEnded() }
    state.endedOnBoard()?.let { record -> GameOverDialog(state, record) }
    state.notice?.let { message ->
        AlertDialog(
            onDismissRequest = { state.notice = null },
            confirmButton = { TextButton(onClick = { state.notice = null }) { Text("OK") } },
            text = { Text(message) },
        )
    }
}

/**
 * The playing board's game has ended: the result from your side, as the
 * notification says it ("Bob (1900): You won by resignation."). OK, or a
 * tap outside, turns the board to analysis ([AnalysisState.closeEnded]).
 */
@Composable
private fun GameOverDialog(state: AnalysisState, record: GameRecord) {
    val me = when (state.tree.live?.myColor) {
        Color.BLACK -> record.black
        else -> record.white
    }
    val (opponent, outcome) = endedText(record, me)
    AlertDialog(
        onDismissRequest = state::closeEnded,
        confirmButton = { TextButton(onClick = state::closeEnded) { Text("OK") } },
        title = { Text("Game over") },
        text = { Text("$opponent: $outcome") },
    )
}

@Composable
private fun PromotionDialog(state: AnalysisState) {
    AlertDialog(
        onDismissRequest = state::cancelPromotion,
        confirmButton = {},
        dismissButton = { TextButton(onClick = state::cancelPromotion) { Text("Cancel") } },
        title = { Text("Promote to") },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (move in state.promotionChoices) {
                    val name = move.promotion?.name?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "?"
                    TextButton(onClick = { state.play(move) }) { Text(name) }
                }
            }
        },
    )
}

/** Asks before deleting the board's move and everything after it. */
@Composable
internal fun DeleteDialog(state: AnalysisState, onClose: () -> Unit) {
    val node = state.tree.current
    val n = state.movesFromHere()
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Delete from ${moveLabel(node)}?") },
        text = {
            Text(
                if (n == 1) {
                    "This move will be deleted."
                } else {
                    "This move and everything after it will be deleted: $n moves, variations included."
                },
            )
        },
        confirmButton = {
            TextButton(onClick = {
                onClose()
                state.deleteFromHere()
            }) { Text("Delete") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

/** A text area for a FEN or a PGN, focused on open. Open reads it: on
 * success the box closes and the new tree is current; otherwise the box
 * stays, with the reason under the text, which is kept for correcting. */
@Composable
internal fun PasteDialog(onOpen: (String) -> String?, onClose: () -> Unit) {
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Paste PGN or FEN") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it; error = null },
                placeholder = { Text("A PGN of one game, or a FEN") },
                minLines = 10,
                maxLines = 20,
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = {
            TextButton(
                enabled = text.isNotBlank(),
                onClick = {
                    error = onOpen(text)
                    if (error == null) onClose()
                },
            ) { Text("Open") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}
