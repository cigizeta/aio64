package io.github.cigizeta.mentes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.cigizeta.mentes.VerticalScrollbarFor
import io.github.cigizeta.mentes.games.ExplorerResult
import io.github.cigizeta.mentes.games.MasterGame
import io.github.cigizeta.mentes.games.MasterLookup
import io.github.cigizeta.mentes.games.MoveStat
import kotlinx.coroutines.launch

private val BAR_WHITE = Color(0xFFF2F2F2)
private val BAR_DRAW = Color(0xFFA0A0A0)
private val BAR_BLACK = Color(0xFF333333)

/** The Explorer's two sources. */
private enum class Source(val title: String) { Master("Master"), Personal("Personal") }

/**
 * The Explorer: the opening's name, the moves played from the board's
 * position (game counts and a results bar from White's side; a click plays
 * the move), and the games that reached it (a click opens the game there).
 * Two sources: Personal (every account's games, both colors together) and
 * Master (the master database, built by a Gradle task).
 */
@Composable
fun ExplorerTab(state: AnalysisState, modifier: Modifier) {
    val games = state.games ?: return
    val scope = rememberCoroutineScope()
    var source by remember { mutableStateOf(Source.Personal) }
    var view by remember { mutableStateOf<View>(View.Reading) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    state.revision
    val position = state.tree.current.position
    val hash = position.zobrist
    LaunchedEffect(hash, source, state.gamesRevision) {
        view = when (source) {
            Source.Personal -> View.Personal(games.explore(hash))
            Source.Master -> when (val m = state.master?.explore(hash) ?: MasterLookup.Missing) {
                MasterLookup.Missing -> View.Message("Master database not built yet.")
                MasterLookup.Unfinished -> View.Message("Master database not finished: run buildMaster or appendMaster again.")
                is MasterLookup.Found -> View.Master(m)
            }
        }
    }

    Column(modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val opening = state.openingName()
            Text(
                opening?.let { (eco, name) -> "$eco $name" } ?: "Starting position or unnamed",
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
            )
            SourceChoice(source) { source = it }
        }
        HorizontalDivider()

        val v = view
        val listState = rememberLazyListState()
        if (v is View.Message) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(v.text, color = muted)
            }
            return@Column
        }
        val moves = when (v) {
            is View.Personal -> v.result.moves
            is View.Master -> v.result.moves
            else -> emptyList()
        }
        val gameCount = when (v) {
            is View.Personal -> v.result.games.size
            is View.Master -> v.result.games.size
            else -> 0
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(Modifier.fillMaxSize().padding(end = 12.dp), state = listState) {
                when {
                    v == View.Reading -> item { Text("Reading...", color = muted) }
                    moves.isEmpty() && gameCount == 0 -> item {
                        Text(
                            if (v is View.Master) "No master game reached this position." else "None of your games reached this position.",
                            color = muted,
                        )
                    }
                    else -> {
                        val total = moves.sumOf { it.games }.coerceAtLeast(1)
                        items(moves, key = { "move/${it.uci}" }) { stat ->
                            val move = position.moveFromUci(stat.uci)
                            MoveRow(
                                san = move?.let { position.san(it) } ?: stat.uci,
                                stat = stat,
                                share = stat.games.toFloat() / total,
                                modifier = Modifier.fillMaxWidth().clickable(enabled = move != null) { move?.let(state::play) },
                            )
                        }
                        if (gameCount > 0) {
                            item {
                                Text(
                                    "Games reaching this position",
                                    Modifier.padding(top = 12.dp, bottom = 4.dp),
                                    style = MaterialTheme.typography.titleSmall,
                                )
                            }
                        }
                        if (v is View.Personal) {
                            items(v.result.games, key = { "game/${it.game.account.site}/${it.game.siteId}" }) { at ->
                                GameRow(at.game, Modifier.fillMaxWidth().clickable {
                                    scope.launch {
                                        val record = games.game(at.game.account, at.game.siteId)
                                        if (record == null) state.notice = "This game is no longer stored." else state.openPlayed(record, at.ply)
                                    }
                                })
                            }
                        }
                        if (v is View.Master) {
                            items(v.result.games, key = { "master/${it.key}" }) { g ->
                                MasterGameRow(g, Modifier.fillMaxWidth().clickable {
                                    scope.launch {
                                        val record = state.master?.game(g.key)
                                        if (record == null) state.notice = "This game is no longer stored." else state.openMaster(record, g.ply)
                                    }
                                })
                            }
                        }
                    }
                }
            }
            VerticalScrollbarFor(listState, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        }
    }
}

