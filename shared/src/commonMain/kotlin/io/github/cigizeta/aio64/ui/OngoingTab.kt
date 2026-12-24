package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import io.github.cigizeta.aio64.VerticalScrollbarFor
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.games.GameLine
import io.github.cigizeta.aio64.lichess.Challenge
import io.github.cigizeta.aio64.lichess.ChallengeLists
import io.github.cigizeta.aio64.lichess.OngoingGame
import io.github.cigizeta.aio64.lichess.Player
import io.github.cigizeta.aio64.settings.Site
import androidx.compose.ui.text.AnnotatedString
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.compose.runtime.LaunchedEffect

/**
 * Your Lichess correspondence games in progress: challenges (received and
 * sent) and your open seeks above, then the games, your turn first. A
 * click on a game opens it as a live game. No analysis of any kind here:
 * finished games are in All Games. Kept current by the Correspondence
 * service (events, and a read every 5 minutes); no Refresh button.
 * [gamesOnly] (the phone's Ongoing tab): the games alone; challenges are
 * dropped on the phone, and seeks not done there (developer, 2026-12-22).
 */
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

@Composable
fun OngoingTab(state: AnalysisState, modifier: Modifier, gamesOnly: Boolean = false, header: (@Composable () -> Unit)? = null) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val small = MaterialTheme.typography.bodySmall
    val service = state.correspondence
    val me = state.lichessOwner()
    if (service == null || me == null) {
        Text(
            "No Lichess token: set one in Settings, Lichess Token, to play correspondence games.",
            modifier.padding(12.dp),
            style = small,
            color = muted,
        )
        return
    }
    val scope = rememberCoroutineScope()
    var seekDialog by remember { mutableStateOf(false) }
    fun act(action: suspend () -> String?) {
        scope.launch { action()?.let { state.notice = it } }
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
    val challenges = if (gamesOnly) ChallengeLists(emptyList(), emptyList()) else service.challenges
    val seeks = if (gamesOnly) emptyList() else service.seeks.orEmpty()
    Column(modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Portrait (gamesOnly): the count and the badge are in the top bar.
        if (!gamesOnly) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // "34 ongoing games", then games on your turn in a badge,
                // only when there are any.
                val (title, myTurn) = ongoingTitle(state)
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    if (myTurn > 0) CircledCount(myTurn, Modifier.padding(start = 8.dp))
                }
                OutlinedButton(onClick = { seekDialog = true }) { Text("New seek") }
            }
        }
        service.problem?.let { Text(it, style = small, color = MaterialTheme.colorScheme.error) }
        if (!gamesOnly) HorizontalDivider()

        // Portrait (gamesOnly) comes back where the list was; the desktop
        // tab starts at the top.
        val listState = rememberPlacedList(
            if (gamesOnly) state.ongoingScroll else ListScroll(),
            ready = games.isNotEmpty(),
        ) { if (gamesOnly) state.scrolled(HomeTab.Ongoing, it) }
        // The scroll bar (the desktop only) at the list's right edge.
        Box(Modifier.weight(1f).fillMaxWidth()) {
        LazyColumn(Modifier.fillMaxSize(), state = listState) {
            // The "Last updated" line scrolls with the list (developer).
            if (header != null) item { header() }
            items(challenges.incoming, key = { "in-" + it.id }) { c ->
                RequestRow(AnnotatedString("Challenge from ") + who(c.challenger), terms(c.daysPerTurn, c.rated, c.color)) {
                    TextButton(onClick = { act { service.decline(c) } }) { Text("Decline") }
                    TextButton(onClick = { act { service.accept(c) } }) { Text("Accept") }
                }
            }
            items(challenges.outgoing, key = { "out-" + it.id }) { c ->
                RequestRow(AnnotatedString("Challenge to ") + who(c.destination), terms(c.daysPerTurn, c.rated, c.color)) {
                    TextButton(onClick = { act { service.cancel(c) } }) { Text("Cancel") }
                }
            }
            items(seeks, key = { "seek-" + it.id }) { s ->
                // No Cancel: Lichess offers none for correspondence seeks.
                RequestRow(AnnotatedString("Your seek"), terms(s.days, s.rated, s.color ?: "random") + " · open until someone joins") {}
            }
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
        if (gamesOnly && games.isEmpty()) {
            // Loading, or a failure (said above, in red) before any read,
            // is not "none".
            if (service.listRead) {
                Text("No correspondence games in progress.", style = small, color = muted)
            } else if (service.problem == null) {
                Text("Reading...", style = small, color = muted)
            }
        } else if (games.isEmpty() && challenges.incoming.isEmpty() && challenges.outgoing.isEmpty() && seeks.isEmpty()) {
            Text("No correspondence games in progress.", style = small, color = muted)
        }
    }

    if (seekDialog) {
        GameRequestDialog(
            title = "New seek",
            send = "Post seek",
            initial = state.lastRequest,
            onSend = { request ->
                state.lastRequest = request
                seekDialog = false
                act { service.postSeek(request) }
            },
            onClose = { seekDialog = false },
        )
    }
}

/** A challenge or seek: what it is, its terms, and its buttons. */
@Composable
private fun RequestRow(title: AnnotatedString, terms: String, buttons: @Composable () -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(terms, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            buttons()
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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

private fun who(p: Player): AnnotatedString = titledName(p.title, p.name, p.rating?.let { " ($it)" } ?: "")

/** "3 days per move · rated · you play white", or "unlimited · casual". */
private fun terms(days: Int?, rated: Boolean, color: String?): String = listOfNotNull(
    days?.let { if (it == 1) "1 day per move" else "$it days per move" } ?: "unlimited",
    if (rated) "rated" else "casual",
    color?.takeIf { it != "random" }?.let { "color: $it" },
).joinToString(" · ")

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
