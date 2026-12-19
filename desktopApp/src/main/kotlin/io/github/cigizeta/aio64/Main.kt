package io.github.cigizeta.aio64

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.github.cigizeta.aio64.engine.EngineException
import io.github.cigizeta.aio64.engine.EngineProcess
import io.github.cigizeta.aio64.explain.ChatCompletions
import io.github.cigizeta.aio64.explain.EndpointUrl
import io.github.cigizeta.aio64.games.LocalGames
import io.github.cigizeta.aio64.games.MAX_ACCOUNTS
import io.github.cigizeta.aio64.lichess.Correspondence
import io.github.cigizeta.aio64.lichess.HttpLichessApi
import io.github.cigizeta.aio64.lichess.HttpTokenApi
import io.github.cigizeta.aio64.lichess.LichessToken
import io.github.cigizeta.aio64.lichess.Sent
import io.github.cigizeta.aio64.players.HttpProfiles
import io.github.cigizeta.aio64.lichess.lichessAccount
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import java.awt.EventQueue
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import io.github.cigizeta.aio64.book.ResourceBook
import io.github.cigizeta.aio64.games.ResourceOpenings
import io.github.cigizeta.aio64.games.AccountCheck
import io.github.cigizeta.aio64.settings.CredentialStore
import io.github.cigizeta.aio64.settings.DataDir
import io.github.cigizeta.aio64.settings.EngineOptions
import io.github.cigizeta.aio64.settings.SessionStore
import io.github.cigizeta.aio64.settings.Settings
import io.github.cigizeta.aio64.settings.SettingsStore
import io.github.cigizeta.aio64.ui.AnalysisState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.skia.Data
import org.jetbrains.skia.Surface
import org.jetbrains.skia.svg.SVGDOM
import kotlinx.coroutines.flow.collectLatest
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.io.File
import java.util.concurrent.Executors

