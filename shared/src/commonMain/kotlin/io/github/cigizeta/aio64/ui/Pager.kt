package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Rows on a page, in every list shown in pages. Pages count from 0 in the
 * code, from 1 on screen. */
internal const val PAGE = 20

/** The page numbers shown, around the current one. */
private const val PAGE_NUMBERS = 3

/** How many pages [rows] rows take; an empty list has one. */
internal fun pageCount(rows: Int): Int = maxOf((rows + PAGE - 1) / PAGE, 1)

/** The [rows] of [page], with the pager both above and below them, as on a
 * forum; without it when there is only one page. */
internal fun LazyListScope.paged(page: Int, pages: Int, onPage: (Int) -> Unit, rows: LazyListScope.() -> Unit) {
    fun pager() {
        if (pages > 1) item { Pager(page, pages, onPage) }
    }
    pager()
    rows()
    pager()
}

/**
 * The pages to show, from 0: [PAGE_NUMBERS] around [page], nothing else
 * (no first or last page, no dots: developer), so "< 1 2 3 >", then
 * "< 2 3 4 >". All of them when fewer.
 */
internal fun pagerSlots(page: Int, pages: Int): List<Int> {
    if (pages <= PAGE_NUMBERS) return (0 until pages).toList()
    val start = (page - PAGE_NUMBERS / 2).coerceIn(0, pages - PAGE_NUMBERS)
    return (start until start + PAGE_NUMBERS).toList()
}

/** Previous, the page numbers ([pagerSlots]), Next, each in a box as on a
 * forum's pager; the current page filled. */
@Composable
private fun Pager(page: Int, pages: Int, onPage: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The arrows are the bottom bar's own, as large: |< to page 1 (no
        // >|: the oldest games are rarely wanted, developer), < and >.
        PageBox(enabled = page > 0, current = false, onClick = { onPage(0) }) { ArrowIcon(forward = false, toEnd = true) }
        PageBox(enabled = page > 0, current = false, onClick = { onPage(page - 1) }) { ArrowIcon(forward = false, toEnd = false) }
        // Up to page 99, three numbers; past it (2,000 rows, hardly ever),
        // the current page alone, in a box as wide as its digits.
        val slots = pagerSlots(page, pages)
        val wide = slots.any { it + 1 >= 100 }
        for (p in if (wide) listOf(page) else slots) {
            PageBox(enabled = true, current = p == page, onClick = { onPage(p) }, fit = wide) {
                Text(
                    "${p + 1}",
                    fontWeight = if (p == page) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        PageBox(enabled = page < pages - 1, current = false, onClick = { onPage(page + 1) }) { ArrowIcon(forward = true, toEnd = false) }
    }
}

/**
 * One box of the pager, all the same size: wide enough for a two-digit
 * page, so the row neither grows nor moves as the numbers do; six boxes,
 * their gaps and the list's margins take 352 dp, within a common phone's
 * 360 dp or more. [fit]: as wide as its digits instead (the lone page past
 * 99). Outlined, filled when [current]; dimmed when not [enabled] (an arrow
 * at an end), keeping its place.
 */
@Composable
private fun PageBox(enabled: Boolean, current: Boolean, onClick: () -> Unit, fit: Boolean = false, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(6.dp)
    val color = when {
        current -> colors.onPrimary
        enabled -> colors.primary
        else -> colors.outlineVariant
    }
    Box(
        Modifier
            // Wider than tall: a rectangle (a square looked too tall).
            .then(
                if (fit) Modifier.height(34.dp).widthIn(min = PAGE_BOX_WIDTH)
                else Modifier.size(PAGE_BOX_WIDTH, 34.dp),
            )
            .then(if (current) Modifier.background(colors.primary, shape) else Modifier)
            .border(1.dp, if (enabled || current) colors.primary else colors.outlineVariant, shape)
            .then(if (enabled && !current) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides color) {
            // A margin around the digits of a box as wide as they are.
            Box(if (fit) Modifier.padding(horizontal = 12.dp) else Modifier) { content() }
        }
    }
}

/** Fits "99" in the body font with a margin, and the arrows. */
private val PAGE_BOX_WIDTH = 48.dp
