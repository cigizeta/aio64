package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.text.withLink
import androidx.compose.foundation.clickable
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.games.GameLine
import io.github.cigizeta.aio64.games.Outcome
import io.github.cigizeta.aio64.settings.Site

private val WON = Color(0xFF43A047)
private val LOST = Color(0xFFE53935)
private val DRAWN = Color(0xFF9E9E9E)

/**
 * One game in any list, on three lines, with a thin rule below. Line 1,
 * smaller and muted: the date and where the game was played, after your
 * result as a colored square (only on your games; the space stays
 * otherwise). Lines 2 and 3: White, then Black, with ratings (your name in
 * bold; on TV, the watched accounts'), always one each: the rows all alike,
 * the names lined up (developer). No result text: every listed game is yours, and the square
 * already says how it went.
 *
 * A tap anywhere on the row opens the game ([onOpen]); names included
 * (players' profiles were dropped, developer, 2026-12-21).
 */
@Composable
fun GameLineRow(
    line: GameLine,
    modifier: Modifier,
    /** Drawn in the result square's place (an ongoing game has no result:
     * Ongoing puts its turn marker there). */
    marker: (@Composable () -> Unit)? = null,
    onOpen: (() -> Unit)? = null,
    /** Drawn right of the two player lines, centered on them (Finished
     * games: the review's state). */
    trailing: (@Composable () -> Unit)? = null,
    /** With [trailing]: a checkmark right of it, for a game marked as
     * studied; its room stays blank otherwise. */
    studied: Boolean = false,
) {
    val small = MaterialTheme.typography.bodySmall
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val tappable = if (onOpen != null) Modifier.clickable(onClick = onOpen).pointerHoverIcon(PointerIcon.Hand) else Modifier
    Column(modifier.then(tappable)) {
        // Line 1: the square and what is about the game (date, site, speed;
        // an ongoing game's turn and time left).
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(24.dp), contentAlignment = Alignment.CenterStart) {
                marker?.invoke()
                // A draw is hollow, so it differs from a win or loss by shape
                // too, not by color alone.
                if (marker == null) line.mine?.let { outcome ->
                    val shape = RoundedCornerShape(2.dp)
                    val square = Modifier.size(12.dp).clip(shape)
                    Box(
                        when (outcome) {
                            Outcome.Won -> square.background(WON)
                            Outcome.Lost -> square.background(LOST)
                            Outcome.Drawn -> square.border(2.dp, DRAWN, shape)
                        },
                    )
                }
            }
            Text(
                listOf(line.date, line.where).filter { it.isNotEmpty() }.joinToString(" · "),
                Modifier.weight(1f).padding(end = 8.dp),
                style = small,
                color = muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // Lines 2 and 3: White above, Black below, as on a board diagram; no
        // dash, the place says the color. Aligned past the square's column.
        val names = Modifier.padding(start = 24.dp, end = 8.dp)
        Row(Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            // With a trailing mark: names in a column at most NAMES_MAX wide,
            // the mark right after it, so on a wide window the marks line up
            // near the names, not at the far edge (developer); narrower
            // screens shrink the column and the mark stays at the edge.
            Column(if (trailing == null) Modifier.weight(1f) else Modifier.weight(1f, fill = false).width(NAMES_MAX)) {
                Text(buildAnnotatedString { player(line.whiteTitle, line.white, line.whiteElo, line.whiteIsYou) }, names, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(buildAnnotatedString { player(line.blackTitle, line.black, line.blackElo, line.blackIsYou) }, names, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            // A fixed box, so a bulb and the accuracies start at the same x.
            if (trailing != null) {
                Box(Modifier.width(TRAILING_WIDTH), contentAlignment = Alignment.Center) { trailing() }
                Box(Modifier.width(STUDIED_WIDTH), contentAlignment = Alignment.Center) {
                    if (studied) CheckIcon(Modifier.semantics { contentDescription = "Studied" })
                }
            }
        }
        HorizontalDivider(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

private val NAMES_MAX = 320.dp
private val TRAILING_WIDTH = 64.dp
private val STUDIED_WIDTH = 24.dp

/** One player: the title in its color, as above a board's moves; the name
 * and the rating, bold for a monitored account or, on TV, a watched one. */
private fun androidx.compose.ui.text.AnnotatedString.Builder.player(title: String?, name: String, elo: Int?, you: Boolean) {
    append(titledName(title, ""))
    val style = if (you) SpanStyle(fontWeight = FontWeight.Bold) else SpanStyle()
    // A non-breaking space: a long line wraps between the players, never
    // between a name and its rating.
    withStyle(style) { append(name + (elo?.let { "\u00A0($it)" } ?: "")) }
}
