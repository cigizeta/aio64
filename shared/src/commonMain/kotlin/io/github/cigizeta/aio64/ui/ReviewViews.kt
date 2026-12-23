package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.Button
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import io.github.cigizeta.aio64.chess.Color
import androidx.compose.ui.graphics.Color as UiColor
import io.github.cigizeta.aio64.review.MoveClass
import io.github.cigizeta.aio64.review.ReviewLevel

/** Modal: only its buttons close it (developer, 2026-12-23). */
private val MODAL = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)

/** The class's symbol in the Review tab: the move list's, and for the
 * classes it leaves unmarked, ticks, one per level. Not ASCII: no ASCII
 * mark reads as "good" without chess meaning (developer, 2026-12-23), and
 * these never reach a PGN. */
private fun MoveClass.tableSymbol(): String = symbol ?: when (this) {
    MoveClass.BEST -> "✓✓✓"
    MoveClass.EXCELLENT -> "✓✓"
    MoveClass.GOOD -> "✓"
    else -> ""
}

/** The class's color: green for good moves, darker the better; teal and
 * blue for the rare ones; yellow, orange, red for worse and worse; pink-red
 * for a chance missed. Mid shades, readable on a light background
 * (working choices). */
private fun MoveClass.color(): UiColor = when (this) {
    MoveClass.BRILLIANT -> UiColor(0xFF00897B)
    MoveClass.GREAT -> UiColor(0xFF1E88E5)
    MoveClass.BEST -> UiColor(0xFF2E7D32)
    MoveClass.EXCELLENT -> UiColor(0xFF43A047)
    MoveClass.GOOD -> UiColor(0xFF6E8F6E)
    MoveClass.INACCURACY -> UiColor(0xFFC49000)
    MoveClass.MISTAKE -> UiColor(0xFFEF6C00)
    MoveClass.MISS -> UiColor(0xFFE0507A)
    MoveClass.BLUNDER -> UiColor(0xFFD32F2F)
}

/** The class's name in the Review tab. */
private fun MoveClass.title(): String = when (this) {
    MoveClass.BRILLIANT -> "Brilliant"
    MoveClass.GREAT -> "Great"
    MoveClass.BEST -> "Best"
    MoveClass.EXCELLENT -> "Excellent"
    MoveClass.GOOD -> "Good"
    MoveClass.INACCURACY -> "Inaccuracy"
    MoveClass.MISTAKE -> "Mistake"
    MoveClass.BLUNDER -> "Blunder"
    MoveClass.MISS -> "Miss"
}

/**
 * The review dialog, one dialog from start to end: first the choice of
 * level (the last one chosen preselected), then, once started, the progress
 * with Cancel. It closes when the review ends.
 */
@Composable
internal fun ReviewDialog(state: AnalysisState) {
    val run = state.reviewRun
    if (run != null) {
        AlertDialog(
            onDismissRequest = {},
            properties = MODAL,
            title = { Text("${run.level.title} review") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val p = run.progress
                    Text("Pass ${p?.pass ?: 1}")
                    // Before the first figures (the engine starting): an
                    // empty bar, not Material's waiting animation.
                    val ready = p != null && p.planned > 0
                    LinearProgressIndicator(
                        progress = { if (ready) p.done.toFloat() / p.planned else 0f },
                        modifier = Modifier.fillMaxWidth(),
                        drawStopIndicator = {}, // Material's dot at the track's end: noise here
                    )
                    // Kept while starting too, so the dialog does not grow.
                    Text(
                        if (ready) "Position ${p.done} of ${p.planned}" else "",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { state.cancelReview() }) { Text("Cancel") } },
        )
        return
    }
    if (!state.reviewChoosing) return
    val levels = state.reviewLevels()
    var chosen by remember(levels) { mutableStateOf(ReviewLevel.STANDARD.takeIf { it in levels } ?: levels.first()) }
    AlertDialog(
        onDismissRequest = {},
        properties = MODAL,
        title = { Text(if (state.boardReview() == null) "Game review" else "Review deeper") },
        text = {
            Column {
                for (level in levels) {
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = level == chosen, onClick = { chosen = level }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = level == chosen, onClick = { chosen = level })
                        Text(level.title)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { state.startReview(chosen) }) { Text("Review") } },
        dismissButton = { TextButton(onClick = { state.closeReviewDialog() }) { Text("Cancel") } },
    )
}

