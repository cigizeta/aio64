package io.github.cigizeta.aio64

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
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
import io.github.cigizeta.aio64.book.ResourceBook
import io.github.cigizeta.aio64.engine.EngineException
import io.github.cigizeta.aio64.engine.EngineProcess
import io.github.cigizeta.aio64.engine.ReviewProcess
import io.github.cigizeta.aio64.games.AccountCheck
import io.github.cigizeta.aio64.games.GamesDb
import io.github.cigizeta.aio64.games.LocalGames
import io.github.cigizeta.aio64.games.MAX_ACCOUNTS
import io.github.cigizeta.aio64.games.ResourceOpenings
import io.github.cigizeta.aio64.lichess.Correspondence
import io.github.cigizeta.aio64.lichess.HttpLichessApi
import io.github.cigizeta.aio64.lichess.HttpTokenApi
import io.github.cigizeta.aio64.lichess.LichessException
import io.github.cigizeta.aio64.lichess.LichessOAuth
import io.github.cigizeta.aio64.lichess.LichessToken
import io.github.cigizeta.aio64.lichess.lichessAccount
import io.github.cigizeta.aio64.notes.NoteStore
import io.github.cigizeta.aio64.settings.CredentialStore
import io.github.cigizeta.aio64.settings.DataDir
import io.github.cigizeta.aio64.settings.EngineOptions
import io.github.cigizeta.aio64.settings.SessionStore
import io.github.cigizeta.aio64.settings.Settings
import io.github.cigizeta.aio64.settings.SettingsStore
import io.github.cigizeta.aio64.ui.AnalysisState
import io.github.cigizeta.aio64.ui.NotesState
import io.github.cigizeta.aio64.ui.PortraitSettings
import io.github.cigizeta.aio64.ui.PortraitTab
import io.github.cigizeta.aio64.ui.SettingsSection
import io.github.cigizeta.aio64.toast.SCHEME
import io.github.cigizeta.aio64.toast.registerScheme
import io.github.cigizeta.aio64.toast.unregisterAll
import io.github.cigizeta.aio64.wikibook.StoredWikibook
import io.github.cigizeta.aio64.wikibook.WikiReader
import io.github.cigizeta.aio64.wikibook.WikiStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Data
import org.jetbrains.skia.Surface
import org.jetbrains.skia.svg.SVGDOM
import java.awt.Desktop
import java.awt.Dimension
import java.awt.EventQueue
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.net.URI
import java.util.concurrent.Executors
import kotlin.coroutines.CoroutineContext
import kotlin.system.exitProcess

/**
 * The desktop app: the tablet held sideways, so that what is seen on Windows
 * is how a tablet works (the landscape layout, one board of each kind, the
 * same Settings screen). Wired as Android's MainActivity, with the desktop's
 * own stores: the data folder, and the Credential Manager for the token.
 */
