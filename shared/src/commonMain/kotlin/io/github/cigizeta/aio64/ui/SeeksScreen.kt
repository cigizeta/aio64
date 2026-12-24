package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.lichess.Correspondence
import io.github.cigizeta.aio64.lichess.DAYS_PER_MOVE
import io.github.cigizeta.aio64.lichess.Seek
import io.github.cigizeta.aio64.lichess.SeekChoices
import io.github.cigizeta.aio64.lichess.SeekRatings
import kotlinx.coroutines.launch

/** Your open Lichess correspondence seeks, and New seek: a screen in place
 * of the app, as About. Read when it opens, when the app comes back to the
 * screen and after a post; an accepted seek leaves the list, its game comes
 * to Ongoing. */
@Composable
internal fun SeeksScreen(state: AnalysisState, onBack: () -> Unit) {
    val service = state.correspondence
    val me = state.lichessOwner()
    var form by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().height(48.dp).background(MaterialTheme.colorScheme.surfaceVariant),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = "Back" }) { BackIcon() }
            Text("Lichess seeks", style = MaterialTheme.typography.titleMedium)
        }
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val small = MaterialTheme.typography.bodySmall
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            if (service == null || me == null) {
                Text(NO_LICHESS_TOKEN, style = small, color = muted)
            } else {
                LaunchedEffect(me, state.timesShown) {
                    service.readSeeks()
                    service.readMyRating()
                }
                Button(onClick = { form = true }) { Text("New seek") }
                val seeks = service.seeks
                val problem = service.seeksProblem
                when {
                    problem != null ->
                        Text("Your open seeks could not be read. $problem", style = small, color = MaterialTheme.colorScheme.error)
                    seeks == null -> Text("Reading...", style = small, color = muted)
                    seeks.isEmpty() -> Text("No open seeks.", style = small, color = muted)
                    else -> Column { seeks.forEach { SeekRow(it) } }
                }
            }
        }
    }
    if (form && service != null && me != null) SeekForm(state, service, onClose = { form = false })
}

