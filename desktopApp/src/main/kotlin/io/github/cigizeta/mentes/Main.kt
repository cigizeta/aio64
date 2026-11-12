package io.github.cigizeta.mentes

import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import java.awt.GraphicsEnvironment

fun main() = application {
    val windowState = rememberWindowState(
        size = initialWindowSize(),
        position = WindowPosition(Alignment.Center),
    )
    Window(onCloseRequest = ::exitApplication, state = windowState, title = "Mentes") {
        App()
    }
}

/**
 * 80% of the screen's usable area (without the taskbar). AWT reports it in
 * scaled units, which match Compose's dp, so the window fits at any Windows
 * display scaling.
 */
private fun initialWindowSize(): DpSize {
    val bounds = GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
    return DpSize((bounds.width * 0.8).dp, (bounds.height * 0.8).dp)
}
