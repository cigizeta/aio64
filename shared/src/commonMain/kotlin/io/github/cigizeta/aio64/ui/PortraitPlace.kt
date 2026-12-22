package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.serialization.Serializable

/**
 * A list's state that comes back to [saved] once its rows are [ready] (a
 * position set before the rows are there would be lost), then reports
 * every scroll to [onScroll]. Before that, nothing is reported: the empty
 * list's top would overwrite the saved place.
 */
@Composable
internal fun rememberPlacedList(saved: ListScroll, ready: Boolean, onScroll: (ListScroll) -> Unit): LazyListState {
    val list = rememberLazyListState()
    var restored by remember { mutableStateOf(false) }
    val report by rememberUpdatedState(onScroll)
    LaunchedEffect(ready) {
        if (ready && !restored) {
            list.scrollToItem(saved.index, saved.offset)
            restored = true
        }
    }
    LaunchedEffect(list) {
        snapshotFlow { if (restored) ListScroll(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset) else null }
            .collect { if (it != null) report(it) }
    }
    return list
}

/** Portrait's bottom tabs, in their order (developer, 2026-12-22): places
 * only. The Analysis board is reached from More, as a board is from a
 * list: a tab opening a board over the tabs confused (developer). */
@Serializable
enum class HomeTab { Ongoing, Finished, More }

/** Where a list was scrolled to: its first visible row and how far that row
 * is scrolled off the top, in pixels. */
@Serializable
data class ListScroll(val index: Int = 0, val offset: Int = 0)

/**
 * Where the user is in portrait: a bottom tab, and whether the board is
 * shown over it (the analysis board over Finished, the play board over
 * Ongoing). Saved in the session, so rotation and process death come back
 * to the same place, list positions included.
 */
@Serializable
data class PortraitPlace(
    val tab: HomeTab = HomeTab.Finished,
    val board: Boolean = false,
    val finishedScroll: ListScroll = ListScroll(),
    val ongoingScroll: ListScroll = ListScroll(),
)