/** "3 days per move · rated": all that Lichess's list tells of a seek. */
@Composable
private fun SeekRow(seek: Seek) {
    val days = when (seek.days) {
        null -> "Unlimited"
        1 -> "1 day per move"
        else -> "${seek.days} days per move"
    }
    Column {
        Text("$days · ${if (seek.rated) "rated" else "casual"}", Modifier.padding(vertical = 10.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** A new seek, starting from the last one's choices. Stays open, reading
 * "Posting…", until Lichess answers; a refusal is shown in it, the choices
 * kept. */
@Composable
private fun SeekForm(state: AnalysisState, service: Correspondence, onClose: () -> Unit) {
    var choices by remember { mutableStateOf(state.seekChoices) }
    var posting by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val mine = service.myRating
    val request = choices.request(mine)
    // The page could not read the rating: another try, now that it matters.
    LaunchedEffect(Unit) { if (service.myRatingProblem != null) service.readMyRating() }
    fun post() {
        if (request == null || posting) return
        posting = true
        problem = null
        scope.launch {
            problem = service.postSeek(request)
            posting = false
            if (problem == null) {
                state.rememberSeek(choices)
                onClose()
            }
        }
    }
    AlertDialog(
        onDismissRequest = { if (!posting) onClose() },
        title = { Text("New seek") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // 1, 2, 3 and 5, then 7, 10 and 14 (developer, 2026-12-24).
                Choices("Days per move", DAYS_PER_MOVE, 4, choices.days,!posting, { it.toString() }) { choices = choices.copy(days = it) }
                Choices("Mode", listOf(true, false), 2, choices.rated, !posting, { if (it) "Rated" else "Casual" }) { choices = choices.copy(rated = it) }
                Column {
                    val provisional = mine?.provisional == true
                    // One line, "-100 to +200" from your rating, each end
                    // tapped to change it: as Chess.com's (developer,
                    // 2026-12-24).
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Opponent's rating", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                        if (provisional) NoGap("-∞") else {
                            Gap("Below yours", -choices.below, -SeekChoices.MAX_GAP..0, !posting) { choices = choices.copy(below = -it) }
                        }
                        // An en dash.
                        Text("\u2013", Modifier.padding(horizontal = 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (provisional) NoGap("+∞") else {
                            Gap("Above yours", choices.above, 0..SeekChoices.MAX_GAP, !posting) { choices = choices.copy(above = it) }
                        }
                    }
                    // Only why it cannot be posted: the ratings the gap
                    // comes to are used, not shown (developer, 2026-12-24).
                    val (text, wrong) = when (choices.ratings(mine)) {
                        SeekRatings.Anyone, is SeekRatings.Between -> null to false
                        SeekRatings.Empty -> "Leave some room below or above your rating." to true
                        SeekRatings.Unknown -> when (val unread = service.myRatingProblem) {
                            null -> "Reading your rating..." to false
                            else -> "Your rating, which the range is made from, could not be read. $unread" to true
                        }
                    }
                    if (text != null) Text(text, color = if (wrong) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                }
                problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = ::post, enabled = request != null && !posting) { Text(if (posting) "Posting…" else "Post seek") }
        },
        dismissButton = { TextButton(onClick = onClose, enabled = !posting) { Text("Cancel") } },
    )
}

private val GAP_PADDING = PaddingValues(horizontal = 10.dp)

/** Material's own drop-down arrow (its ArrowDropDown icon, same shape and
 * size), drawn here: the app does not include the icons library. */
@Composable
private fun DropDownIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        // On the icon's grid of 24 units.
        val u = size.width / 24f
        drawPath(
            Path().apply {
                moveTo(7 * u, 10 * u)
                lineTo(12 * u, 15 * u)
                lineTo(17 * u, 10 * u)
                close()
            },
            color,
        )
    }
}

/** An end of the range with a provisional rating: no limit, nothing to tap. */
@Composable
private fun NoGap(text: String) {
    OutlinedButton(onClick = {}, enabled = false, shape = MaterialTheme.shapes.small, contentPadding = GAP_PADDING) {
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

/** One end of the rating gap, "-500" or "+200": a tap lists the others, in
 * Lichess's app's steps. The border and the arrow say that it can be tapped
 * (developer, 2026-12-24). [label] is for screen readers. */
@Composable
private fun Gap(label: String, value: Int, range: IntRange, enabled: Boolean, onPick: (Int) -> Unit) {
    fun signed(gap: Int) = if (gap > 0) "+$gap" else "$gap"
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(
            onClick = { open = true },
            modifier = Modifier.semantics { contentDescription = "$label: ${signed(value)}" },
            enabled = enabled,
            shape = MaterialTheme.shapes.small,
            contentPadding = GAP_PADDING,
        ) {
            Text(signed(value), style = MaterialTheme.typography.titleMedium, maxLines = 1)
            DropDownIcon()
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            (range step SeekChoices.GAP_STEP).forEach { gap ->
                DropdownMenuItem(
                    text = { Text(signed(gap), fontWeight = if (gap == value) FontWeight.Bold else FontWeight.Normal) },
                    onClick = {
                        open = false
                        onPick(gap)
                    },
                )
            }
        }
    }
}

/** Radio buttons in columns, [perLine] to a line. */
@Composable
private fun <T> Choices(label: String, values: List<T>, perLine: Int, selected: T, enabled: Boolean, name: (T) -> String, onPick: (T) -> Unit) {
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge)
        values.chunked(perLine).forEach { line ->
            Row(Modifier.fillMaxWidth()) {
                line.forEach { v ->
                    Row(Modifier.weight(1f).clickable(enabled = enabled) { onPick(v) }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = v == selected, onClick = { onPick(v) }, enabled = enabled)
                        Text(name(v), maxLines = 1)
                    }
                }
                // A shorter line keeps the columns of the one above.
                if (line.size < perLine) Spacer(Modifier.weight((perLine - line.size).toFloat()))
            }
        }
    }
}
