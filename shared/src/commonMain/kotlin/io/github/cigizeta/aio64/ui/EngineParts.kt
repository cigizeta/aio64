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
import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.chess.Status
import io.github.cigizeta.aio64.engine.Uci
import kotlinx.coroutines.delay

/** One engine line's height. */
private val ENGINE_LINE = 21.dp

/** Buttons in the live game's row, compact. */
private val LIVE_BUTTON = Modifier.height(32.dp)

/** A compact button's padding. */
internal val COMPACT = PaddingValues(horizontal = 8.dp, vertical = 0.dp)

/** A position without legal moves, shown as an engine line: [score] for its
 * badge, White's [expected] score for the evaluation bar. */
internal data class GameOver(val score: String, val expected: Float, val text: String)

/** [position]'s end when it has no legal moves, else null. The engine is not
 * asked: Stockfish would answer at once, with depth 0 and "mate 0" or 0. */
internal fun gameOver(position: Position): GameOver? = when (position.status) {
    Status.CHECKMATE ->
        if (position.sideToMove == Color.WHITE) GameOver("#", 0f, "Checkmate: Black wins.") else GameOver("#", 1f, "Checkmate: White wins.")
    Status.STALEMATE -> GameOver("0.00", 0.5f, "Stalemate: draw.")
    else -> null
}

/**
 * The evaluation bar beside the board: White's expected score from the
 * engine's first line (Elo's formula, see [Uci.whiteExpected]), or from the
 * game's end when there are no legal moves, as the light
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
    val target = gameOver(position)?.expected ?: best?.let { Uci.whiteExpected(it, position.sideToMove).toFloat() }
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

/** An engine line's score, in inverted colors: a light grey badge when White
 * is at least equal (grey, not white, so it shows on a light theme), a black
 * one otherwise; faded as a whole while paused ([dim]). Every badge has the
 * same width, measured from the font: the widest score text plus the
 * horizontal padding, so it follows font scaling. */
@Composable
private fun ScoreBadge(score: String, whiteAhead: Boolean, dim: Boolean) {
    val style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val width = remember(style, density) {
        with(density) { measurer.measure("-00.00", style).size.width.toDp() } + 8.dp
    }
    Text(
        score,
        Modifier
            .width(width)
            .alpha(if (dim) 0.38f else 1f)
            .background(
                if (whiteAhead) androidx.compose.ui.graphics.Color(0xFFDDDDDD) else androidx.compose.ui.graphics.Color.Black,
                RoundedCornerShape(3.dp),
            )
            .padding(horizontal = 4.dp),
        color = if (whiteAhead) androidx.compose.ui.graphics.Color.Black else androidx.compose.ui.graphics.Color.White,
        textAlign = TextAlign.End,
        maxLines = 1,
        style = style,
    )
}

/** The engine's lines (1 to 3, from Settings): White-side score and the
 * line in SAN, one row each, above the board (developer, 2026-12-23). Game
 * over: how, as the one line (developer, 2026-12-25). No engine or the
 * review queue: a one-line message instead. [full]
 * (the live board's Play tab): two rows per line instead of one. */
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
            return@Column
        }
        gameOver(position)?.let { over ->
            val dim = state.enginePaused && !full
            Row(Modifier.padding(vertical = if (full) 4.dp else 2.dp), verticalAlignment = Alignment.CenterVertically) {
                ScoreBadge(over.score, whiteAhead = over.expected >= 0.5f, dim)
                Spacer(Modifier.width(6.dp))
                Text(over.text, style = small, color = if (dim) muted else LocalContentColor.current)
            }
            return@Column
        }
        val message = state.engineStatus ?: state.reviewBusy()
        if (message != null) {
            Text(message, style = small, color = muted)
            return@Column
        }
        val result = state.resultFor(position.fen)
        val paused = state.enginePaused
        if (result == null) {
            // The chip in the bottom bar shows the pause and resumes.
            Text(if (paused) "Engine paused." else "Analyzing...", style = small, color = muted)
            return@Column
        }
        // Paused: the known lines stay, greyed out.
        val dim = paused && !full
        CompositionLocalProvider(LocalContentColor provides if (dim) muted else LocalContentColor.current) {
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
                ScoreBadge(Uci.whiteScore(line, position.sideToMove), Uci.whiteAhead(line, position.sideToMove), dim)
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
    // As tall as a row of buttons, so the card never jumps.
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
