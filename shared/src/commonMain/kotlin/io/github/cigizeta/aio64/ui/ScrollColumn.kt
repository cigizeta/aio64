package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.github.cigizeta.aio64.VerticalScrollbarFor

/** A column that scrolls, with a scroll bar on its right edge where the
 * platform shows one (Windows; Android hides them, so nothing is drawn
 * there). [modifier] sizes it; [inner] pads the content. */
@Composable
fun ScrollColumn(
    modifier: Modifier = Modifier,
    inner: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    Box(modifier) {
        Column(Modifier.verticalScroll(scroll).then(inner), verticalArrangement = verticalArrangement, content = content)
        // Sized by the column, never sizing it: a bare fillMaxHeight made the
        // box (and a dialog around it) as tall as the window on Windows.
        Box(Modifier.matchParentSize()) {
            VerticalScrollbarFor(scroll, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        }
    }
}
