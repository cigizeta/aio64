package io.github.cigizeta.mentes

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import io.github.cigizeta.mentes.settings.FileTokenStore

fun main() = application {
    val tokenStore = FileTokenStore()
    Window(onCloseRequest = ::exitApplication, title = "Mentes") {
        App(tokenStore)
    }
}
