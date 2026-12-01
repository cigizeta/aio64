package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
 */
@Composable
fun OngoingTab(state: AnalysisState, modifier: Modifier) {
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
    // Redraws every 15 seconds: the time left counts down between reads,
    // so the minute shown is never more than a few seconds late.
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000)
            tick++
        }
    }
    tick
    val challenges = service.challenges
    val seeks = service.seeks.orEmpty()
    Column(modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // "34 ongoing games", then games on your turn in a circle, only
            // when there are any.
            val myTurn = games.count { it.isMyTurn }
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (games.size == 1) "1 ongoing game" else "${games.size} ongoing games",
                    style = MaterialTheme.typography.titleSmall,
                )
                if (myTurn > 0) CircledCount(myTurn, Modifier.padding(start = 8.dp))
            }
            OutlinedButton(onClick = { seekDialog = true }) { Text("New seek") }
        }
        service.problem?.let { Text(it, style = small, color = MaterialTheme.colorScheme.error) }
        HorizontalDivider()

        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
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
                    onPlayer = state::showProfile,
                )
            }
        }
        if (games.isEmpty() && challenges.incoming.isEmpty() && challenges.outgoing.isEmpty() && seeks.isEmpty()) {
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

/** A filled dot on your turn; a hollow one while the opponent thinks. */
@Composable
private fun TurnMarker(myTurn: Boolean) {
    val color = MaterialTheme.colorScheme.primary
    val dot = Modifier.size(10.dp)
    Box(if (myTurn) dot.background(color, CircleShape) else dot.border(1.5.dp, color, CircleShape))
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
        date = "$turn · ${timeLeft(secondsLeft)}",
        white = if (iAmWhite) me else opponent.name,
        whiteElo = if (iAmWhite) null else opponent.rating,
        black = if (iAmWhite) opponent.name else me,
        blackElo = if (iAmWhite) opponent.rating else null,
        result = "*",
        where = "Lichess · ${if (rated) "rated" else "casual"}",
        mine = null,
        whiteIsYou = iAmWhite,
        blackIsYou = !iAmWhite,
        site = Site.Lichess,
    )
}

/**
 * The time left, in words, never seconds, always rounded down (never
 * more time than there is; the developer's rules, to be judged by use):
 * - 36 hours or more: days and hours ("2 days 4 hours", "3 days").
 * - From 90 minutes to 36 hours: hours and minutes, rounded down ("35
 *   hours 59 minutes", "1 hour 30 minutes").
 * - Under 90 minutes: minutes, rounded down ("89 minutes", "1 minute").
 * - Under a minute: "less than a minute".
 * So "1 day" or "1 hour" alone never shows. "∞" for an unlimited game.
 */
fun timeLeft(seconds: Long?): String {
    if (seconds == null) return "∞"
    val minutes = seconds / 60
    return when {
        seconds >= 36 * 3600 -> {
            val hours = seconds / 3600
            words(hours / 24, "day", hours % 24, "hour")
        }
        minutes >= 90 -> words(minutes / 60, "hour", minutes % 60, "minute")
        minutes >= 1 -> unit(minutes, "minute")
        else -> "less than a minute"
    }
}

private fun unit(n: Long, name: String): String = if (n == 1L) "1 $name" else "$n ${name}s"

/** "2 days 4 hours"; the smaller part left out when zero. */
private fun words(big: Long, bigName: String, small: Long, smallName: String): String =
    if (small == 0L) unit(big, bigName) else "${unit(big, bigName)} ${unit(small, smallName)}"
