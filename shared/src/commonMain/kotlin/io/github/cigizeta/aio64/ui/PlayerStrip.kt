package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.games.key
import io.github.cigizeta.aio64.settings.Site
import kotlinx.coroutines.delay
import kotlin.time.TimeSource

/**
 * Both players on one line, "White (rating) - Black (rating)", for the
 * Moves tab. Only when the game names
 * someone (analyses show nothing); no turn mark (developer). A long line
 * wraps.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlayersLine(state: AnalysisState, modifier: Modifier) {
    state.revision
    val tree = state.tree
    val h = tree.headers
    fun known(key: String) = h[key]?.takeIf { it.isNotBlank() && it != "?" }
    if (known("White") == null && known("Black") == null) return
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    @Composable
    fun Player(white: Boolean) {
        val side = if (white) "White" else "Black"
        val name = known(side)
        if (name == null) {
            Text(side, color = muted)
        } else {
            val rating = known("${side}Elo")
            Text(titledName(h["${side}Title"], name, rating?.let { " ($it)" } ?: ""))
        }
    }

    FlowRow(modifier, verticalArrangement = Arrangement.Center) {
        Player(white = true)
        Text(" - ", color = muted)
        Player(white = false)
    }
}

/**
 * A live game's two clocks, one line each, for the Play tab: the player
 * (or "White", "Black") on the left, the clock on the right; the running
 * one in full color.
 */
@Composable
internal fun LiveClocks(state: AnalysisState, modifier: Modifier) {
    state.revision
    val tree = state.tree
    if (tree.live == null) return
    val h = tree.headers
    val toMove = tree.end.position.sideToMove
    androidx.compose.foundation.layout.Column(modifier) {
        listOf(Color.WHITE, Color.BLACK).forEach { color ->
            val side = if (color == Color.WHITE) "White" else "Black"
            val name = h[side]?.takeIf { it.isNotBlank() && it != "?" }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (name == null) AnnotatedString(side) else titledName(h["${side}Title"], name),
                    Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                LiveClock(state, color, running = toMove == color)
            }
        }
    }
}

/** A live game's clock for [color]: the time Lichess last sent, counted
 * down while that side is to move, in the Ongoing list's words. */
@Composable
private fun LiveClock(state: AnalysisState, color: Color, running: Boolean) {
    val s = state.liveState() ?: return
    val millis = if (color == Color.WHITE) s.whiteMillis else s.blackMillis
    // Counted from when this state arrived; a new state restarts it.
    val received = remember(s) { TimeSource.Monotonic.markNow() }
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(running) {
        while (running) {
            delay(15_000)
            tick++
        }
    }
    tick
    val seconds = millis?.let { ((it / 1000) - if (running && !s.isOver) received.elapsedNow().inWholeSeconds else 0).coerceAtLeast(0) }
    Text(
        timeLeft(seconds),
        // Never bold (developer); the running clock is told by its color
        // and by the dot before the name.
        color = if (running) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
