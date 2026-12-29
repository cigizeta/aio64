package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.OutlinedButton
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import io.github.cigizeta.aio64.VerticalScrollbarFor
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.games.GameFilter
import io.github.cigizeta.aio64.games.GameSummary
import io.github.cigizeta.aio64.games.GamesService
import io.github.cigizeta.aio64.games.title
import io.github.cigizeta.aio64.games.toLine
import io.github.cigizeta.aio64.settings.Account
import kotlinx.coroutines.launch

/** Games on a page of Finished games, and notes on one of the Notes page's
 * lists. */
internal const val PAGE = 20

/** The page numbers shown, around the current one. */
private const val PAGE_NUMBERS = 3

/**
 * Finished games: every followed account's games, newest first, a page of
 * [PAGE] at a time, with Google's old pager at the end of the page:
 * Previous, the page numbers around the current one, Next (no endless
 * scrolling, developer). One filter, the followed account; Sync is in More. A tap on a row opens
 * the game on the one board, at its end, in place of what it held.
 */
@Composable
fun FinishedGames(state: AnalysisState, modifier: Modifier, header: (@Composable () -> Unit)? = null) {
    val games = state.games
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val scope = rememberCoroutineScope()
    // In the state, not here: the screen is left and come back to.
    var page by state::finishedPage
    val account = state.finishedAccount
    // The page last read, kept in the state: back on the tab it shows at
    // once, not "Reading...", while it is read again (developer, 2026-12-22).
    fun cached() = state.finishedShownPage?.takeIf { it.page == page && it.account == account }
    var followed by remember { mutableStateOf(cached()?.followed) }
    var rows by remember { mutableStateOf(cached()?.rows) }
    // The accounts' counts add up to the total, or a little more when two
    // followed accounts played each other (listed once): the pages shown
    // are an estimate, Next is exact.
    var total by remember { mutableStateOf(cached()?.total ?: 0) }
    var hasNext by remember { mutableStateOf(cached()?.hasNext ?: false) }
    // Back from a board, or after a restart: where the list was.
    val listState = rememberPlacedList(state.finishedScroll, ready = rows != null) { state.scrolled(HomeTab.Finished, it) }
    // The page last read here: only another page starts at its top.
    var pageRead by remember { mutableStateOf<Int?>(null) }
    val filter = GameFilter(accounts = setOfNotNull(account))
    // A read that failed (a damaged database file): said, with Try again,
    // instead of "Reading..." for ever.
    var problem by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableStateOf(0) }
    LaunchedEffect(games, page, state.gamesRevision, state.reviewsRevision, account, attempt) {
        if (games == null) return@LaunchedEffect
        // Another page or account: "Reading..." until it is read. The same
        // one (back on the tab, a sync) stays in view meanwhile.
        if (cached() == null) rows = null
        problem = null
        try {
            val summaries = games.summaries()
            followed = summaries.map { it.account }
            // An account no longer followed, or a single one left (the
            // filter hidden): back to all, so an account followed later
            // shows at once (developer). The effect runs again.
            if (account != null && (summaries.size < 2 || summaries.none { it.account == account })) {
                state.filterFinished(null)
                return@LaunchedEffect
            }
            total = summaries.filter { account == null || it.account == account }.sumOf { it.games }
            // Games changed since this page was read (a sync): follow its
            // first game, which newer games have pushed down, to the page
            // it is on now.
            val anchor = state.finishedAnchor
            if (anchor != null && page > 0 && state.finishedReadAt != state.gamesRevision) {
                state.finishedReadAt = state.gamesRevision
                val at = findGame(games, filter, anchor, from = page * PAGE)
                if (at != null && at / PAGE != page) {
                    // The effect runs again for the new page.
                    page = at / PAGE
                    return@LaunchedEffect
                }
            }
            // One more than a page tells whether a next page exists.
            val read = games.games(filter, page * PAGE, PAGE + 1)
            hasNext = read.size > PAGE
            rows = read.take(PAGE)
            state.finishedShownPage = FinishedPage(page, account, summaries.map { it.account }, read.take(PAGE), total, hasNext)
            state.finishedAnchor = read.firstOrNull()?.let(::key)
            state.finishedReadAt = state.gamesRevision
            // A new page starts at its top; the same page (a sync, coming
            // back) stays where it was.
            if (pageRead != null && pageRead != page) listState.scrollToItem(0)
            pageRead = page
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            problem = "The games could not be read: ${e.message ?: e::class.simpleName}"
        }
    }

    val accounts = followed
    val list = rows
    var choosing by remember { mutableStateOf(false) }
    // The scroll bar (the desktop only) in the list's right margin.
    Box(modifier) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp), state = listState) {
        // The "Last synced" line scrolls with the list (developer).
        if (header != null) item { header() }
        // The one filter: which followed account; only when there is a choice.
        if (accounts != null && accounts.size >= 2) {
            item { AccountLine(account, onClick = { choosing = true }) }
        }
        when {
            games == null -> item { Text("Games are not available here.", color = muted) }
            problem != null -> item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(problem.orEmpty(), color = MaterialTheme.colorScheme.error)
                    OutlinedButton(onClick = { attempt++ }) { Text("Try again") }
                }
            }
            accounts == null || list == null -> item { Text("Reading...", color = muted) }
            accounts.isEmpty() -> item { Text("No monitored accounts: add them in Settings.", color = muted) }
            list.isEmpty() && page == 0 -> item { Text("No games yet: Sync games is in More.", color = muted) }
            else -> {
                // The pager both above and below the page, as on a forum.
                val pages = maxOf((total + PAGE - 1) / PAGE, page + if (hasNext) 2 else 1)
                item { Pager(page, pages, hasNext, onPage = { page = it }) }
                items(list, key = ::key) { game ->
                    val line = game.toLine(accounts)
                    GameLineRow(
                        line,
                        Modifier.fillMaxWidth(),
                        onOpen = {
                            scope.launch {
                                val record = games.game(game.account, game.siteId)
                                if (record == null) state.notice = "This game is no longer stored." else state.openPlayed(record)
                            }
                        },
                        trailing = { ReviewMark(state, game, line.whiteIsYou, line.blackIsYou) },
                        studied = (game.account.site to game.siteId) in state.studiedGames,
                    )
                }
                item { Pager(page, pages, hasNext, onPage = { page = it }) }
            }
        }
    }
    // Over the list, so it takes the mouse.
    VerticalScrollbarFor(listState, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
    if (choosing && accounts != null) {
        PortraitDialog(onDismiss = { choosing = false }) {
            // In the accounts' usual order (Settings' too): Chess.com first.
            (listOf<Account?>(null) + accounts).forEach { a ->
                DropdownMenuItem(
                    modifier = MENU_ITEM,
                    contentPadding = MENU_PADDING,
                    text = { Text(accountName(a), fontWeight = if (a == account) FontWeight.Bold else FontWeight.Normal) },
                    onClick = {
                        state.filterFinished(a)
                        choosing = false
                    },
                )
            }
        }
    }
}

