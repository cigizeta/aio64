package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import io.github.cigizeta.aio64.VerticalScrollbarFor
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.games.GameLine
import io.github.cigizeta.aio64.lichess.OngoingGame
import io.github.cigizeta.aio64.settings.Site
import kotlinx.coroutines.delay
import androidx.compose.runtime.LaunchedEffect

/** What needs a Lichess token says so without one. */
internal const val NO_LICHESS_TOKEN = "No Lichess token: set one in Settings, Lichess Token, to play correspondence games."

/** "34 ongoing games" ("Ongoing games" without a Lichess token) and how many
 * are on your turn: the Ongoing tab's title. */
internal fun ongoingTitle(state: AnalysisState): Pair<String, Int> {
    val service = state.correspondence ?: return "Ongoing games" to 0
    if (state.lichessOwner() == null) return "Ongoing games" to 0
    val games = service.games
    val text = when (games.size) {
        0 -> "No ongoing games"
        1 -> "1 ongoing game"
        else -> "${games.size} ongoing games"
    }
    return text to games.count { it.isMyTurn }
}

/**
 * Your Lichess correspondence games in progress, your turn first; the count
 * and the badge are in the title ([ongoingTitle]). A click on a game opens
 * it as a live game. No analysis of any kind here: finished games are in
 * Finished. Kept current by the Correspondence service (events, and a read
 * every 5 minutes); no Refresh button. Your open seeks have their own page,
 * under More; challenges are not shown.
 */
@Composable
fun OngoingTab(state: AnalysisState, modifier: Modifier, header: (@Composable () -> Unit)? = null) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val small = MaterialTheme.typography.bodySmall
    val service = state.correspondence
    val me = state.lichessOwner()
    if (service == null || me == null) {
        Text(
            NO_LICHESS_TOKEN,
            modifier.padding(12.dp),
            style = small,
            color = muted,
        )
        return
    }
    val games = service.games
    // Redraws every 15 seconds: the time left counts down between reads;
    // the text may lag by that much (the developer does not mind).
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000)
            tick++
        }
    }
    tick
    Column(modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        service.problem?.let { Text(it, style = small, color = MaterialTheme.colorScheme.error) }

        // Comes back where the list was.
        val listState = rememberPlacedList(state.ongoingScroll, ready = games.isNotEmpty()) { state.scrolled(HomeTab.Ongoing, it) }
        // The scroll bar (the desktop only) at the list's right edge.
        Box(Modifier.weight(1f).fillMaxWidth()) {
        LazyColumn(Modifier.fillMaxSize(), state = listState) {
            // The "Last updated" line scrolls with the list (developer).
            if (header != null) item { header() }
            // No key: with one, the list keeps the first visible game in
            // view, so a game moving down after a move would scroll the list.
            // Without, the list stays where it is.
            items(games) { g ->
                GameLineRow(
                    // Reading tick here makes each row redraw with it.
                    line = g.toLine(me, service.secondsLeft(g).also { tick }),
                    modifier = Modifier.fillMaxWidth(),
                    marker = { TurnMarker(g.isMyTurn) },
                    onOpen = { state.openLive(g, me) },
                )
            }
        }
        // Over the list, so it takes the mouse.
        VerticalScrollbarFor(listState, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        }
        if (games.isEmpty()) {
            // Loading, or a failure (said above, in red) before any read,
            // is not "none".
            if (service.listRead) {
                Text("No correspondence games in progress.", style = small, color = muted)
            } else if (service.problem == null) {
                Text("Reading...", style = small, color = muted)
            }
        }
    }
}

/** The turn's play triangle, filling a square canvas. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPlayTriangle(color: androidx.compose.ui.graphics.Color) {
    val w = size.width
    val play = androidx.compose.ui.graphics.Path().apply {
        moveTo(w * 0.2f, w * 0.08f)
        lineTo(w * 0.92f, w * 0.5f)
        lineTo(w * 0.2f, w * 0.92f)
        close()
    }
    drawPath(play, color)
}

/** The side to move, before its name in the play screen's strips: the
 * same triangle as the Ongoing list's "your turn". */
@Composable
internal fun TurnTriangle(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    androidx.compose.foundation.Canvas(modifier.size(12.dp)) { drawPlayTriangle(color) }
}

/**
 * A play triangle on your turn, an hourglass while the opponent thinks.
 * Not filled and hollow dots: those read as Black and White (developer).
 */