fun main(args: Array<String>) {
    // A dev aid (the sampleToast task): one toast, to see how it looks.
    if (args.firstOrNull() == "--sample-toast") {
        registerToasts()
        io.github.cigizeta.aio64.toast.showToast("sample", "Bob (1900)", "Played Ng1-f3. Your turn.", "https://lichess.org")
        return
    }

    when (args.firstOrNull()) {
        // The scheduled task's run, with no window.
        "--check" -> return check()
        // Run by the MSI when Aio64 is removed: the task and the registry
        // keys go; the data folder stays.
        "--uninstall" -> {
            ScheduledTask.delete()?.let(System.err::println)
            runCatching { unregisterAll() }
            return
        }
    }

    // A toast's click starts Aio64 with its link: the game to open.
    val clicked = args.firstOrNull()?.let(::clickedGame)

    // One window per data folder: a second start hands its game to the
    // first (or just raises it) and ends.
    val instance = Instance.acquire(DataDir.path.toFile(), first = clicked?.message ?: Instance.RAISE) ?: return
    registerToasts()
    // The packaged exe (dev or release) owns the link a toast opens; under
    // `run` there is none, and the link stays the packaged dev exe's.
    exe?.let { path -> runCatching { registerScheme(path) }.onFailure { it.printStackTrace() } }
    // The background check, every 15 minutes with Aio64 closed: created (or
    // pointed at a moved exe) at every start of the packaged exe.
    exe?.let { path -> Thread({ ScheduledTask.ensure(path)?.let(System.err::println) }, "task").apply { isDaemon = true }.start() }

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

    // The services read the settings from here, kept in step with the
    // Settings screen's state below.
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

    // Back where the user left: the tab, the board or the list, and the
    // list positions; one board of each kind, as on Android.
    if (saved != null) state.restorePlace(saved.portraitPlace())
    // A start opens on Ongoing (developer, 2026-12-23); the list positions
    // above stay. Minimizing keeps the process, so where the user was. A
    // clicked toast's game opens later, over it.
    state.showOngoing()
    state.useOneBoard()
    // The account first: setting it goes to page 1.
    state.filterFinished(saved?.finishedAccount)
    state.finishedPage = saved?.finishedPage ?: 0
    state.analysisTab = PortraitTab.entries.firstOrNull { it.name == saved?.analysisTab } ?: PortraitTab.Moves
    state.aiApp = currentSettings.aiApp
    // An ended game stays on the playing board until its game over dialog
    // is closed, then goes to analysis.
    state.keepEndedOnPlayingBoard = true

    // The bundled Stockfish: Compose's app resources folder holds it, both
    // under `run` and in the installed app (see fetchStockfish in the build).
    val stockfish = {
        java.io.File(System.getProperty("compose.application.resources.dir").orEmpty(), "stockfish.exe")
    }
    val launcher = EngineProcess.launcher(stockfish)
    // Game review runs its own Stockfish, the same executable.
    state.reviewLauncher = ReviewProcess.launcher(stockfish)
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

    val localGames = LocalGames(accounts = { currentSettings.accounts }, DataDir.path.resolve(GamesDb.FILE_NAME))
    state.games = localGames
    state.book = { ResourceBook.book }
    state.openings = ResourceOpenings
    state.wikibook = WikiReader(StoredWikibook(WikiStore(DataDir.path.resolve("wikibook").toFile())))
    // One note per game, as on Android.
    state.notes = NotesState(NoteStore(DataDir.path.resolve("game-notes").toFile()))

    // The engine starts in the background so the window opens at once.
    startEngine(currentSettings.engineOptions())
    // A game review closes it (one Stockfish at a time) and asks for it back.
    state.restartEngine = { startEngine(currentSettings.engineOptions()) }

    // Lichess correspondence games: alive as long as the app, restarted when
    // the token changes. Its state is Compose state, so it runs on the UI
    // thread; its blocking calls go to the IO threads.
    // On the UI thread (AWT's event thread, where Compose desktop draws):
    // Dispatchers.Main would need kotlinx-coroutines-swing, which the app
    // does not include.
    val appScope = CoroutineScope(SupervisorJob() + UiDispatcher)
    // Toasts for the opponent's moves and endings, as the phone's
    // notifications; a click opens the game in Aio64, through the link the
    // packaged exe registered (developer, 2026-12-22).
    val notifier = DesktopNotifier { gameId, ended -> ClickedGame(gameId, ended).link }
    // The live game on the board of a window in sight: seen, not notified.
    fun onBoard(gameId: String) = !windowMinimized && state.boardShown && state.tree.live?.gameId == gameId
    val correspondence = Correspondence(
        api = HttpLichessApi(token = { lichessToken }),
        store = localGames,
        owner = { lichessAccount(currentSettings.lichessTokenOwner) },
        scope = appScope,
        io = Dispatchers.IO,
        // A finished game goes to the finished games, and stays ended on the
        // playing board if it is there.
        onFinished = { record ->
            state.liveEnded(record)
            state.gamesChanged()
        },
        notifier = notifier,
        onBoard = ::onBoard,
    )
    correspondence.restart()

    // Playing: the board's confirmed moves, resign and draws go to Lichess;
    // a refused move leaves the board. The game stream's updates reach the
    // board's live tree.
    state.correspondence = correspondence
    state.lichessOwner = { currentSettings.lichessTokenOwner }
    correspondence.onGameUpdate = state::applyLive
    correspondence.onSync = state::syncChanged
    // Each send's serial goes back with its reply, so that a late reply to
    // a send that timed out cannot end a later one's dialog.
    state.onLiveMove = { live, move ->
        val serial = state.sendSerial
        appScope.launch { state.sendResult(serial, correspondence.move(live.gameId, move.uci)) }
    }
    state.onResign = { gameId ->
        val serial = state.sendSerial
        appScope.launch { state.sendResult(serial, correspondence.resign(gameId)) }
    }
    state.onDraw = { gameId, accept ->
        val serial = state.sendSerial
        appScope.launch { state.sendResult(serial, correspondence.draw(gameId, accept)) }
    }

    val oauth = LichessOAuth()

    /**
     * A toast's game, on the board: the live game (as a tap in the Ongoing
     * list), or the finished one for an ending; as on the phone. Read from
     * the games database, where the read that notified stored it.
     */
    fun openGame(game: ClickedGame) {
        val owner = currentSettings.lichessTokenOwner ?: return
        val account = lichessAccount(owner) ?: return
        state.settingsOpen = false
        state.aboutOpen = false
        appScope.launch {
            if (game.ended) {
                val record = withContext(Dispatchers.IO) { localGames.game(account, game.gameId) }
                if (record == null) state.notice = "This game is no longer stored." else state.openPlayed(record)
            } else {
                val live = correspondence.games.firstOrNull { it.gameId == game.gameId }
                    ?: withContext(Dispatchers.IO) { localGames.ongoing(account) }.firstOrNull { it.gameId == game.gameId }
                if (live == null) state.notice = "This game is no longer being played." else state.openLive(live, owner)
            }
        }
    }
    clicked?.let(::openGame)

    // Another Aio64 started: this window comes to the front, on the game
    // of a toast's click if that was it.
    var raises by mutableStateOf(0)
    instance.listen { message ->
        EventQueue.invokeLater {
            when {
                message == Instance.RAISE -> raises++
                // The background check found this window open: it does the
                // work itself, so nothing to do.
                message == Instance.UPDATE -> Unit
                else -> ClickedGame.fromMessage(message)?.let {
                    raises++
                    openGame(it)
                }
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
        // What the Lichess Token section shows below its button.
        var tokenStatus by remember { mutableStateOf<String?>(null) }
        var tokenBusy by remember { mutableStateOf(false) }
        var engineRestart by remember { mutableStateOf<Job?>(null) }

        fun updateSettings(new: Settings) {
            settings = new
            currentSettings = new
            settingsStore.save(new)
        }
        state.onAiAppChosen = { id -> updateSettings(settings.copy(aiApp = id)) }
        /** Deletes the token here at once, then revokes it on Lichess. */
        fun dropToken() {
            val token = lichessToken
            runCatching { tokenStore.delete() }
            lichessToken = null
            tokenStatus = null
            if (token == null) return
            appScope.launch {
                try {
                    withContext(Dispatchers.IO) { oauth.revoke(token) }
                } catch (e: LichessException) {
                    tokenStatus = "The token was deleted from this computer, but not revoked on Lichess. " +
                        "You can do it in \"Authorized apps on Lichess\"."
                }
            }
        }

        /** Stores a token already checked. Null when done, else a message. */
        fun storeToken(token: String, checked: LichessToken.Check.Ok): String? {
            val updated = LichessToken.withOwner(settings, checked.owner, checked.expires)
                ?: return "The token belongs to ${checked.owner}, who is not among the accounts, " +
                    "and there are already $MAX_ACCOUNTS: delete one first."
            try {
                tokenStore.save(token)
            } catch (e: Exception) {
                // The Credential Manager's failures come as several types.
                return "The token could not be stored on this computer."
            }
            lichessToken = token
            val added = updated.accounts != settings.accounts
            updateSettings(updated)
            if (added) state.gamesChanged()
            correspondence.restart()
            return null
        }

        /** The browser on Lichess; Lichess's answer comes back here. */
        fun getToken() {
            tokenBusy = true
            tokenStatus = "Waiting for Lichess in the browser..."
            appScope.launch {
                tokenStatus = try {
                    val token = withContext(Dispatchers.IO) {
                        LichessSignIn.token { url ->
                            try {
                                Desktop.getDesktop().browse(URI(url))
                            } catch (e: Exception) {
                                throw LichessException("No browser to open Lichess with.")
                            }
                        }
                    }
                    tokenStatus = "Getting the token..."
                    val problem = when (val check = withContext(Dispatchers.IO) { LichessToken.check(HttpTokenApi(token), token) }) {
                        is LichessToken.Check.Refused -> check.message
                        is LichessToken.Check.Ok -> storeToken(token, check)
                    }
                    // A token that is not kept should not stay valid.
                    if (problem != null) withContext(Dispatchers.IO) { runCatching { oauth.revoke(token) } }
                    problem
                } catch (e: LichessException) {
                    e.message
                }
                tokenBusy = false
            }
        }

        fun snapshot() = state.trees.toSession(windowState.toSaved(), state::realMoves)
            .copy(place = state.place, finishedPage = state.finishedPage, finishedAccount = state.finishedAccount, analysisTab = state.analysisTab.name)

        // One game stream at most: the live game on the board, followed from
        // when it is shown until another board is.
        LaunchedEffect(Unit) {
            snapshotFlow { state.revision; state.tree.live?.gameId }
                .collect { correspondence.watch(it) }
        }

        // A game seen on the board: its toast goes, as on the phone.
        LaunchedEffect(Unit) {
            snapshotFlow { Triple(state.boardShown, state.tree.live?.gameId, windowState.isMinimized) }
                .collect { (_, gameId, minimized) ->
                    windowMinimized = minimized
                    if (gameId != null && onBoard(gameId)) notifier.cancel(gameId)
                }
        }

        // Saved one second after the last change (boards, place or window),
        // and on exit.
        LaunchedEffect(Unit) {
            snapshotFlow { Triple(state.revision, windowState.position, windowState.size) to (windowState.placement to state.place) }
                .collectLatest {
                    delay(1000)
                    sessionStore.save(snapshot())
                }
        }

        // The X asks first (developer, 2026-12-22); once confirmed, the
        // window goes at once and the rest closes behind it: closing the
        // Lichess streams and stopping Stockfish can take seconds, which
        // made the X seem to hang.
        var confirmClose by remember { mutableStateOf(false) }
        var closing by remember { mutableStateOf(false) }
        fun close() {
            closing = true
            sessionStore.save(snapshot())
            Thread({
                try {
                    correspondence.stop()
                    state.closeEngine()
                    instance.close()
                } finally {
                    EventQueue.invokeLater { exitApplication() }
                }
            }, "closing").apply { isDaemon = true }.start()
            // Whatever still hangs: gone after five seconds.
            Thread({
                Thread.sleep(5000)
                exitProcess(0)
            }, "closing-limit").apply { isDaemon = true }.start()
        }

        // Settings' open section, or null for its list: here, so Esc can go
        // one step back as the arrow does.
        var section by remember { mutableStateOf<SettingsSection?>(null) }
        fun settingsBack() {
            if (section == SettingsSection.LichessToken && !tokenBusy) tokenStatus = null
            if (section != null) section = null else state.settingsOpen = false
        }

        /**
         * The keyboard's basics (developer, 2026-12-22): Left and Right, the
         * previous and next move; Home and End, the start and end; Esc, as
         * Back on the tablet. Only keys nothing else took: a text field keeps
         * its arrows.
         */
        fun key(event: KeyEvent): Boolean {
            if (event.type != KeyEventType.KeyDown) return false
            val notes = state.notes
            val onBoard = state.boardShown && !state.settingsOpen && !state.aboutOpen && notes?.editing == null
            fun move(step: () -> Unit) = onBoard.also { if (it) step() }
            return when (event.key) {
                Key.DirectionLeft -> move(state::back)
                Key.DirectionRight -> move(state::forward)
                Key.MoveHome -> move(state::first)
                Key.MoveEnd -> move(state::last)
                Key.Escape -> when {
                    state.settingsOpen -> true.also { settingsBack() }
                    state.aboutOpen -> true.also { state.aboutOpen = false }
                    notes?.editing != null -> true.also { notes.endEditing() }
                    state.boardShown -> state.portraitBack()
                    else -> false
                }
                else -> false
            }
        }

        Window(
            onCloseRequest = { confirmClose = true },
            state = windowState,
            visible = !closing,
            title = Channel.name,
            icon = remember { windowIcon() },
            onKeyEvent = ::key,
        ) {
            // Raised by a second start: out of the taskbar, in front.
            LaunchedEffect(raises) {
                if (raises == 0) return@LaunchedEffect
                windowState.isMinimized = false
                window.toFront()
                window.requestFocus()
            }
            // Never smaller than the smallest tablet held sideways, unless the
            // screen itself is (developer, 2026-12-22).
            LaunchedEffect(Unit) {
                val free = GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
                window.minimumSize = Dimension(minOf(MIN_WIDTH, free.width), minOf(MIN_HEIGHT, free.height))
            }
            App(state, settings = {
                // The arrow goes one step back: section, list, board.
                PortraitSettings(
                    section = section,
                    onSection = { section = it },
                    onBack = ::settingsBack,
                    engine = settings.engineOptions(),
                    onEngine = { options ->
                        updateSettings(settings.copy(engine = options))
                        // Restarted shortly after the last change, so several
                        // clicks restart it once.
                        engineRestart?.cancel()
                        engineRestart = appScope.launch {
                            delay(600)
                            startEngine(options)
                        }
                    },
                    accounts = settings.accounts,
                    checkAccount = { account -> withContext(Dispatchers.IO) { AccountCheck().check(account) } },
                    onAddAccount = { account ->
                        updateSettings(settings.copy(accounts = settings.accounts + account))
                        state.gamesChanged()
                    },
                    onDeleteAccount = { account ->
                        val owned = LichessToken.ownedBy(settings, account)
                        if (owned) dropToken()
                        updateSettings(LichessToken.withoutAccount(settings, account))
                        if (owned) correspondence.restart()
                        // The account leaves the lists at once (they show only
                        // the accounts in Settings); its rows are removed
                        // meanwhile.
                        state.gamesChanged()
                        appScope.launch {
                            localGames.delete(account)
                            state.gamesChanged()
                        }
                    },
                    tokenOwner = settings.lichessTokenOwner,
                    tokenExpires = settings.lichessTokenExpires,
                    tokenStatus = tokenStatus,
                    tokenBusy = tokenBusy,
                    onGetToken = ::getToken,
                    onRemoveToken = {
                        dropToken()
                        updateSettings(LichessToken.withoutToken(settings))
                        correspondence.restart()
                    },
                )
            })
            // After the app, so above its own dialogs: a modal one before it
            // took the clicks meant for Close.
            if (confirmClose) {
                AlertDialog(
                    onDismissRequest = { confirmClose = false },
                    title = { Text("Close Aio64?") },
                    confirmButton = {
                        TextButton(onClick = {
                            confirmClose = false
                            close()
                        }) { Text("Close") }
                    },
                    dismissButton = { TextButton(onClick = { confirmClose = false }) { Text("Cancel") } },
                )
            }
        }
    }
}

/**
 * The packaged Aio64.exe, which its jpackage launcher names; null under
 * `./gradlew :desktopApp:run`, which has no exe for a link to start.
 */
private val exe: String? = System.getProperty("jpackage.app-path")?.takeIf { java.io.File(it).isFile }

/** A toast's game: its link opens it, `<scheme>:game/<id>` or
 * `<scheme>:ended/<id>`; handed to an open window as a [message]. */
data class ClickedGame(val gameId: String, val ended: Boolean) {
    val link: String get() = "$SCHEME:${if (ended) "ended" else "game"}/$gameId"
    val message: String get() = "open $gameId $ended"

    companion object {
        fun fromMessage(message: String): ClickedGame? {
            val parts = message.split(' ')
            if (parts.size != 3 || parts[0] != "open") return null
            return ClickedGame(parts[1], parts[2] == "true")
        }
    }
}

/** The game in a toast's link, or null for any other argument. */
private fun clickedGame(arg: String): ClickedGame? {
    val path = arg.removePrefix("$SCHEME:").takeIf { it != arg }?.trimEnd('/') ?: return null
    val kind = path.substringBefore('/')
    val id = path.substringAfter('/', "").takeIf { it.isNotEmpty() && it.all(Char::isLetterOrDigit) } ?: return null
    return when (kind) {
        "game" -> ClickedGame(id, ended = false)
        "ended" -> ClickedGame(id, ended = true)
        else -> null
    }
}

/** Whether the window is in the taskbar, out of sight: its board's game is
 * then notified. Kept from the window's state, read by the notifier's
 * check from outside Compose. */
@Volatile
private var windowMinimized = false

/** The smallest tablets held sideways, in dp. */
private const val MIN_WIDTH = 960
private const val MIN_HEIGHT = 600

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
 * 80% of the screen's usable area (without the taskbar), at most the
 * medium tablet held sideways (1280 x 800 dp), at least the minimum: a
 * laptop as large as that tablet would otherwise be filled (developer,
 * 2026-12-22). AWT reports the area in scaled units, which match Compose's
 * dp, so it fits at any Windows display scaling.
 */
private fun initialWindowSize(): DpSize {
    val bounds = GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
    fun side(free: Int, most: Int, least: Int) = (free * 0.8).toInt().coerceAtMost(most).coerceAtLeast(minOf(least, free))
    return DpSize(side(bounds.width, 1280, MIN_WIDTH).dp, side(bounds.height, 800, MIN_HEIGHT).dp)
}