/** "calogero81 · Chess.com", the site muted as in the game rows (followed
 * accounts are on both sites, developer); "All accounts" for null. */
@Composable
private fun accountName(account: Account?): AnnotatedString = buildAnnotatedString {
    if (account == null) {
        append("All accounts")
        return@buildAnnotatedString
    }
    append(account.username)
    withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Normal)) {
        append(" · ${account.site.title}")
    }
}

/** A page of Finished games as last read, with what was read with it. */
internal class FinishedPage(
    val page: Int,
    val account: Account?,
    val followed: List<Account>,
    val rows: List<GameSummary>,
    val total: Int,
    val hasNext: Boolean,
)

/** The filter line: the account shown, and a triangle to change it; in an
 * outlined box as the pager's, so it stands out as a control (developer). */
@Composable
private fun AccountLine(account: Account?, onClick: () -> Unit) {
    val shape = RoundedCornerShape(6.dp)
    Row(
        Modifier
            .padding(top = 4.dp, bottom = 8.dp)
            .fillMaxWidth()
            .height(40.dp)
            .border(1.dp, MaterialTheme.colorScheme.primary, shape)
            .clip(shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(accountName(account), Modifier.weight(1f), color = MaterialTheme.colorScheme.primary)
        Text("▼", color = MaterialTheme.colorScheme.primary)
    }
}

private fun key(g: GameSummary): String = "${g.account.site}/${g.siteId}"

/** Where the game [anchor] is now in the list, searching on from [from]
 * (a sync only adds newer games, so it can only have moved down); null if
 * not found within [FOLLOW_LIMIT] games. */
private suspend fun findGame(games: GamesService, filter: GameFilter, anchor: String, from: Int): Int? {
    var offset = from
    while (offset < from + FOLLOW_LIMIT) {
        val chunk = games.games(filter, offset, FOLLOW_CHUNK)
        val i = chunk.indexOfFirst { key(it) == anchor }
        if (i >= 0) return offset + i
        if (chunk.size < FOLLOW_CHUNK) return null
        offset += FOLLOW_CHUNK
    }
    return null
}

/** How far a sync's new games are followed: a game pushed further down
 * leaves the page as it is. */
private const val FOLLOW_LIMIT = 2000
private const val FOLLOW_CHUNK = 200

/**
 * The pages to show, from 0: [PAGE_NUMBERS] around [page], nothing else
 * (no first or last page, no dots: developer), so "< 1 2 3 >", then
 * "< 2 3 4 >". All of them when fewer.
 */
internal fun pagerSlots(page: Int, pages: Int): List<Int> {
    if (pages <= PAGE_NUMBERS) return (0 until pages).toList()
    val start = (page - PAGE_NUMBERS / 2).coerceIn(0, pages - PAGE_NUMBERS)
    return (start until start + PAGE_NUMBERS).toList()
}

/**
 * Previous, the page numbers ([pagerSlots]), Next, each in a box as on a
 * forum's pager; the current page filled. Pages count from 0 here, from 1
 * on screen.
 */
@Composable
internal fun Pager(page: Int, pages: Int, hasNext: Boolean, onPage: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The arrows are the bottom bar's own, as large: |< to page 1 (no
        // >|: the oldest games are rarely wanted, developer), < and >.
        PageBox(enabled = page > 0, current = false, onClick = { onPage(0) }) { ArrowIcon(forward = false, toEnd = true) }
        PageBox(enabled = page > 0, current = false, onClick = { onPage(page - 1) }) { ArrowIcon(forward = false, toEnd = false) }
        // Up to page 99, three numbers; past it (2,000 games, hardly ever),
        // the current page alone, in a box as wide as its digits.
        val slots = pagerSlots(page, pages)
        val wide = slots.any { it + 1 >= 100 }
        for (p in if (wide) listOf(page) else slots) {
            PageBox(enabled = true, current = p == page, onClick = { onPage(p) }, fit = wide) {
                Text(
                    "${p + 1}",
                    fontWeight = if (p == page) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        PageBox(enabled = hasNext, current = false, onClick = { onPage(page + 1) }) { ArrowIcon(forward = true, toEnd = false) }
    }
}

/**
 * One box of the pager, all the same size: wide enough for a two-digit
 * page, so the row neither grows nor moves as the numbers do; six boxes,
 * their gaps and the list's margins take 352 dp, within a common phone's
 * 360 dp or more. [fit]: as wide as its digits instead (the lone page past
 * 99). Outlined, filled when [current]; dimmed when not [enabled] (an arrow
 * at an end), keeping its place.
 */
@Composable
private fun PageBox(enabled: Boolean, current: Boolean, onClick: () -> Unit, fit: Boolean = false, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(6.dp)
    val color = when {
        current -> colors.onPrimary
        enabled -> colors.primary
        else -> colors.outlineVariant
    }
    Box(
        Modifier
            // Wider than tall: a rectangle (a square looked too tall).
            .then(
                if (fit) Modifier.height(34.dp).widthIn(min = PAGE_BOX_WIDTH)
                else Modifier.size(PAGE_BOX_WIDTH, 34.dp),
            )
            .then(if (current) Modifier.background(colors.primary, shape) else Modifier)
            .border(1.dp, if (enabled || current) colors.primary else colors.outlineVariant, shape)
            .then(if (enabled && !current) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides color) {
            // A margin around the digits of a box as wide as they are.
            Box(if (fit) Modifier.padding(horizontal = 12.dp) else Modifier) { content() }
        }
    }
}

/** Fits "99" in the body font with a margin, and the arrows. */
private val PAGE_BOX_WIDTH = 48.dp