@Composable
private fun TurnMarker(myTurn: Boolean) {
    val color = if (myTurn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    // A little larger than the dots were: the hourglass needs room to read.
    androidx.compose.foundation.Canvas(Modifier.size(16.dp)) {
        val w = size.width
        if (myTurn) {
            drawPlayTriangle(color)
        } else {
            // Rounded bulbs meeting at a narrow neck, between a top and a
            // bottom bar (plain crossed lines read as a bow tie); the lower
            // bulb filled, one solid shape as the play triangle is (finer
            // sand blurred at this size, developer).
            val thin = w * 0.09f
            val stroke = androidx.compose.ui.graphics.drawscope.Stroke(
                thin,
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
                join = androidx.compose.ui.graphics.StrokeJoin.Round,
            )
            val top = w * 0.12f
            val bottom = w * 0.88f
            val mid = w * 0.5f
            val glass = androidx.compose.ui.graphics.Path().apply {
                moveTo(w * 0.24f, top)
                // Left side: out, then in to the neck, out again, in to the bottom.
                cubicTo(w * 0.22f, w * 0.34f, w * 0.44f, w * 0.42f, w * 0.45f, mid)
                cubicTo(w * 0.44f, w * 0.58f, w * 0.22f, w * 0.66f, w * 0.24f, bottom)
                lineTo(w * 0.76f, bottom)
                cubicTo(w * 0.78f, w * 0.66f, w * 0.56f, w * 0.58f, w * 0.55f, mid)
                cubicTo(w * 0.56f, w * 0.42f, w * 0.78f, w * 0.34f, w * 0.76f, top)
                close()
            }
            drawPath(glass, color, style = stroke)
            val lower = androidx.compose.ui.graphics.Path().apply {
                // The lower half of the outline, from the neck down.
                moveTo(w * 0.45f, mid)
                cubicTo(w * 0.44f, w * 0.58f, w * 0.22f, w * 0.66f, w * 0.24f, bottom)
                lineTo(w * 0.76f, bottom)
                cubicTo(w * 0.78f, w * 0.66f, w * 0.56f, w * 0.58f, w * 0.55f, mid)
                close()
            }
            drawPath(lower, color)
            val bar = w * 0.11f
            drawLine(color, androidx.compose.ui.geometry.Offset(w * 0.12f, top), androidx.compose.ui.geometry.Offset(w * 0.88f, top), bar, androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(color, androidx.compose.ui.geometry.Offset(w * 0.12f, bottom), androidx.compose.ui.geometry.Offset(w * 0.88f, bottom), bar, androidx.compose.ui.graphics.StrokeCap.Round)
        }
    }
}

/** An ongoing game as a game row: line 2 says whose turn and the time left. */
private fun OngoingGame.toLine(me: String, secondsLeft: Long?): GameLine {
    val iAmWhite = myColor == Color.WHITE
    val turn = if (isMyTurn) "Your turn" else "Waiting for opponent"
    return GameLine(
        // The side to move's time: yours, or the opponent's.
        date = if (secondsLeft == null) turn else "$turn · ${leftText(secondsLeft)}",
        white = if (iAmWhite) me else opponent.name,
        whiteElo = if (iAmWhite) myRating else opponent.rating,
        black = if (iAmWhite) opponent.name else me,
        blackElo = if (iAmWhite) opponent.rating else myRating,
        result = "*",
        // Neither the site (always Lichess) nor rated: an uncluttered row
        // (developer).
        where = "",
        mine = null,
        whiteIsYou = iAmWhite,
        blackIsYou = !iAmWhite,
        site = Site.Lichess,
    )
}

/**
 * The time left, always rounded down, pessimistic (never more time than
 * there is; the developer's rules):
 * - A day or more: days and hours ("2 days 23 hours", "1 day 1 hour").
 * - From 2 hours to a day: hours ("23 hours", "2 hours").
 * - Under 2 hours: minutes ("119 minutes" down to "1 minute"); so
 *   "1 hour" alone never shows. Never seconds.
 * - Under a minute: "less than a minute".
 * - At zero or below: "time is up". The game is not taken as over: only
 *   Lichess says so.
 * "∞" for an unlimited game.
 */
fun timeLeft(seconds: Long?): String {
    if (seconds == null) return "∞"
    val minutes = seconds / 60
    val hours = seconds / 3600
    return when {
        seconds <= 0 -> TIME_IS_UP
        hours >= 24 -> words(hours / 24, "day", hours % 24, "hour")
        hours >= 2 -> unit(hours, "hour")
        minutes >= 1 -> unit(minutes, "minute")
        else -> "less than a minute"
    }
}

private const val TIME_IS_UP = "time is up"

/** [timeLeft] in a sentence: "2 hours left", but "time is up" alone. */
fun leftText(seconds: Long?): String =
    timeLeft(seconds).let { if (it == TIME_IS_UP) it else "$it left" }

private fun unit(n: Long, name: String): String = if (n == 1L) "1 $name" else "$n ${name}s"

/** "2 days 4 hours"; the smaller part left out when zero. */
private fun words(big: Long, bigName: String, small: Long, smallName: String): String =
    if (small == 0L) unit(big, bigName) else "${unit(big, bigName)} ${unit(small, smallName)}"
