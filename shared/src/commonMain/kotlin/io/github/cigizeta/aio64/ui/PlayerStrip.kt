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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.GameTree
import kotlinx.coroutines.delay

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

/** Whether the board has a player's strip above and below it: every real
 * game, yours or watched, running or over; not a pure analysis (developer,
 * 2026-12-24). */
internal val GameTree.hasPlayerStrips: Boolean get() = watched != null || live != null || ref != null

/**
 * The strip above or below the board of a game ([hasPlayerStrips]), for the
 * side playing [color]: the player on the left, small, and that side's time
 * on the right, when known: [watchedTime], [ongoingTime]; none in a
 * finished game, whose clocks are not stored. Once the game is over, its
 * points ([pointsOf]) in the [corner] on the left, over or under the
 * evaluation bar's place: far from the clock, which they could be taken for
 * a part of (developer, 2026-12-24).
 */
@Composable
internal fun PlayerStrip(state: AnalysisState, color: Color, corner: Dp, modifier: Modifier) {
    state.revision
    val tree = state.tree
    val h = tree.headers
    val side = if (color == Color.WHITE) "White" else "Black"
    val time = when {
        tree.watched != null -> watchedTime(state, color)
        tree.live != null -> ongoingTime(state, color)
        else -> null
    }
    val small = MaterialTheme.typography.bodySmall
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(corner)) {
            pointsOf(h["Result"], white = color == Color.WHITE)?.let { Points(it) }
        }
        Text(
            titledName(h["${side}Title"], h[side] ?: side, h["${side}Elo"]?.let { " ($it)" }.orEmpty()),
            Modifier.weight(1f),
            style = small,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(8.dp))
        if (time != null) {
            // The running clock in inverted colors (developer, 2026-12-24).
            // The same room around the other, so that a time does not move
            // sideways when the turn passes.
            val colors = MaterialTheme.colorScheme
            Text(
                time.text,
                Modifier
                    .then(if (time.running) Modifier.background(colors.inverseSurface, RoundedCornerShape(4.dp)) else Modifier)
                    .padding(horizontal = 6.dp),
                color = if (time.running) colors.inverseOnSurface else colors.onSurface,
                style = small,
                maxLines = 1,
            )
        }
    }
}

/** A side's [points] in its strip's corner, centered on the evaluation bar.
 * Plain: the winner's in inverted colors looked like a piece of the bar
 * (developer, 2026-12-24). */
@Composable
private fun Points(points: String) {
    Text(
        points,
        Modifier.width(BAR_WIDTH),
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Visible,
    )
}

/** What a side got from a game's [result]: "1", "0" or "½"; null while there
 * is none (still being played, aborted). */
internal fun pointsOf(result: String?, white: Boolean): String? = when (result) {
    "1-0" -> if (white) "1" else "0"
    "0-1" -> if (white) "0" else "1"
    "1/2-1/2" -> "½"
    else -> null
}

/** A side's time as its strip shows it; [running]: its clock counts down. */
private class StripTime(val text: String, val running: Boolean)

/** A watched game's clock, counted down each second while [color] is to move
 * at the latest move; at an earlier one, as it was then. */
@Composable
private fun watchedTime(state: AnalysisState, color: Color): StripTime? {
    val running = state.watchedRunning() == color
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(running) {
        while (running) {
            // Several times a second, so that none is skipped or held long
            // (developer, 2026-12-24).
            delay(250)
            // Out of sight, Android draws no frame: the ticking waits too.
            withFrameNanos {}
            tick++
        }
    }
    tick
    return state.watchedClocksNow()?.let { StripTime(clockText(if (color == Color.WHITE) it.white else it.black), running) }
}

/**
 * The time in your ongoing game, in the Ongoing list's words: what is left
 * to the side to move, and for the other the time control, "3 days", what it
 * will have on its turn (developer, 2026-12-24). Null for an unlimited game,
 * once the game is over, and while not known: the list a move behind the
 * board, or the game's stream not heard yet. Redrawn every 15 seconds: it
 * may lag by that much (the developer does not mind).
 */
@Composable
private fun ongoingTime(state: AnalysisState, color: Color): StripTime? {
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000)
            tick++
        }
    }
    tick
    val live = state.tree.live ?: return null
    if (state.liveIsOver()) return null
    if (state.liveTurn() != color) {
        return state.liveState()?.daysPerMove?.let { StripTime(timeLeft(it * 86_400L), running = false) }
    }
    val service = state.correspondence ?: return null
    val game = service.games?.firstOrNull { it.gameId == live.gameId } ?: return null
    if (game.isMyTurn != (live.myColor == color)) return null
    return service.secondsLeft(game)?.let { StripTime(timeLeft(it), running = true) }
}

/** A real-time clock: "2:05", "1:02:05"; "?" when unknown. */
internal fun clockText(seconds: Int?): String {
    if (seconds == null) return "?"
    fun two(n: Int) = n.toString().padStart(2, '0')
    val minutes = seconds / 60
    return if (minutes < 60) "$minutes:${two(seconds % 60)}" else "${minutes / 60}:${two(minutes % 60)}:${two(seconds % 60)}"
}
