package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.DatePickerState
import io.github.cigizeta.aio64.localDayOf
import io.github.cigizeta.aio64.localDayStart
import io.github.cigizeta.aio64.pickerLocale
import io.github.cigizeta.aio64.todayUtcMillis
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.VerticalScrollbarFor
import io.github.cigizeta.aio64.games.AccountSummary
import io.github.cigizeta.aio64.games.GameFilter
import io.github.cigizeta.aio64.games.GameSummary
import io.github.cigizeta.aio64.games.OpponentSuggestion
import io.github.cigizeta.aio64.games.Outcome
import io.github.cigizeta.aio64.games.Speed
import io.github.cigizeta.aio64.games.TERMINATIONS
import io.github.cigizeta.aio64.games.isoDate
import io.github.cigizeta.aio64.games.label
import io.github.cigizeta.aio64.games.title
import io.github.cigizeta.aio64.games.toLine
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
    // Errors and unreadable games of the last sync in this session.
    var problems by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    var lastSync by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(state.gamesRevision) {
        summaries = games.summaries()
        lastSync = games.lastSync()
    }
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
        // Always shown: when the last sync ended and each site's total (not
        // the new games of one sync, which says nothing once you look later).
        // While syncing, the first line says so and the totals grow as games
        // arrive.
        val small = MaterialTheme.typography.bodySmall
        val list = summaries
        if (!list.isNullOrEmpty()) {
            Column {
                Text(
                    when {
                        syncing -> "Syncing..."
                        lastSync != null -> "Last sync at $lastSync"
                        else -> "Not synced yet"
                    },
                    style = small,
                    color = muted,
                )
                list.groupBy { it.account.site }.forEach { (site, accounts) ->
                    Text("${site.title}: ${accounts.sumOf { it.games }} games", style = small, color = muted)
                }
                if (!syncing) problems.takeIf { it.isNotEmpty() }?.let { Text(it, style = small, color = MaterialTheme.colorScheme.error) }
            }
        }
        if (showFilters) Filters(filter, summaries.orEmpty(), suggest = { games.opponents(it, SUGGESTIONS) }, onChange = { filter = it })
        HorizontalDivider()

        Box(Modifier.weight(1f).fillMaxWidth()) {
            val listState = rememberLazyListState()
            LazyColumn(Modifier.fillMaxSize().padding(end = 12.dp), state = listState) {
                if (rows.isEmpty() && !loading) {
                    item { Text(if (filter.isEmpty) "No games yet: press Sync." else "No games match the filters.", color = muted) }
                }
                items(rows, key = { "${it.account.site}/${it.siteId}" }) { game ->
                    GameLineRow(
                        game.toLine(),
                        Modifier.fillMaxWidth(),
                        onOpen = {
                            scope.launch {
                                val record = games.game(game.account, game.siteId)
                                if (record == null) state.notice = "This game is no longer stored." else state.openPlayed(record)
                            }
                        },
                        onPlayer = state::showProfile,
                    )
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
            text = { Text("Aio64 downloads the finished games of every account in Settings from Lichess and Chess.com.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    syncing = true
                    problems = ""
                    scope.launch {
                        try {
                            // Each progress step (a batch of games, a month) is
                            // stored before it is reported: re-reading the totals
                            // then makes them grow while the sync runs.
                            problems = games.syncAll { scope.launch { summaries = games.summaries() } }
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

/**
 * The Opponent filter. Typing only searches: from the third character, a
 * list suggests opponents (one per name and site, most-played first), and
 * the games list changes only when one is picked, to exactly that opponent
 * on that site (not at every keystroke). A pick stays until another pick,
 * the x, or Clear. Keys: Down and Up move, Enter picks, Escape closes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OpponentField(
    filter: GameFilter,
    suggest: suspend (String) -> List<OpponentSuggestion>,
    onChange: (GameFilter) -> Unit,
    modifier: Modifier,
) {
    var suggestions by remember { mutableStateOf<List<OpponentSuggestion>>(emptyList()) }
    var expanded by remember { mutableStateOf(false) }
    var highlighted by remember { mutableStateOf(-1) }
    // What is typed, kept here: the filter holds only a picked opponent.
    var text by remember { mutableStateOf(filter.opponent) }
    // The filter's opponent changes only by a pick, the x or Clear: the
    // field follows (the picked name, or empty).
    LaunchedEffect(filter.opponent) { text = filter.opponent }
    val picked = filter.opponentSite != null && text == filter.opponent

    LaunchedEffect(text, picked) {
        if (picked || text.trim().length < SUGGEST_FROM) {
            suggestions = emptyList()
            expanded = false
            return@LaunchedEffect
        }
        delay(250) // wait for typing to pause
        suggestions = suggest(text)
        highlighted = -1
        expanded = suggestions.isNotEmpty()
    }

    fun pick(s: OpponentSuggestion) {
        text = s.name
        onChange(filter.copy(opponent = s.name, opponentSite = s.site))
        expanded = false
    }

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it && suggestions.isNotEmpty() }, modifier = modifier) {
        OutlinedTextField(
            value = text,
            // Typing only searches; the games list is not touched.
            onValueChange = { text = it },
            label = { Text(filter.opponentSite?.takeIf { picked }?.let { "Opponent (${it.title})" } ?: "Opponent") },
            singleLine = true,
            trailingIcon = if (text.isNotEmpty()) {
                {
                    TextButton(onClick = {
                        text = ""
                        onChange(filter.copy(opponent = "", opponentSite = null))
                    }) { Text("✕") }
                }
            } else {
                null
            },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable)
                .onPreviewKeyEvent { event ->
                    if (!expanded || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.DirectionDown -> { highlighted = (highlighted + 1).coerceAtMost(suggestions.lastIndex); true }
                        Key.DirectionUp -> { highlighted = (highlighted - 1).coerceAtLeast(0); true }
                        Key.Enter, Key.NumPadEnter -> {
                            suggestions.getOrNull(highlighted.coerceAtLeast(0))?.let(::pick)
                            true
                        }
                        Key.Escape -> { expanded = false; true }
                        else -> false
                    }
                },
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            suggestions.forEachIndexed { i, s ->
                DropdownMenuItem(
                    text = { Text("${s.name} · ${s.site.title} (${s.games} game${if (s.games == 1) "" else "s"})") },
                    onClick = { pick(s) },
                    modifier = if (i == highlighted) Modifier.background(MaterialTheme.colorScheme.primaryContainer) else Modifier,
                )
            }
        }
    }
}

/** How many opponents the Opponent field suggests, and from which length. */
private const val SUGGESTIONS = 10
private const val SUGGEST_FROM = 3

private fun GameFilter.activeCount(): Int =
    listOf(accounts, playedWhite, outcomes, terminations, speeds, rated, thematic).count { it.isNotEmpty() } +
        listOfNotNull(opponent.takeIf { it.isNotBlank() }, from, to).size

/** The filter controls; each change narrows the list at once. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Filters(
    filter: GameFilter,
    accounts: List<AccountSummary>,
    suggest: suspend (String) -> List<OpponentSuggestion>,
    onChange: (GameFilter) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Checks("Account", accounts.map { it.account }, filter.accounts, { it.label }) { onChange(filter.copy(accounts = it)) }
        Checks("Color", listOf(true, false), filter.playedWhite, { if (it) "White" else "Black" }) {
            onChange(filter.copy(playedWhite = it))
        }
        Checks("Result", Outcome.entries, filter.outcomes, { it.title }) { onChange(filter.copy(outcomes = it)) }
        Checks("Speed", Speed.entries, filter.speeds, { it.title }) { onChange(filter.copy(speeds = it)) }
        Checks("Termination", TERMINATIONS.map { it.first }, filter.terminations, { key ->
            TERMINATIONS.first { it.first == key }.second
        }) { onChange(filter.copy(terminations = it)) }
        Checks("Rated", listOf(true, false), filter.rated, { if (it) "Rated" else "Casual" }) {
            onChange(filter.copy(rated = it))
        }
        Checks("Initial position", listOf(false, true), filter.thematic, { if (it) "Thematic" else "Standard" }) {
            onChange(filter.copy(thematic = it))
        }
        DatesChoice(filter.from, filter.to) { from, to -> onChange(filter.copy(from = from, to = to)) }
    }
    OpponentField(filter, suggest, onChange, Modifier.fillMaxWidth())
}

/**
 * "Label: summary ▾" (summary "Any" when everything is checked, else the
 * checked options), opening a list of checkboxes as spreadsheet filters
 * do. Changes are a draft: OK applies them (the games list reloads once),
 * Cancel, Escape or a click outside discards them. All, None and Invert
 * act on the draft; "only" keeps one option alone. OK is disabled while
 * nothing is checked. [kept] is the filter's set, empty meaning all.
 */
@Composable
private fun <T> Checks(label: String, options: List<T>, kept: Set<T>, text: (T) -> String, onChange: (Set<T>) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val applied = kept.ifEmpty { options.toSet() }
    val summary = when {
        applied.containsAll(options) -> "Any"
        else -> options.filter { it in applied }.joinToString(", ") { text(it) }
    }
    Box {
        TextButton(onClick = { open = true }) {
            Text("$label: $summary ▾", maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 320.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            // Fresh at each opening (the menu's content leaves composition
            // when closed): starts from what is applied.
            var draft by remember { mutableStateOf(applied.filter { it in options }.toSet()) }
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            Row(Modifier.padding(horizontal = 8.dp)) {
                TextButton(onClick = { draft = options.toSet() }) { Text("All") }
                TextButton(onClick = { draft = emptySet() }) { Text("None") }
                TextButton(onClick = { draft = options.toSet() - draft }) { Text("Invert") }
            }
            HorizontalDivider()
            options.forEach { option ->
                val on = option in draft
                DropdownMenuItem(
                    text = { Text(text(option)) },
                    leadingIcon = { Checkbox(checked = on, onCheckedChange = null) },
                    trailingIcon = {
                        Text(
                            "only",
                            Modifier.clip(RoundedCornerShape(4.dp)).clickable { draft = setOf(option) }.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = muted,
                        )
                    },
                    onClick = { draft = if (on) draft - option else draft + option },
                )
            }
            HorizontalDivider()
            Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (draft.isEmpty()) "Nothing selected" else "${draft.size} of ${options.size}",
                    Modifier.weight(1f).padding(end = 16.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (draft.isEmpty()) MaterialTheme.colorScheme.error else muted,
                )
                TextButton(onClick = { open = false }) { Text("Cancel") }
                TextButton(enabled = draft.isNotEmpty(), onClick = {
                    open = false
                    // All checked is stored as empty: no restriction, even
                    // when options change later (a new account).
                    onChange(if (draft.containsAll(options)) emptySet() else draft)
                }) { Text("OK") }
            }
        }
    }
}

/** The filter's dates as two choices, "From" and "To", each a calendar.
 * The filter keeps UTC midnights with [to] exclusive (the day after the
 * last day); the choices show and pick inclusive days. */
@Composable
private fun DatesChoice(from: Long?, to: Long?, onPick: (Long?, Long?) -> Unit) {
    // The pickers count days as UTC midnights; the filter holds moments: the
    // start of the "From" day and of the day after "To", in local time.
    val firstDay = from?.let(::localDayOf)
    val lastDay = to?.let { localDayOf(it) - DAY_MS }
    // Each end only allows days on its side of the other (the same day too).
    DayChoice("From", firstDay, allowed = { lastDay == null || it <= lastDay }) { day ->
        onPick(day?.let(::localDayStart), to)
    }
    DayChoice("To", lastDay, allowed = { firstDay == null || it >= firstDay }) { day ->
        onPick(from, day?.let { localDayStart(it + DAY_MS) })
    }
}

/**
 * "From: Any ▾" or "From: 2026-03-01 ▾", opening Material 3's date picker
 * (month arrows; the month title opens a list of years). Only days
 * [allowed] can be picked, so the range is never inverted (no typing
 * mode, which would bypass that). OK applies, Today picks today, "Any"
 * removes the date, Cancel keeps it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayChoice(label: String, day: Long?, allowed: (Long) -> Boolean, onPick: (Long?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text("$label: ${day?.let(::isoDate) ?: "Any"} ▾") }
    if (!open) return
    // Built with the factory, not rememberDatePickerState, which takes no
    // locale (the locale sets Monday as the first weekday).
    val state = remember {
        DatePickerState(
            locale = pickerLocale(),
            initialSelectedDateMillis = day,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = allowed(utcTimeMillis - utcTimeMillis % DAY_MS)
            },
        )
    }
    DatePickerDialog(
        onDismissRequest = { open = false },
        confirmButton = {
            TextButton(onClick = {
                open = false
                onPick(state.selectedDateMillis)
            }) { Text("OK") }
        },
        dismissButton = {
            Row {
                // Picks today at once; disabled when today is outside the
                // allowed days (e.g. "From" with a "To" in the past).
                val today = todayUtcMillis()
                TextButton(enabled = allowed(today), onClick = {
                    open = false
                    onPick(today)
                }) { Text("Today") }
                TextButton(onClick = {
                    open = false
                    onPick(null)
                }) { Text("Any") }
                TextButton(onClick = { open = false }) { Text("Cancel") }
            }
        },
    ) {
        // No typing mode: a typed date could invert the range; the calendar
        // only offers the allowed days.
        DatePicker(
            state,
            title = { Text(label, Modifier.padding(start = 24.dp, top = 16.dp)) },
            showModeToggle = false,
        )
    }
}

private const val DAY_MS = 86_400_000L