/** What the Explorer shows below its title. */
private sealed interface View {
    data object Reading : View
    data class Message(val text: String) : View
    data class Personal(val result: ExplorerResult) : View
    data class Master(val result: MasterLookup.Found) : View
}

/**
 * A master game: year, White (rating) - Black (rating), result as 1-0, ½
 * or 0-1, and the event, cut to fit.
 */
@Composable
private fun MasterGameRow(game: MasterGame, modifier: Modifier) {
    val small = MaterialTheme.typography.bodySmall
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    fun player(name: String, elo: Int?) = name + (elo?.let { " ($it)" } ?: "")
    Row(modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            game.date?.take(4)?.takeIf { y -> y.all { it.isDigit() } }.orEmpty(),
            Modifier.width(44.dp),
            style = small,
            color = muted,
        )
        Text(
            "${player(game.white, game.whiteElo)} - ${player(game.black, game.blackElo)}",
            Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            when (game.result) { "1-0" -> "1-0"; "0-1" -> "0-1"; "1/2-1/2" -> "½"; else -> "*" },
            Modifier.width(36.dp),
            textAlign = TextAlign.Center,
            fontWeight = FontWeight.Bold,
        )
        Text(
            game.event.orEmpty(),
            Modifier.width(160.dp),
            style = small,
            color = muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** "Master | Personal". */
@Composable
private fun SourceChoice(value: Source, onPick: (Source) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Source.entries.forEach { s ->
            Text(
                s.title,
                Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .then(if (value == s) Modifier.background(MaterialTheme.colorScheme.primaryContainer) else Modifier)
                    .clickable { onPick(s) }
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** A move: SAN, game count right-aligned, and a bar of White wins,
 * draws and Black wins (always from White's side). */
@Composable
private fun MoveRow(san: String, stat: MoveStat, share: Float, modifier: Modifier) {
    Row(modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(san, Modifier.width(72.dp), fontWeight = FontWeight.SemiBold)
        Text(
            "${stat.games}",
            Modifier.width(56.dp).padding(end = 8.dp),
            textAlign = TextAlign.End,
            style = MaterialTheme.typography.bodySmall,
        )
        Text(
            "${(share * 100).toInt()}%",
            Modifier.width(44.dp).padding(end = 8.dp),
            textAlign = TextAlign.End,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ResultsBar(stat, Modifier.weight(1f).height(16.dp))
    }
}

@Composable
private fun ResultsBar(stat: MoveStat, modifier: Modifier) {
    val total = stat.games.coerceAtLeast(1).toFloat()
    Row(modifier.clip(RoundedCornerShape(3.dp))) {
        listOf(
            Triple(stat.whiteWins, BAR_WHITE, Color.Black),
            Triple(stat.draws, BAR_DRAW, Color.White),
            Triple(stat.blackWins, BAR_BLACK, Color.White),
        ).filter { it.first > 0 }.forEach { (n, bg, fg) ->
            val pct = (n / total * 100).toInt()
            Box(Modifier.weight(n / total).fillMaxHeight().background(bg), contentAlignment = Alignment.Center) {
                if (pct >= 12) Text("$pct%", style = MaterialTheme.typography.labelSmall, color = fg)
            }
        }
    }
}
