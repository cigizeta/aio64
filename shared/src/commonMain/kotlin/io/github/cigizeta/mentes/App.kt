package io.github.cigizeta.mentes

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.cigizeta.mentes.ui.AnalysisScreen
import io.github.cigizeta.mentes.ui.AnalysisState

/**
 * The window's content: the analysis screen, or [settings] in its place
 * while Settings is open (it has its own Back). Settings is given by the
 * desktop app, which owns the file picker and the stores.
 */
@Composable
fun App(state: AnalysisState, settings: @Composable () -> Unit) {
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            if (state.settingsOpen) settings() else AnalysisScreen(state)
        }
    }
}
