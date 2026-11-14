package io.github.cigizeta.mentes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.cigizeta.mentes.games.GameLine
import io.github.cigizeta.mentes.games.Outcome

private val WON = Color(0xFF43A047)
private val LOST = Color(0xFFE53935)
private val DRAWN = Color(0xFF9E9E9E)

/**
 * One game in any list, the same columns at the same widths: your result
 * as a colored square (only on your games; the column keeps its width
 * otherwise), date, White and Black with ratings (your name in bold), the
 * neutral result, and where the game was played.
 */
@Composable
fun GameLineRow(line: GameLine, modifier: Modifier) {
    val small = MaterialTheme.typography.bodySmall
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(20.dp)) {
            // A draw is hollow, so it differs from a win or loss by shape
            // too, not by color alone.
            line.mine?.let { outcome ->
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
        Text(line.date, Modifier.width(92.dp), style = small, color = muted)
        Player(line.white, line.whiteElo, line.whiteIsYou, Modifier.weight(1f))
        Player(line.black, line.blackElo, line.blackIsYou, Modifier.weight(1f))
        Text(
            when (line.result) { "1/2-1/2" -> "½-½"; else -> line.result },
            Modifier.width(48.dp),
            textAlign = TextAlign.Center,
        )
        Text(
            line.where,
            Modifier.width(160.dp).padding(start = 8.dp),
            style = small,
            color = muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Player(name: String, elo: Int?, you: Boolean, modifier: Modifier) {
    Text(
        name + (elo?.let { " ($it)" } ?: ""),
        modifier.padding(end = 8.dp),
        fontWeight = if (you) FontWeight.Bold else null,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
