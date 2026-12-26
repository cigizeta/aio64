package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.Button
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.chess.Color
import androidx.compose.ui.graphics.Color as UiColor
import io.github.cigizeta.aio64.review.MoveClass
import io.github.cigizeta.aio64.review.accuracies
import kotlinx.coroutines.launch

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
 * (working choices). Also the marked moves' color in the move list. */
internal fun MoveClass.color(): UiColor = when (this) {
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

/** 1st, 2nd, 3rd, 4th, ..., 11th, 12th, 13th, 21st. */
private fun ordinal(n: Int): String {
    val suffix = if (n % 100 in 11..13) "th" else when (n % 10) {
        1 -> "st"
        2 -> "nd"
        3 -> "rd"
        else -> "th"
    }
    return "$n$suffix"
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
 * The Review tab (developer, 2026-12-23: reviews run in the background, on
 * a queue): the title "Game review", with Review, Review again (one made
 * with older rules) or Cancel on its right, then why there is no review or
 * the game's place in the queue, then each side's accuracy and counts per
 * class, an older review's until the new one is done. Blank on live boards.
 */
@Composable
internal fun ReviewTab(state: AnalysisState, modifier: Modifier) {
    state.revision
    val tree = state.tree
    val scope = rememberCoroutineScope()
    val reviewState = state.reviewState()
    val review = state.boardReview()
    val again = reviewState == AnalysisState.ReviewState.Done && review?.outdated == true && state.canReview()
    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (reviewState == AnalysisState.ReviewState.Live) return@Column
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Game review", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            when (reviewState) {
                AnalysisState.ReviewState.NotReviewed ->
                    Button(onClick = { scope.launch { state.queueReview() } }) { Text("Review") }
                AnalysisState.ReviewState.Queued, AnalysisState.ReviewState.Reviewing ->
                    OutlinedButton(onClick = { scope.launch { state.cancelReview() } }) { Text("Cancel") }
                else -> if (again) Button(onClick = { scope.launch { state.queueReview() } }) { Text("Review again") }
            }
        }
        val note: String? = when (reviewState) {
            AnalysisState.ReviewState.Anonymous -> "Reviews are for saved finished games."
            AnalysisState.ReviewState.TooShort -> "Too few moves to review."
            AnalysisState.ReviewState.NoEngine -> "No engine on this device."
            AnalysisState.ReviewState.NotReviewed -> "No review yet for this game."
            // No progress shown: nothing to wait for, the review appears
            // here when done (developer, 2026-12-23).
            AnalysisState.ReviewState.Queued -> {
                val queue = state.reviewQueue
                val at = queue.indexOf(state.reviewKey()) + 1
                "Added to the review queue (${ordinal(at)} of ${queue.size}). " +
                    "You can keep using Aio64: the review will appear here when it is done."
            }
            AnalysisState.ReviewState.Reviewing -> "Being reviewed now. It will appear here when it is done."
            else -> if (again) {
                "This review was made by an older version of Aio64. Review again for a more accurate one."
            } else {
                null
            }
        }
        if (note != null) {
            Text(note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (review == null || reviewState == AnalysisState.ReviewState.TooShort) return@Column
        // Who moved at each ply: the side to move at the start, then turns.
        val whiteFirst = tree.root.position.sideToMove == Color.WHITE
        val counts = MoveClass.entries.associateWith { IntArray(2) }
        review.classes.forEachIndexed { i, code ->
            val c = MoveClass.of(code) ?: return@forEachIndexed
            val white = (i % 2 == 0) == whiteFirst
            counts.getValue(c)[if (white) 0 else 1]++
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
        // Not for a review made before the losses were kept. Without the
        // points lost: they would be read as centipawns, and the counts
        // below tell more (developer, 2026-12-26).
        if (review.losses != null) {
            val (white, black) = accuracies(review.losses, whiteFirst)
            Row(Modifier.fillMaxWidth()) {
                Text(
                    "Accuracy", Modifier.weight(1f), fontWeight = FontWeight.SemiBold,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                )
                Accuracy(white, WHITE_WIDTH)
                // Wider than a count: it spans the symbols' column, as the
                // heading does.
                Accuracy(black, symbolWidth + DIGITS_WIDTH)
            }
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

/** A side's accuracy, right-aligned under its heading. */
@Composable
private fun Accuracy(value: Double?, width: Dp) {
    Text(
        oneDecimal(value),
        Modifier.width(width),
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.End,
        maxLines = 1,
        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
    )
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
