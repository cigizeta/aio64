package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.games.GameSummary
import io.github.cigizeta.aio64.review.accuracies
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * A Finished games row's review state, right of its players (developer,
 * 2026-12-23), exactly one of: the bulb (not reviewed; a tap queues it),
 * people in line (queued or being reviewed, again too; no tap: Cancel is in
 * the Review tab), the two accuracies, each on its player's line, or a
 * greyed bulb (a side never moved: too short to review; developer,
 * 2026-12-25). No bulb of either kind when this device cannot review.
 */
@Composable
internal fun ReviewMark(state: AnalysisState, game: GameSummary, whiteBold: Boolean, blackBold: Boolean) {
    val key = game.account.site to game.siteId
    when {
        // Disabled, the button greys the bulb and aligns it with the others.
        !game.reviewable -> if (state.canReview()) {
            IconButton(onClick = {}, enabled = false) {
                BulbIcon(Modifier.semantics { contentDescription = "Too few moves to review" })
            }
        }
        key in state.reviewQueue ->
            QueueIcon(Modifier.semantics { contentDescription = "Queued for review" })
        game.reviewClasses != null -> {
            // Both "--" for a review made before the losses were kept.
            val (white, black) = accuracies(game.reviewLosses, game.whiteMovesFirst)
            // The names' own style, so each number sits on its player's
            // line, bold like a followed player's name.
            val digits = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            // Always as wide as the widest number: centered in the row's box,
            // a pair with 100.0 would end further right than the others.
            val measurer = rememberTextMeasurer()
            val density = LocalDensity.current
            val width = remember(measurer, digits, density) {
                with(density) { measurer.measure("100.0", digits.copy(fontWeight = FontWeight.Bold)).size.width.toDp() }
            }
            Column(Modifier.widthIn(min = width), horizontalAlignment = Alignment.End) {
                Text(oneDecimal(white), style = digits, fontWeight = if (whiteBold) FontWeight.Bold else null)
                Text(oneDecimal(black), style = digits, fontWeight = if (blackBold) FontWeight.Bold else null)
            }
        }
        state.canReview() -> {
            val scope = rememberCoroutineScope()
            IconButton(onClick = { scope.launch { state.queueReview(key.first, key.second) } }) {
                BulbIcon(Modifier.semantics { contentDescription = "Review this game" })
            }
        }
    }
}

/** An accuracy: 87.4; "--" for a side without one. */
internal fun oneDecimal(x: Double?): String {
    if (x == null) return "--"
    val tenths = (x * 10).roundToInt()
    return "${tenths / 10}.${tenths % 10}"
}

/** The Review tab's bulb, unlit: a ring for the glass, two bars for the
 * base, at the tabs' size and stroke. */
@Composable
internal fun BulbIcon(modifier: Modifier = Modifier) {
    val color = LocalContentColor.current
    Canvas(modifier.size(24.dp)) {
        val w = size.width
        val stroke = w * 0.085f
        drawCircle(color, radius = w * 0.22f, center = Offset(w / 2, w * 0.42f), style = Stroke(stroke))
        drawLine(color, Offset(w * 0.38f, w * 0.76f), Offset(w * 0.62f, w * 0.76f), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.42f, w * 0.9f), Offset(w * 0.58f, w * 0.9f), stroke, StrokeCap.Round)
    }
}

/** People in line: three figures, a head and shoulders each, smaller
 * toward the back (the hourglass is taken: in Ongoing it is the
 * opponent's turn). */
@Composable
internal fun QueueIcon(modifier: Modifier = Modifier) {
    val color = LocalContentColor.current
    Canvas(modifier.size(24.dp)) {
        val w = size.width
        val line = Stroke(w * 0.075f, cap = StrokeCap.Round)
        // Front to back: x of the figure's middle, its scale.
        for ((x, s) in listOf(0.75f to 1f, 0.4375f to 0.8f, 0.1875f to 0.6f)) {
            val head = w * 0.108f * s
            val shoulders = w * 0.158f * s
            val ground = w * 0.833f
            drawCircle(color, head, Offset(w * x, ground - shoulders - head * 1.6f - w * 0.02f), style = line)
            // A half circle standing on the ground line.
            drawArc(
                color, 180f, 180f, useCenter = false,
                topLeft = Offset(w * x - shoulders, ground - shoulders),
                size = Size(shoulders * 2, shoulders * 2),
                style = line,
            )
        }
    }
}
