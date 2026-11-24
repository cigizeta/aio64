package io.github.cigizeta.aio64

/** Drag-and-drop move input: on desktop only; the phone is tap only. */
expect val supportsDrag: Boolean

/** The CPU cores available, the upper bound of the engine's threads. */
expect val cpuCores: Int

/** The engine options used until the user changes them: per platform,
 * lower on the phone for heat and battery. */
expect fun defaultEngineOptions(): io.github.cigizeta.aio64.settings.EngineOptions

/** Puts [text] on the system clipboard. */
expect fun copyToClipboard(text: String)

/** A vertical scroll bar for [state] (desktop only in Compose). */
@androidx.compose.runtime.Composable
expect fun VerticalScrollbarFor(state: androidx.compose.foundation.ScrollState, modifier: androidx.compose.ui.Modifier)

/** A vertical scroll bar for a lazy list. */
@androidx.compose.runtime.Composable
expect fun VerticalScrollbarFor(
    state: androidx.compose.foundation.lazy.LazyListState,
    modifier: androidx.compose.ui.Modifier,
)
