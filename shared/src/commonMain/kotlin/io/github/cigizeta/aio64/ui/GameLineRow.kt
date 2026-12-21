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
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.isSpecified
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
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.games.GameLine
import io.github.cigizeta.aio64.games.Outcome
import io.github.cigizeta.aio64.settings.Site

private val WON = Color(0xFF43A047)
private val LOST = Color(0xFFE53935)
private val DRAWN = Color(0xFF9E9E9E)

/**
 * One game in any list, on two lines, with a thin rule below. Left, your
 * result as a colored square (only on your games; the space stays
 * otherwise). Line 1, the game: White and Black with ratings (your name in
 * bold). Line 2, smaller and muted: the date and where the game was
 * played. One line had no room for long names, ratings and the site
 * together. No result text: every listed game is yours, and the square
 * already says how it went.
 *
 * A tap anywhere on the row opens the game ([onOpen]), except on a
 * player's name, yours included, which opens that player's profile
 * ([onPlayer], on the game's site). Names show only a hand cursor on
 * hover: no underline, no color change.
 */
@Composable
fun GameLineRow(
    line: GameLine,
    modifier: Modifier,
    /** Drawn in the result square's place (an ongoing game has no result:
     * Ongoing puts its "your turn" marker there). */
    marker: (@Composable () -> Unit)? = null,
    onOpen: (() -> Unit)? = null,
    onPlayer: ((Site, String) -> Unit)? = null,
) {
    val small = MaterialTheme.typography.bodySmall
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val text = LocalContentColor.current
    val site = line.site
    val open: ((String) -> Unit)? = if (onPlayer != null && site != null) { name -> onPlayer(site, name) } else null
    val tappable = if (onOpen != null) Modifier.clickable(onClick = onOpen).pointerHoverIcon(PointerIcon.Hand) else Modifier
    Column(modifier.then(tappable)) {
        // Top-aligned: when the names wrap, the square stays beside the first
        // line, centered on it (a box one text line tall).
        val lineHeight = LocalTextStyle.current.lineHeight.takeIf { it.isSpecified } ?: MaterialTheme.typography.bodyLarge.lineHeight
        val firstLine = with(LocalDensity.current) { lineHeight.toDp() }
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.width(24.dp).height(firstLine), contentAlignment = Alignment.CenterStart) {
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
                buildAnnotatedString {
                    player(line.white, line.whiteElo, line.whiteIsYou, open, text)
                    // The dash stays at the end of White's line on a wrap.
                    append("\u00A0\u00A0-  ")
                    player(line.black, line.blackElo, line.blackIsYou, open, text)
                },
                // Wraps instead of cutting: a long pair of names takes a
                // second line rather than ending in "...".
                Modifier.weight(1f).padding(end = 8.dp),
            )
        }
        // Line 2, aligned under the names, past the square's column.
        Text(
            listOf(line.date, line.where).filter { it.isNotEmpty() }.joinToString(" · "),
            Modifier.padding(start = 24.dp, bottom = 6.dp),
            style = small,
            color = muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        HorizontalDivider(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** One player: the name and the rating, together a link to the profile
 * when [open] is given (with no style of its own). */
private fun androidx.compose.ui.text.AnnotatedString.Builder.player(
    name: String,
    elo: Int?,
    you: Boolean,
    open: ((String) -> Unit)?,
    color: Color,
) {
    val style = if (you) SpanStyle(fontWeight = FontWeight.Bold) else SpanStyle()
    // The rating belongs to the name: one link for both.
    // A non-breaking space: a long line wraps between the players, never
    // between a name and its rating.
    val shown = name + (elo?.let { "\u00A0($it)" } ?: "")
    withStyle(style) {
        if (open != null) {
            // Explicit plain styles: the default link style is blue and
            // underlined; a name looks like any text (the hand cursor is the
            // only hint), in every state.
            val plain = SpanStyle(color = color, textDecoration = TextDecoration.None)
            val styles = TextLinkStyles(style = plain, focusedStyle = plain, hoveredStyle = plain, pressedStyle = plain)
            withLink(LinkAnnotation.Clickable(name, styles) { open(name) }) { append(shown) }
        } else {
            append(shown)
        }
    }
}
