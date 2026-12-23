package io.github.cigizeta.aio64.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.Status
import io.github.cigizeta.aio64.engine.Uci
import io.github.cigizeta.aio64.lichess.LiveSync
import kotlinx.coroutines.delay

/** One engine line's height. */
private val ENGINE_LINE = 21.dp

/** Buttons in the live game's row, compact. */
private val LIVE_BUTTON = Modifier.height(32.dp)

/** A compact button's padding. */
internal val COMPACT = PaddingValues(horizontal = 8.dp, vertical = 0.dp)

/**
 * The evaluation bar beside the board: White's expected score from the
 * engine's first line (Elo's formula, see [Uci.whiteExpected]) as the light
 * grey share, from the bottom, or from the top when the board is flipped.
 * No numbers. Without a result for this position it keeps its last value,
 * so it does not jump to the middle on every move; faded while paused
 * unless [dimWhenPaused] is false (the chip's pause bars say it,
 * developer).
 */
@Composable
internal fun EvalBar(state: AnalysisState, modifier: Modifier, dimWhenPaused: Boolean = true) {
    state.revision
    val position = state.tree.current.position
    val best = state.resultFor(position.fen)?.lines?.minByOrNull { it.multipv }
    val target = best?.let { Uci.whiteExpected(it, position.sideToMove).toFloat() }
    val lastKnown = remember { mutableStateOf(0.5f) }
    if (target != null) SideEffect { lastKnown.value = target }
    val shown by animateFloatAsState(target ?: lastKnown.value, tween(300))
    val flipped = state.tree.flipped
    val white = androidx.compose.ui.graphics.Color(0xFFDDDDDD)
    val black = androidx.compose.ui.graphics.Color.Black
    Canvas(modifier.alpha(if (dimWhenPaused && state.enginePaused) 0.38f else 1f).clip(RoundedCornerShape(3.dp))) {
        drawRect(black)
        val h = size.height * shown
        drawRect(white, Offset(0f, if (flipped) 0f else size.height - h), Size(size.width, h))
    }
}

/** The engine's lines (1 to 5, from Settings): White-side score and the
 * line in SAN. Game over or no engine: a one-line message instead.
 * [full] (the Engine tab): two rows per line instead of one. */
