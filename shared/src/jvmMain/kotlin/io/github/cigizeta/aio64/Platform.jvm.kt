package io.github.cigizeta.aio64

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

actual val supportsDrag: Boolean = true

actual val cpuCores: Int = Runtime.getRuntime().availableProcessors()

actual fun defaultEngineOptions(): io.github.cigizeta.aio64.settings.EngineOptions =
    io.github.cigizeta.aio64.settings.EngineOptions.desktopDefaults(cpuCores)

actual fun copyToClipboard(text: String) {
    // AWT's clipboard: Compose's own clipboard API needs a platform-specific
    // clip entry anyway, and this one is not deprecated.
    java.awt.Toolkit.getDefaultToolkit().systemClipboard
        .setContents(java.awt.datatransfer.StringSelection(text), null)
}

@Composable
actual fun VerticalScrollbarFor(state: ScrollState, modifier: Modifier) {
    VerticalScrollbar(rememberScrollbarAdapter(state), modifier)
}

@Composable
actual fun VerticalScrollbarFor(state: LazyListState, modifier: Modifier) {
    VerticalScrollbar(rememberScrollbarAdapter(state), modifier)
}
