package io.github.cigizeta.aio64

import androidx.compose.foundation.layout.BoxWithConstraints
import io.github.cigizeta.aio64.ui.PortraitScreen
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.cigizeta.aio64.ui.AnalysisScreen
import io.github.cigizeta.aio64.ui.AnalysisState

/**
 * The window's content: the analysis screen, or [settings] in its place
 * while Settings is open (it has its own Back). Settings is given by the
 * desktop app, which owns the file picker and the stores.
 */
@Composable
fun App(state: AnalysisState, settings: @Composable () -> Unit) {
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            // Android draws apps edge to edge, under the status and
            // navigation bars: the content keeps clear of them, while the
            // surface's color fills behind. No insets on the desktop.
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
                when {
                    state.settingsOpen -> settings()
                    portraitLayouts && maxHeight > maxWidth -> PortraitScreen(state)
                    else -> AnalysisScreen(state)
                }
            }
        }
    }
}
