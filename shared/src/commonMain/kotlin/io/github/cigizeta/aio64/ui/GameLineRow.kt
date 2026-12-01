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
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.games.GameLine
import io.github.cigizeta.aio64.games.Outcome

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
 */
@Composable
fun GameLineRow(
    line: GameLine,
    modifier: Modifier,
    /** Drawn in the result square's place (an ongoing game has no result:
     * Ongoing puts its "your turn" marker there). */
    marker: (@Composable () -> Unit)? = null,
) {
    val small = MaterialTheme.typography.bodySmall
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier) {
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(24.dp)) {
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
                    player(line.white, line.whiteElo, line.whiteIsYou)
                    append("  -  ")
                    player(line.black, line.blackElo, line.blackIsYou)
                },
                Modifier.weight(1f).padding(end = 8.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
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

private fun androidx.compose.ui.text.AnnotatedString.Builder.player(name: String, elo: Int?, you: Boolean) {
    val text = name + (elo?.let { " ($it)" } ?: "")
    if (you) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(text) } else append(text)
}
