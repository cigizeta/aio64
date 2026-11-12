package io.github.cigizeta.mentes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.cigizeta.mentes.VerticalScrollbarFor
import io.github.cigizeta.mentes.games.AccountSummary
import io.github.cigizeta.mentes.games.GameFilter
import io.github.cigizeta.mentes.games.GameSummary
import io.github.cigizeta.mentes.games.Outcome
import io.github.cigizeta.mentes.games.Speed
import io.github.cigizeta.mentes.games.TERMINATIONS
import io.github.cigizeta.mentes.games.isoDate
import io.github.cigizeta.mentes.games.label
import io.github.cigizeta.mentes.games.parseIsoDate
import io.github.cigizeta.mentes.games.title
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val PAGE = 100

/**
 * All Games: every account's games, newest first, with filters (each
 * narrows the list) and Sync (with a confirmation; never automatic, since
 * only the user knows when a game has ended). A click opens the game in a
 * tree at its final position.
 */
@Composable
fun AllGamesTab(state: AnalysisState, modifier: Modifier) {
    val games = state.games ?: return
    val scope = rememberCoroutineScope()
    var summaries by remember { mutableStateOf<List<AccountSummary>?>(null) }
    var filter by remember { mutableStateOf(GameFilter()) }
    var showFilters by remember { mutableStateOf(false) }
    var rows by remember { mutableStateOf<List<GameSummary>>(emptyList()) }
    var hasMore by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var syncing by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf(false) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    LaunchedEffect(state.gamesRevision) { summaries = games.summaries() }
    LaunchedEffect(filter, state.gamesRevision) {
        delay(250) // typing in the opponent field: wait for a pause
        loading = true
        val page = games.games(filter, 0, PAGE + 1)
        rows = page.take(PAGE)
        hasMore = page.size > PAGE
        loading = false
    }

    Column(modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val list = summaries
            Text(
                when {
                    list == null -> "Reading..."
                    list.isEmpty() -> "No accounts: add your Lichess or Chess.com usernames in Settings (⚙)."
                    else -> "${list.sumOf { it.games }} games in ${list.size} account${if (list.size == 1) "" else "s"}"
                },
                Modifier.weight(1f),
                color = muted,
            )
            val active = filter.activeCount()
            TextButton(onClick = { showFilters = !showFilters }) {
                Text("Filters${if (active > 0) " ($active)" else ""} ${if (showFilters) "▴" else "▾"}")
            }
            if (active > 0) TextButton(onClick = { filter = GameFilter() }) { Text("Clear") }
            Button(onClick = { confirm = true }, enabled = !syncing && !summaries.isNullOrEmpty()) {
                Text(if (syncing) "Syncing..." else "Sync")
            }
        }
        progress?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = muted) }
        if (showFilters) Filters(filter, summaries.orEmpty(), onChange = { filter = it })
        HorizontalDivider()

        Box(Modifier.weight(1f).fillMaxWidth()) {
            val listState = rememberLazyListState()
            LazyColumn(Modifier.fillMaxSize().padding(end = 12.dp), state = listState) {
                if (rows.isEmpty() && !loading) {
                    item { Text(if (filter.isEmpty) "No games yet: press Sync." else "No games match the filters.", color = muted) }
                }
                items(rows, key = { "${it.account.site}/${it.siteId}" }) { game ->
                    GameRow(game, Modifier.fillMaxWidth().clickable {
                        scope.launch {
                            val record = games.game(game.account, game.siteId)
                            if (record == null) state.notice = "This game is no longer stored." else state.openPlayed(record)
                        }
                    })
                }
                if (hasMore) {
                    item {
                        TextButton(onClick = {
                            scope.launch {
                                val page = games.games(filter, rows.size, PAGE + 1)
                                rows = rows + page.take(PAGE)
                                hasMore = page.size > PAGE
                            }
                        }) { Text("Show more") }
                    }
                }
            }
            VerticalScrollbarFor(listState, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Sync your games?") },
            text = { Text("Mentes downloads the finished games of every account in Settings from Lichess and Chess.com.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    syncing = true
                    progress = "Starting..."
                    scope.launch {
                        try {
                            progress = games.syncAll { line -> progress = line }
                        } finally {
                            syncing = false
                            state.gamesChanged()
                        }
                    }
                }) { Text("Sync") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}

private val WON = Color(0xFF2E7D32)
private val LOST = Color(0xFFC62828)

/**
 * One game from the account's side: date, site, speed, color played (a
 * white or black circle), opponent with rating, the account's score (1,
 * ½, 0, colored). The account's own name is never repeated.
 */
@Composable
internal fun GameRow(game: GameSummary, modifier: Modifier) {
    val small = MaterialTheme.typography.bodySmall
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val white = game.white.equals(game.account.username, ignoreCase = true)
    val (opponent, rating) = if (white) game.black to game.blackRating else game.white to game.whiteRating
    val outcome = when (game.result) {
        "1/2-1/2" -> Outcome.Drawn
        "1-0" -> if (white) Outcome.Won else Outcome.Lost
        else -> if (white) Outcome.Lost else Outcome.Won
    }
    Row(modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(isoDate(game.endedAt), Modifier.width(92.dp), style = small, color = muted)
        Text(game.account.site.title, Modifier.width(80.dp), style = small, color = muted)
        Text(
            game.speed.title + if (game.thematic) " · thematic" else "",
            Modifier.width(120.dp),
            style = small,
            color = muted,
        )
        Box(Modifier.width(24.dp)) { ColorDot(white) }
        Text(
            "vs $opponent" + (rating?.let { " ($it)" } ?: ""),
            Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        // The account's score: 1, ½ (one character), 0.
        Text(
            when (outcome) { Outcome.Won -> "1"; Outcome.Drawn -> "½"; Outcome.Lost -> "0" },
            Modifier.width(24.dp),
            fontWeight = FontWeight.Bold,
            color = when (outcome) { Outcome.Won -> WON; Outcome.Lost -> LOST; Outcome.Drawn -> muted },
        )
    }
}

/** The color played: a drawn circle, white or black, both the same size
 * and outline (text glyphs differ in size between fonts). */
@Composable
private fun ColorDot(white: Boolean) {
    Box(
        Modifier
            .size(12.dp)
            .clip(CircleShape)
            .background(if (white) Color.White else Color.Black)
            .border(1.dp, Color(0xFF555555), CircleShape),
    )
}

private fun GameFilter.activeCount(): Int = listOfNotNull(
    account, opponent.takeIf { it.isNotBlank() }, playedWhite, outcome, termination, speed, rated, from, to, thematic,
).size

/** The filter controls; each change narrows the list at once. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Filters(filter: GameFilter, accounts: List<AccountSummary>, onChange: (GameFilter) -> Unit) {
    var fromText by remember { mutableStateOf(filter.from?.let(::isoDate).orEmpty()) }
    var toText by remember { mutableStateOf(filter.to?.let { isoDate(it - 86_400_000L) }.orEmpty()) }
    // Clearing the filters clears the date fields too.
    LaunchedEffect(filter.from, filter.to) {
        if (filter.from == null && parseIsoDate(fromText) != null) fromText = ""
        if (filter.to == null && parseIsoDate(toText) != null) toText = ""
    }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Choice(
            "Account", filter.account, listOf(null) + accounts.map { it.account },
            { it?.label ?: "All" },
        ) { onChange(filter.copy(account = it)) }
        Choice("Color", filter.playedWhite, listOf(null, true, false), {
            when (it) { null -> "Any"; true -> "White"; false -> "Black" }
        }) { onChange(filter.copy(playedWhite = it)) }
        Choice("Result", filter.outcome, listOf(null) + Outcome.entries, { it?.title ?: "Any" }) {
            onChange(filter.copy(outcome = it))
        }
        Choice("Speed", filter.speed, listOf(null) + Speed.entries, { it?.title ?: "Any" }) {
            onChange(filter.copy(speed = it))
        }
        Choice("Termination", filter.termination, listOf(null) + TERMINATIONS.map { it.first }, { key ->
            key?.let { k -> TERMINATIONS.first { it.first == k }.second } ?: "Any"
        }) { onChange(filter.copy(termination = it)) }
        Choice("Rated", filter.rated, listOf(null, true, false), {
            when (it) { null -> "Any"; true -> "Rated"; false -> "Casual" }
        }) { onChange(filter.copy(rated = it)) }
        Choice("Start", filter.thematic, listOf(null, false, true), {
            when (it) { null -> "Any"; false -> "Standard"; true -> "Thematic" }
        }) { onChange(filter.copy(thematic = it)) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = filter.opponent,
            onValueChange = { onChange(filter.copy(opponent = it)) },
            label = { Text("Opponent") },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
            value = fromText,
            onValueChange = {
                fromText = it
                onChange(filter.copy(from = parseIsoDate(it)))
            },
            label = { Text("From (YYYY-MM-DD)") },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
            value = toText,
            onValueChange = {
                toText = it
                // Inclusive in the field, exclusive in the filter: the day after.
                onChange(filter.copy(to = parseIsoDate(it)?.plus(86_400_000L)))
            },
            label = { Text("To (YYYY-MM-DD)") },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
    }
}

/** "Label: value ▾", opening a menu of [options]. */
@Composable
private fun <T> Choice(label: String, value: T, options: List<T>, text: (T) -> String, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) { Text("$label: ${text(value)} ▾") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(text = { Text(text(option)) }, onClick = {
                    open = false
                    onPick(option)
                })
            }
        }
    }
}