fun main() {
    val sessionStore = SessionStore(DataDir.path)
    val saved = sessionStore.load()

    val settingsStore = SettingsStore(DataDir.path)
    val secretStore = CredentialStore()

    // The one Lichess token (for playing correspondence games) lives in the
    // Credential Manager; Settings keeps only its owner. The two are put back
    // in step at startup: an owner without a token is cleared, a token
    // without an owner deleted. Development and installed copies each have
    // their own, as they have their own data folder.
    val tokenStore = CredentialStore(DataDir.credential("LichessToken"))
    var lichessToken: String? = runCatching { tokenStore.load() }.getOrNull()

    // The games service reads the accounts from here, kept in step with the
    // Settings dialog's state below.
    var currentSettings = settingsStore.load().let { loaded ->
        val fixed = LichessToken.consistent(loaded, hasToken = lichessToken != null)
        if (fixed.lichessTokenOwner == null && lichessToken != null) {
            runCatching { tokenStore.delete() }
            lichessToken = null
        }
        if (fixed != loaded) settingsStore.save(fixed)
        fixed
    }

    // Live games come back live only with a token: without one their state
    // cannot be checked, so they are dropped.
    val state = AnalysisState(saved?.restoreTrees(liveAllowed = currentSettings.lichessTokenOwner != null) ?: freshTrees())
    val savedWindow = saved?.window?.takeIf { it.isOnScreen() }

    // The bundled Stockfish: Compose's app resources folder holds it, both
    // under `run` and in the installed app (see fetchStockfish in the build).
    val launcher = EngineProcess.launcher {
        File(System.getProperty("compose.application.resources.dir").orEmpty(), "stockfish.exe")
    }
    // One thread starts engines in order, so quick option changes cannot
    // race: the last options win.
    val engineStarter = Executors.newSingleThreadExecutor { Thread(it, "engine-start").apply { isDaemon = true } }
    fun startEngine(options: EngineOptions) {
        state.engineRestarting()
        state.engineLines = options.lines
        engineStarter.execute {
            try {
                state.attachEngine(launcher.start(options, state::onEngineLines))
            } catch (e: EngineException) {
                state.attachEngine(null, "Engine failed to start: ${e.message}")
            }
        }
    }

    // Aio64 no longer accepts API keys: one saved by an earlier version is
    // deleted from the Credential Manager.
    runCatching { secretStore.delete() }

    // Explain needs an address and a model; no key, ever.
    fun configureExplain(s: Settings) {
        state.explainer = if (s.explainModel.isNotBlank() && EndpointUrl.refusal(s.explainBaseUrl) == null) {
            ChatCompletions(s.explainBaseUrl, s.explainModel)
        } else {
            null
        }
    }
    configureExplain(currentSettings)

    val localGames = LocalGames(accounts = { currentSettings.accounts })
    state.games = localGames
    state.book = ResourceBook.service
    state.openings = ResourceOpenings

    // The engine starts in the background so the window opens at once.
    startEngine(currentSettings.engineOptions())

    // Lichess correspondence games: alive as long as the app, restarted when
    // the token changes. Its state is Compose state, so it runs on the UI
    // thread; its blocking calls go to the IO threads.
    // On the UI thread (AWT's event thread, where Compose desktop draws):
    // Dispatchers.Main would need kotlinx-coroutines-swing, which the app
    // does not include.
    val appScope = CoroutineScope(SupervisorJob() + UiDispatcher)
    state.explainScope = appScope
    val correspondence = Correspondence(
        api = HttpLichessApi(token = { lichessToken }),
        store = localGames,
        owner = { lichessAccount(currentSettings.lichessTokenOwner) },
        scope = appScope,
        io = Dispatchers.IO,
        // A finished game is now in All Games, and its open live tree, if
        // any, becomes an ordinary played game with analysis enabled.
        onFinished = { record ->
            state.liveEnded(record)
            state.gamesChanged()
        },
    )
    correspondence.restart()

    // Playing: the board's confirmed moves, resign and draws go to Lichess;
    // a refused move leaves the board. The game stream's updates reach the
    // board's live tree.
    state.correspondence = correspondence
    state.profiles = HttpProfiles()
    state.lichessOwner = { currentSettings.lichessTokenOwner }
    correspondence.onGameUpdate = state::applyLive
    correspondence.onSync = state::syncChanged
    state.onLiveMove = { live, move ->
        appScope.launch {
            when (val sent = correspondence.move(live.gameId, move.uci)) {
                Sent.Done -> state.moveSent(live.gameId)
                // No message: the connection line shows what is true now.
                Sent.Offline -> state.moveNotSent(live.gameId)
                is Sent.Refused -> state.moveRefused(live.gameId, move, sent.message)
            }
        }
    }
    // Draws and resigning go the same way as a move.
    fun actionResult(gameId: String, sent: Sent) = when (sent) {
        Sent.Done -> state.actionSent(gameId)
        Sent.Offline -> state.actionNotSent(gameId)
        is Sent.Refused -> state.actionRefused(gameId, sent.message)
    }
    state.onResign = { gameId ->
        appScope.launch { actionResult(gameId, correspondence.resign(gameId)) }
    }
    state.onDraw = { gameId, accept ->
        appScope.launch { actionResult(gameId, correspondence.draw(gameId, accept)) }
    }

    application {
        val windowState = rememberWindowState(
            placement = if (savedWindow?.maximized == true) WindowPlacement.Maximized else WindowPlacement.Floating,
            size = savedWindow?.let { DpSize(it.width.dp, it.height.dp) } ?: initialWindowSize(),
            position = savedWindow?.let { WindowPosition(it.x.dp, it.y.dp) } ?: WindowPosition(Alignment.Center),
        )
        var settings by remember { mutableStateOf(currentSettings) }
        val scope = rememberCoroutineScope()

        fun updateSettings(new: Settings) {
            settings = new
            currentSettings = new
            settingsStore.save(new)
        }

        fun snapshot() = state.trees.toSession(windowState.toSaved(), state::realMoves)

        // One game stream at most: the live game on the board, followed from
        // when it is selected until another tree is.
        LaunchedEffect(Unit) {
            snapshotFlow { state.revision; state.tree.live?.gameId }
                .collect { correspondence.watch(it) }
        }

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
                correspondence.stop()
                state.closeEngine()
                exitApplication()
            },
            state = windowState,
            title = "Aio64",
            icon = remember { windowIcon() },
        ) {
            App(state, settings = {
            SettingsScreen(
                settings = settings,
                onEngineOptions = { options ->
                    updateSettings(settings.copy(engine = options))
                    startEngine(options)
                },
                testExplain = { url, model -> ChatCompletions(url, model).testConnection() },
                onExplainChanged = { url, model ->
                    val updated = settings.copy(explainBaseUrl = url, explainModel = model)
                    updateSettings(updated)
                    configureExplain(updated)
                },
                accounts = settings.accounts,
                checkAccount = { AccountCheck().check(it) },
                onAddAccount = { account ->
                    updateSettings(settings.copy(accounts = settings.accounts + account))
                    state.gamesChanged()
                },
                tokenOwner = settings.lichessTokenOwner,
                checkToken = { token -> LichessToken.check(HttpTokenApi(token), token) },
                onTokenAccepted = { token, owner ->
                    val updated = LichessToken.withOwner(settings, owner)
                    if (updated == null) {
                        "The token belongs to $owner, who is not among the accounts, " +
                            "and there are already $MAX_ACCOUNTS: delete one first."
                    } else {
                        tokenStore.save(token)
                        lichessToken = token
                        val added = updated.accounts != settings.accounts
                        updateSettings(updated)
                        if (added) state.gamesChanged()
                        correspondence.restart()
                        null
                    }
                },
                onRemoveToken = {
                    runCatching { tokenStore.delete() }
                    lichessToken = null
                    updateSettings(LichessToken.withoutToken(settings))
                    correspondence.restart()
                },
                onDeleteAccount = { account ->
                    val hadToken = LichessToken.ownedBy(settings, account)
                    if (hadToken) {
                        runCatching { tokenStore.delete() }
                        lichessToken = null
                    }
                    updateSettings(LichessToken.withoutAccount(settings, account))
                    if (hadToken) correspondence.restart()
                    // The account leaves the lists at once (they show only the
                    // accounts in Settings); its rows are removed meanwhile.
                    state.gamesChanged()
                    scope.launch {
                        localGames.delete(account)
                        state.gamesChanged()
                    }
                },
                onBack = { state.settingsOpen = false },
            )
            })
        }
    }
}