@Composable
internal fun EngineLines(state: AnalysisState, modifier: Modifier, full: Boolean = false) {
    state.revision
    val position = state.tree.current.position
    val small = MaterialTheme.typography.bodySmall
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier) {
        // A live game: no engine, whatever is known about the position. A
        // move made on the board waits here for confirmation.
        if (state.isLive) {
            // Sent, the move stays here, Confirm reading "Sending…", until
            // Lichess answers or a failure's dialog is closed.
            val sending = state.sendingMove()
            val pending = state.pendingMove ?: sending
            if (pending != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Your move: ${moveLabel(pending)}", Modifier.weight(1f), style = small)
                    OutlinedButton(onClick = state::cancelMove, enabled = sending == null, modifier = LIVE_BUTTON, contentPadding = COMPACT) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = state::confirmMove,
                        enabled = sending == null && state.canPlay(),
                        modifier = LIVE_BUTTON,
                        contentPadding = COMPACT,
                    ) {
                        Text(if (sending != null) "Sending…" else "Confirm")
                    }
                }
            } else {
                LivePlay(state, small, muted)
            }
            // Below, only when not connected: what the connection is doing.
            ConnectionLine(state, small, muted)
            return@Column
        }
        val over = when (position.status) {
            Status.CHECKMATE -> if (position.sideToMove == Color.WHITE) "Checkmate: Black wins." else "Checkmate: White wins."
            Status.STALEMATE -> "Stalemate: draw."
            else -> null
        }
        val message = over ?: state.engineStatus ?: state.reviewBusy()
        if (message != null) {
            Text(message, style = small, color = muted)
            return@Column
        }
        val result = state.resultFor(position.fen)
        val paused = state.enginePaused
        if (result == null) {
            // The pause is the Engine tab's chip, not a depth square.
            val resume = if (full) "tap the chip to resume" else "click the depth square to resume"
            Text(if (paused) "Engine paused: $resume." else "Analyzing...", style = small, color = muted)
            return@Column
        }
        // Paused: the known lines stay, greyed out; not on the Engine tab
        // ([full]), where the chip shows the pause (developer).
        val dim = paused && !full
        CompositionLocalProvider(LocalContentColor provides if (dim) muted else LocalContentColor.current) {
        // Every badge has the same width, measured from the font: the widest
        // score text plus the horizontal padding, so it follows font scaling.
        val badgeStyle = small.copy(fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val badgeWidth = remember(badgeStyle, density) {
            with(density) { measurer.measure("-00.00", badgeStyle).size.width.toDp() } + 8.dp
        }
        result.lines.sortedBy { it.multipv }.take(state.engineLines).forEach { line ->
            // A tap anywhere on a line plays its first move. Not the move
            // touched: they are too small for a finger.
            val first = if (full) line.pv.firstOrNull()?.let(position::moveFromUci) else null
            // Vertical padding keeps the badges of adjacent lines apart.
            Row(
                (if (first != null) Modifier.fillMaxWidth().clickable { state.play(first) } else Modifier)
                    .padding(vertical = if (full) 4.dp else 2.dp),
                verticalAlignment = if (full) Alignment.Top else Alignment.CenterVertically,
            ) {
                // Inverted colors: a light grey badge when White is at least
                // equal (grey, not white, so it shows on a light theme), a
                // black one otherwise; faded as a whole while paused.
                val whiteAhead = Uci.whiteAhead(line, position.sideToMove)
                val badgeBg = if (whiteAhead) androidx.compose.ui.graphics.Color(0xFFDDDDDD) else androidx.compose.ui.graphics.Color.Black
                val badgeFg = if (whiteAhead) androidx.compose.ui.graphics.Color.Black else androidx.compose.ui.graphics.Color.White
                val badgeShape = RoundedCornerShape(3.dp)
                Text(
                    Uci.whiteScore(line, position.sideToMove),
                    Modifier
                        .width(badgeWidth)
                        .alpha(if (dim) 0.38f else 1f)
                        .background(badgeBg, badgeShape)
                        .padding(horizontal = 4.dp),
                    color = badgeFg,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    style = badgeStyle,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    Uci.pvSan(position, line.pv, maxPlies = if (full) 30 else 12),
                    Modifier.weight(1f),
                    style = small,
                    // Always two rows, even for a short line, so the scores
                    // stay in place while the engine thinks.
                    minLines = if (full) 2 else 1,
                    maxLines = if (full) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        }
    }
}

/** "45s" under a minute, "1:30" above. */
internal fun countdown(millis: Long): String {
    val s = (millis + 999) / 1000
    return if (s < 60) "${s}s" else "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

/**
 * The live game's connection, on its own line under the mode line or the
 * waiting move; nothing while Live. As Gmail does: a countdown to the next
 * try, and Try now.
 */
@Composable
internal fun ConnectionLine(state: AnalysisState, small: TextStyle, muted: androidx.compose.ui.graphics.Color) {
    val sync = state.liveSync() ?: return
    if (sync == LiveSync.Live || state.liveState()?.isOver == true) return
    val service = state.correspondence
    val retryAt = service?.retryAt
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(retryAt) {
        while (retryAt != null) {
            delay(1000)
            tick++
        }
    }
    tick
    val retryIn = service?.retryInMillis()
    // One text line, Try now a link in it (as Gmail has it): no button row.
    Row(Modifier.height(ENGINE_LINE), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val text = if (retryIn != null) "Not connected to Lichess, retrying in ${countdown(retryIn)}" else "Connecting to Lichess…"
        Text(text, style = small, color = muted)
        if (retryIn != null) {
            Text(
                "Try now",
                Modifier.clickable { service.tryNow() },
                style = small,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/**
 * The live game's actions, where the engine lines would be. The opponent's
 * draw offer replaces everything else: the offer, Decline and Accept
 * (making your move also declines it). Otherwise Offer draw ("Draw
 * offered" while Lichess shows it) and Resign, both confirmed on this
 * line as a move is; Confirm then reads "Resigning…" (and so on) until
 * Lichess answers, a failure shown in a dialog.
 */
@Composable
private fun LivePlay(state: AnalysisState, small: TextStyle, muted: androidx.compose.ui.graphics.Color) {
    val live = state.tree.live ?: return
    val liveState = state.liveState()
    // Nothing is sent unless the stream is live and the board in step with it.
    val canPlay = state.canPlay()
    // Confirmed: the question stays, Confirm reading "Resigning…" or
    // "Offering a draw…", until Lichess answers.
    val waiting = state.waiting()?.action
    val sent = waiting?.takeIf { it == AnalysisState.PlayAction.OFFER_DRAW || it == AnalysisState.PlayAction.RESIGN }
    val asking = state.asking?.takeIf { it.gameId == live.gameId }?.action ?: sent
    // As tall as a row of buttons, so the connection line below never jumps.
    Row(Modifier.height(32.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            // Over: no status line; in a moment the game becomes a finished
            // one and the Stockfish lines take this place.
            liveState?.isOver == true -> Unit
            // Offer draw and Resign wait for Confirm, as a move does.
            asking != null -> {
                Text(asking.asking, Modifier.weight(1f), style = small)
                OutlinedButton(onClick = state::cancelAction, enabled = sent == null, modifier = LIVE_BUTTON, contentPadding = COMPACT) {
                    Text("Cancel")
                }
                Button(onClick = state::confirmAction, enabled = sent == null && canPlay, modifier = LIVE_BUTTON, contentPadding = COMPACT) {
                    Text(sent?.sending ?: "Confirm")
                }
            }
            // Accept and Decline need no Confirm.
            state.opponentOffersDraw() -> {
                Text("Your opponent offers a draw.", Modifier.weight(1f), style = small)
                OutlinedButton(
                    onClick = { state.answerDraw(false) },
                    enabled = canPlay,
                    modifier = LIVE_BUTTON,
                    contentPadding = COMPACT,
                ) { Text(if (waiting == AnalysisState.PlayAction.DECLINE_DRAW) "Declining…" else "Decline") }
                Button(
                    onClick = { state.answerDraw(true) },
                    enabled = canPlay,
                    modifier = LIVE_BUTTON,
                    contentPadding = COMPACT,
                ) { Text(if (waiting == AnalysisState.PlayAction.ACCEPT_DRAW) "Accepting…" else "Accept") }
            }
            else -> {
                Text("Ongoing Lichess correspondence game", Modifier.weight(1f), style = small, color = muted)
                // Offered as Lichess has it: never assumed from a click.
                val offered = state.iOfferDraw()
                OutlinedButton(
                    onClick = { state.ask(AnalysisState.PlayAction.OFFER_DRAW) },
                    enabled = !offered && canPlay,
                    modifier = LIVE_BUTTON,
                    contentPadding = COMPACT,
                ) { Text(if (offered) "Draw offered" else "Offer draw") }
                OutlinedButton(
                    onClick = { state.ask(AnalysisState.PlayAction.RESIGN) },
                    enabled = canPlay,
                    modifier = LIVE_BUTTON,
                    contentPadding = COMPACT,
                ) {
                    Text("Resign")
                }
            }
        }
    }
}
