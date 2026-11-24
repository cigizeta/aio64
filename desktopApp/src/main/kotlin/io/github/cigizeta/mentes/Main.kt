package io.github.cigizeta.mentes

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.loadSvgPainter
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.github.cigizeta.mentes.engine.EngineException
import io.github.cigizeta.mentes.engine.EngineProcess
import io.github.cigizeta.mentes.explain.ChatCompletions
import io.github.cigizeta.mentes.games.LocalGames
import io.github.cigizeta.mentes.games.MasterDb
import io.github.cigizeta.mentes.games.ResourceOpenings
import io.github.cigizeta.mentes.games.Sync
import io.github.cigizeta.mentes.settings.CredentialStore
import io.github.cigizeta.mentes.settings.SessionStore
import io.github.cigizeta.mentes.settings.Settings
import io.github.cigizeta.mentes.settings.SettingsStore
import io.github.cigizeta.mentes.ui.AnalysisState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import kotlin.concurrent.thread

fun main() {
    val sessionStore = SessionStore()
    val saved = sessionStore.load()
    val state = AnalysisState(saved?.restoreTrees() ?: freshTrees())
    val savedWindow = saved?.window?.takeIf { it.isOnScreen() }

    val settingsStore = SettingsStore()
    val secretStore = CredentialStore()
    val startEngine = { path: String -> EngineProcess.start(path, state::onEngineLines) }

    // Explain needs a base URL and a model; the key may be absent (local servers).
    fun configureExplain(s: Settings) {
        state.explainer = if (s.explainBaseUrl.isNotBlank() && s.explainModel.isNotBlank()) {
            ChatCompletions(s.explainBaseUrl, s.explainModel, secretStore.load())
        } else {
            null
        }
    }
    configureExplain(settingsStore.load())

    // The games service reads the accounts from here, kept in step with the
    // Settings dialog's state below.
    var currentSettings = settingsStore.load()
    val localGames = LocalGames(accounts = { currentSettings.accounts })
    state.games = localGames
    state.master = MasterDb()
    state.openings = ResourceOpenings

    // The engine starts in the background so the window opens at once.
    settingsStore.load().enginePath?.let { path ->
        thread(isDaemon = true, name = "engine-start") {
            try {
                state.attachEngine(startEngine(path))
            } catch (e: EngineException) {
                state.attachEngine(null, "Engine failed to start: ${e.message} Check it in Settings (⚙).")
            }
        }
    }

    application {
        val windowState = rememberWindowState(
            placement = if (savedWindow?.maximized == true) WindowPlacement.Maximized else WindowPlacement.Floating,
            size = savedWindow?.let { DpSize(it.width.dp, it.height.dp) } ?: initialWindowSize(),
            position = savedWindow?.let { WindowPosition(it.x.dp, it.y.dp) } ?: WindowPosition(Alignment.Center),
        )
        var settings by remember { mutableStateOf(currentSettings) }

        fun updateSettings(new: Settings) {
            settings = new
            currentSettings = new
            settingsStore.save(new)
        }

        fun snapshot() = Session(state.trees.toSaved(), state.trees.currentIndex, windowState.toSaved())

        // Saved one second after the last change (trees or window), and on exit.
        LaunchedEffect(Unit) {
            snapshotFlow { Triple(state.revision, windowState.position, windowState.size) to windowState.placement }
                .collectLatest {
                    delay(1000)
                    sessionStore.save(snapshot())
                }
        }

        Window(
            onCloseRequest = {
                sessionStore.save(snapshot())
                state.closeEngine()
                exitApplication()
            },
            state = windowState,
            title = "Mentes",
            icon = remember {
                Thread.currentThread().contextClassLoader.getResourceAsStream("aio64-icon-light-theme-512.svg")!!
                    .use { loadSvgPainter(it, Density(1f)) }
            },
        ) {
            App(state, settings = {
            SettingsScreen(
                settings = settings,
                hasKey = secretStore.load() != null,
                startEngine = startEngine,
                testExplain = { url, model, typedKey ->
                    ChatCompletions(url, model, typedKey ?: secretStore.load()).testConnection()
                },
                onEngineChosen = { path, engine ->
                    updateSettings(settings.copy(enginePath = path))
                    state.attachEngine(engine)
                },
                onExplainChanged = { url, model, newKey ->
                    newKey?.let { secretStore.save(it) }
                    val updated = settings.copy(explainBaseUrl = url, explainModel = model)
                    updateSettings(updated)
                    configureExplain(updated)
                },
                accounts = settings.accounts,
                checkAccount = Sync::checkAccount,
                onAddAccount = { account ->
                    updateSettings(settings.copy(accounts = settings.accounts + account))
                    state.gamesChanged()
                },
                onDeleteAccount = { account ->
                    updateSettings(settings.copy(accounts = settings.accounts - account))
                    localGames.delete(account)
                    state.gamesChanged()
                },
                onBack = { state.settingsOpen = false },
            )
            })
        }
    }
}

/** The floating bounds; when maximized, the last known ones are kept. */
private fun WindowState.toSaved(): SavedWindow? {
    val pos = position as? WindowPosition.Absolute ?: return null
    return SavedWindow(
        pos.x.value, pos.y.value, size.width.value, size.height.value,
        maximized = placement == WindowPlacement.Maximized,
    )
}

/** False when the saved window would land off every screen (e.g. a
 * monitor since removed). AWT bounds are in scaled units, like dp. */
private fun SavedWindow.isOnScreen(): Boolean {
    val window = Rectangle(x.toInt(), y.toInt(), width.toInt(), height.toInt())
    return GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.any {
        val screen = it.defaultConfiguration.bounds
        val overlap = screen.intersection(window)
        !overlap.isEmpty && overlap.width >= 100 && overlap.height >= 100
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