/**
 * The window icon: aio64-icon.svg rendered by Skia (Compose's own renderer,
 * as iconGen does for the .ico) into a 256-pixel bitmap, which Windows
 * scales down for the title bar and the taskbar. Replaces the deprecated
 * loadSvgPainter without adding the Compose resources library.
 */
private fun windowIcon(): Painter {
    val svg = Thread.currentThread().contextClassLoader.getResourceAsStream("aio64-icon.svg")!!
        .use { it.readBytes().decodeToString() }
    // The icon is drawn on a 16-unit grid. Its declared size (512) and viewBox
    // are dropped so one SVG unit is one pixel, and the canvas is scaled by
    // hand: Skia's own handling of a declared size with a viewBox is unreliable.
    val root = Regex("""<svg\b[^>]*>""").find(svg)!!
    val plain = root.value
        .replace(Regex("""\s(viewBox|width|height)="[^"]*""""), "")
        .replaceFirst("<svg", """<svg width="16" height="16"""")
    val dom = SVGDOM(Data.makeFromBytes(svg.replaceRange(root.range, plain).encodeToByteArray()))
    dom.setContainerSize(16f, 16f)
    val surface = Surface.makeRasterN32Premul(256, 256)
    surface.canvas.scale(16f, 16f)
    dom.render(surface.canvas)
    return BitmapPainter(surface.makeImageSnapshot().toComposeImageBitmap())
}

/** Runs coroutines on AWT's event thread, the UI thread of Compose desktop. */
private object UiDispatcher : CoroutineDispatcher() {
    override fun dispatch(context: CoroutineContext, block: Runnable) = EventQueue.invokeLater(block)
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
