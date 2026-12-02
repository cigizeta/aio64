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
 * One player, above or below the board, on every tree (developer,
 * 2026-12-01), so the board keeps one size whichever tree is shown:
 * a filled dot before the side to move, then the title, name and rating; on a live
 * game only, the clock on the right. Analyses have no players: "White"
 * and "Black", muted. A known player's name opens the profile popup.
 */
@Composable
internal fun PlayerStrip(state: AnalysisState, white: Boolean, modifier: Modifier) {
    state.revision
    val tree = state.tree
    val h = tree.headers
    val color = if (white) Color.WHITE else Color.BLACK
    val name = h[if (white) "White" else "Black"]?.takeIf { it.isNotBlank() && it != "?" }
    val rating = h[if (white) "WhiteElo" else "BlackElo"]?.takeIf { it.isNotBlank() && it != "?" }
    val title = h[if (white) "WhiteTitle" else "BlackTitle"]
    val live = tree.live
    // A live game's turn is the game's, wherever the board is stepped to;
    // elsewhere, the side to move in the position shown.
    val toMove = (if (live != null) tree.end else tree.current).position.sideToMove == color
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val site = tree.ref?.site?.let { key -> Site.entries.firstOrNull { it.key == key } }

    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        // A filled dot, as Ongoing's "your turn" marker: a status, not a
        // control (a triangle looked clickable).
        Box(Modifier.width(18.dp)) {
            if (toMove) Box(Modifier.size(10.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
        }
        if (name == null) {
            Text(if (white) "White" else "Black", color = muted)
        } else {
            val open = if (site != null) {
                Modifier.clickable { state.showProfile(site, name) }.pointerHoverIcon(PointerIcon.Hand)
            } else {
                Modifier
            }
            // The room up to the clock, a long name ending in "…"; only the
            // name itself is clickable, not the blank after it.
            Box(Modifier.weight(1f)) {
                Text(
                    titledName(title, name, rating?.let { " ($it)" } ?: ""),
                    open,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (name == null) Spacer(Modifier.weight(1f))
        // A fixed column, the text left aligned in it: both clocks start at
        // the same place, whatever the names' lengths.
        if (live != null) {
            Box(Modifier.width(CLOCK_WIDTH), contentAlignment = Alignment.CenterStart) {
                LiveClock(state, color, running = toMove)
            }
        }
    }
}

/**
 * Both players on one line, "White (rating) – Black (rating)", for the
 * portrait Moves tab, where there are no strips. Only when the game names
 * someone (analyses show nothing); no turn dot (developer). A known
 * player's name opens the profile popup; a long line wraps.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlayersLine(state: AnalysisState, modifier: Modifier) {
    state.revision
    val tree = state.tree
    val h = tree.headers
    fun known(key: String) = h[key]?.takeIf { it.isNotBlank() && it != "?" }
    if (known("White") == null && known("Black") == null) return
    val site = tree.ref?.site?.let { key -> Site.entries.firstOrNull { it.key == key } }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    @Composable
    fun Player(white: Boolean) {
        val side = if (white) "White" else "Black"
        val name = known(side)
        if (name == null) {
            Text(side, color = muted)
        } else {
            val rating = known("${side}Elo")
            Text(
                titledName(h["${side}Title"], name, rating?.let { " ($it)" } ?: ""),
                if (site != null) Modifier.clickable { state.showProfile(site, name) } else Modifier,
            )
        }
    }

    FlowRow(modifier, verticalArrangement = Arrangement.Center) {
        Player(white = true)
        Text(" – ", color = muted)
        Player(white = false)
    }
}

/**
 * A live game's two clocks, one line each, for the portrait Play tab,
 * where there are no strips: the player (or "White", "Black") on the left,
 * the clock on the right; the running one in full color, as in the strips.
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

/** Room for the longest clock, "35 hours 59 minutes". */
private val CLOCK_WIDTH = 180.dp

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
