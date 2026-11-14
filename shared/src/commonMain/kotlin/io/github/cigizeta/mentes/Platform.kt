package io.github.cigizeta.mentes

/** Drag-and-drop move input: on desktop only; the phone is tap only. */
expect val supportsDrag: Boolean

/** A vertical scroll bar for [state] (desktop only in Compose). */
@androidx.compose.runtime.Composable
expect fun VerticalScrollbarFor(state: androidx.compose.foundation.ScrollState, modifier: androidx.compose.ui.Modifier)

/** A vertical scroll bar for a lazy list. */
@androidx.compose.runtime.Composable
expect fun VerticalScrollbarFor(
    state: androidx.compose.foundation.lazy.LazyListState,
    modifier: androidx.compose.ui.Modifier,
)
