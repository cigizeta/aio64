package io.github.cigizeta.aio64

import androidx.compose.foundation.layout.BoxWithConstraints
import io.github.cigizeta.aio64.ui.LandscapeScreen
import io.github.cigizeta.aio64.ui.PortraitScreen
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import io.github.cigizeta.aio64.ui.AboutScreen
import io.github.cigizeta.aio64.ui.AnalysisState
import io.github.cigizeta.aio64.ui.ExplorerReader
import io.github.cigizeta.aio64.ui.NotesScreen
import io.github.cigizeta.aio64.ui.SeeksScreen
import io.github.cigizeta.aio64.ui.TvScreen

/**
 * The window's content: the analysis screen, or [settings] in its place
 * while Settings is open (it has its own Back). Settings is given by the
 * desktop or Android app, which owns the stores.
 */
@Composable
fun App(state: AnalysisState, settings: @Composable () -> Unit) {
    // Here, above every screen: it reads whichever is shown.
    ExplorerReader(state)
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            // Android draws apps edge to edge, under the status and
            // navigation bars: the content keeps clear of them, while the
            // surface's color fills behind. No insets on the desktop.
            // Keeps the portrait screen's open tab while Settings replaces it.
            val saved = rememberSaveableStateHolder()
            BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding().displayCutoutPadding()) {
                when {
                    // Its text fields stay above the keyboard.
                    state.settingsOpen -> Box(Modifier.fillMaxSize().imePadding()) { settings() }
                    state.aboutOpen -> AboutScreen(onBack = { state.aboutOpen = false })
                    state.seeksOpen -> SeeksScreen(state, onBack = { state.seeksOpen = false })
                    state.tvOpen -> TvScreen(state, onBack = { state.tvOpen = false })
                    state.notesOpen -> NotesScreen(state, onBack = { state.notesOpen = false })
                    // It sees to the keyboard itself.
                    portraitLayouts && maxHeight > maxWidth -> saved.SaveableStateProvider("portrait") { PortraitScreen(state) }
                    // The same key: rotating keeps the tab and the lists.
                    // Every window not taller than wide, the desktop's too.
                    else -> saved.SaveableStateProvider("portrait") { LandscapeScreen(state) }
                }
            }
        }
    }
}
