package io.github.cigizeta.mentes

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import io.github.cigizeta.mentes.ui.AnalysisScreen
import io.github.cigizeta.mentes.ui.AnalysisState

@Composable
fun App() {
    val state = remember { AnalysisState() }
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            AnalysisScreen(state)
        }
    }
}