/**
 * The Review tab: after a review, a count per side for every class, with a
 * symbol or not, the level it was made at, and Review deeper while a deeper
 * level is left. Before one, why there is none, or the Review button.
 */
@Composable
internal fun ReviewTab(state: AnalysisState, modifier: Modifier) {
    state.revision
    val tree = state.tree
    val review = state.boardReview()
    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (tree.isLive) return@Column
        if (review == null) {
            val why = when {
                tree.root.children.isEmpty() -> "No moves to review."
                state.reviewLauncher == null -> "No engine on this device."
                else -> null
            }
            Text(
                why ?: "No review yet for this game.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (why == null) Button(onClick = { state.openReviewDialog() }, enabled = state.canReview()) { Text("Review") }
            return@Column
        }
        // Who moved at each ply: the side to move at the start, then turns.
        val whiteFirst = tree.root.position.sideToMove == Color.WHITE
        val counts = MoveClass.entries.associateWith { IntArray(2) }
        review.classes.forEachIndexed { i, code ->
            val c = MoveClass.of(code) ?: return@forEachIndexed
            val white = (i % 2 == 0) == whiteFirst
            counts.getValue(c)[if (white) 0 else 1]++
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("${review.level.title} review", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (state.reviewLevels().isNotEmpty()) {
                Button(onClick = { state.openReviewDialog() }, enabled = state.canReview()) { Text("Review deeper") }
            }
        }
        // The class's name takes what the narrow columns leave (it never
        // wraps). Black's counts get a column only as wide as the digits,
        // so the symbols sit halfway between the two sides' counts; its
        // heading spans the symbols' column too.
        // The symbols' column grows with the panel: roomy on the desktop,
        // narrower on the phone, where the names need the space.
        BoxWithConstraints(Modifier.fillMaxWidth()) {
        val symbolWidth = (maxWidth * 0.38f).coerceIn(SYMBOL_MIN, SYMBOL_MAX)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text("", Modifier.weight(1f))
            Heading("White", WHITE_WIDTH)
            Heading("Black", symbolWidth + DIGITS_WIDTH)
        }
        // Forced moves are no class (the code '-'), so not counted. The
        // order: class, White's count, symbol, Black's count; the whole row
        // in the class's color.
        for (c in MoveClass.entries) {
            val (white, black) = counts.getValue(c).let { it[0] to it[1] }
            val color = c.color()
            Row(Modifier.fillMaxWidth()) {
                // Semi-bold throughout: colored text reads lighter than black.
                val weight = FontWeight.SemiBold
                Text(
                    c.title(), Modifier.weight(1f), color = color, fontWeight = weight,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                )
                Count(white, WHITE_WIDTH, color, weight)
                Text(
                    // Nudged right: Black's narrow column still leaves a
                    // little room left of one or two digits.
                    c.tableSymbol(), Modifier.width(symbolWidth).padding(start = 16.dp), color = color, fontWeight = weight,
                    textAlign = TextAlign.Center, maxLines = 1, softWrap = false,
                )
                Count(black, DIGITS_WIDTH, color, weight)
            }
        }
        }
        }
    }
}

/** A side's heading above its counts ("White", "Black": the players' names
 * are in the title already, and long ones did not fit). */
@Composable
private fun Heading(name: String, width: Dp) {
    Text(name, Modifier.width(width), textAlign = TextAlign.End, fontWeight = FontWeight.SemiBold, maxLines = 1)
}

/** A count, right-aligned under its side's heading (units under units, in
 * equal-width digits). */
@Composable
private fun Count(n: Int, width: Dp, color: UiColor, weight: FontWeight) {
    Text(
        "$n",
        Modifier.width(width),
        color = color,
        fontWeight = weight,
        textAlign = TextAlign.End,
        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
    )
}

/** White's counts, under its heading. */
private val WHITE_WIDTH = 72.dp
/** The symbols' column, a share of the panel between these bounds. */
private val SYMBOL_MIN = 96.dp
private val SYMBOL_MAX = 240.dp
/** Black's counts: three digits; no game has a thousand moves of one class. */
private val DIGITS_WIDTH = 32.dp
