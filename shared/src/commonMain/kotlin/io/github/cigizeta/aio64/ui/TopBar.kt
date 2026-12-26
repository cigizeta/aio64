package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

internal val TOP_BAR = 48.dp

/** A symbol's size in the top bar, that of the bottom tabs. */
internal val TOP_BAR_ICON = 24.dp

/**
 * Every screen's top bar, tinted so that it reads as a bar: the symbol of
 * the screen, or of the place it was opened from, its [title] ending in "…"
 * when too long, and right after it [badge] (Ongoing's games on your turn)
 * or, for a finished game marked as [studied], a checkmark: it only tells, ☰
 * changes it. At the far right the back arrow, when there is somewhere to
 * go back to ([onBack]): so the titles start at one place on every screen,
 * and the arrow is not beside the symbol (developer, 2026-12-25). Before the
 * arrow, the screen's [action], if it has one (a note's Save).
 */
@Composable
internal fun TopBar(
    title: String,
    icon: @Composable () -> Unit,
    badge: Int = 0,
    studied: Boolean = false,
    action: (@Composable () -> Unit)? = null,
    onBack: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(TOP_BAR)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            icon()
            Spacer(Modifier.width(10.dp))
            Text(
                title,
                Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                softWrap = false,
            )
            if (badge > 0) CircledCount(badge, Modifier.padding(start = 8.dp))
            if (studied) CheckIcon(Modifier.padding(start = 8.dp).semantics { contentDescription = "Studied" })
            Spacer(Modifier.width(8.dp))
        }
        action?.invoke()
        if (onBack != null) {
            TextButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = "Back" }) { BackIcon() }
        }
    }
}
