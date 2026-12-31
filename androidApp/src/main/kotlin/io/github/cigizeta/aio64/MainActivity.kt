package io.github.cigizeta.aio64

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.Settings as AndroidSettings
import androidx.activity.result.contract.ActivityResultContracts
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import io.github.cigizeta.aio64.book.ResourceBook
import io.github.cigizeta.aio64.chess.Trees
import io.github.cigizeta.aio64.engine.EngineException
import io.github.cigizeta.aio64.engine.EngineProcess
import io.github.cigizeta.aio64.engine.FakeAnalyzer
import io.github.cigizeta.aio64.engine.Signals
import io.github.cigizeta.aio64.games.AccountCheck
import io.github.cigizeta.aio64.games.LocalGames
import io.github.cigizeta.aio64.games.MAX_ACCOUNTS
import io.github.cigizeta.aio64.games.ResourceOpenings
import io.github.cigizeta.aio64.games.key
import io.github.cigizeta.aio64.lichess.Correspondence
import io.github.cigizeta.aio64.lichess.HttpLichessApi
import io.github.cigizeta.aio64.lichess.HttpTokenApi
import io.github.cigizeta.aio64.lichess.LichessException
import io.github.cigizeta.aio64.lichess.lichessAccount
import io.github.cigizeta.aio64.lichess.LichessOAuth
import io.github.cigizeta.aio64.lichess.LichessToken
import io.github.cigizeta.aio64.lichess.TvGames
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.EngineOptions
import io.github.cigizeta.aio64.settings.SessionStore
import io.github.cigizeta.aio64.settings.Settings
import io.github.cigizeta.aio64.settings.SettingsStore
import io.github.cigizeta.aio64.settings.Site
import io.github.cigizeta.aio64.notes.HttpGitHub
import io.github.cigizeta.aio64.notes.NoteStore
import io.github.cigizeta.aio64.ui.AnalysisState
import io.github.cigizeta.aio64.ui.GitHubState
import io.github.cigizeta.aio64.ui.NotesState
import io.github.cigizeta.aio64.ui.PortraitSettings
import io.github.cigizeta.aio64.ui.SettingsSection
import io.github.cigizeta.aio64.wikibook.StoredWikibook
import io.github.cigizeta.aio64.wikibook.WikiReader
import io.github.cigizeta.aio64.wikibook.WikiStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import kotlin.concurrent.thread

/**
 * The analysis board with Stockfish, the Explorer's book, the Wikibook, Ask AI, notes, the
 * followed accounts' finished games, Lichess correspondence play (while the app is in
 * front), the saved session and the settings. The desktop wiring (desktopApp's main)
 * comes over one service at a time.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // The app's theme is light: dark status and navigation bar icons,
        // over the app's own surface (App keeps its content clear of them).
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        AndroidPlatform.init(this)
        val state = AppState.analysis(this)
        // Android may have killed the app while the browser was open: back to
        // Settings if they were open (the section is restored with them).
        if (savedInstanceState?.getBoolean(SETTINGS_OPEN) == true) state.settingsOpen = true
        // A real start, from the launcher, opens on Ongoing (developer,
        // 2026-12-23). Not a rotation nor a return after Android killed the
        // app out of sight (both bring saved state: the place is kept), nor
        // a notification's tap or the browser's token answer (other
        // actions). Coming back from Home does not reach onCreate.
        if (savedInstanceState == null && intent?.action == Intent.ACTION_MAIN) state.showOngoing()
        AppState.tokenAnswer(this, intent?.data)
        // Not again when the activity is only recreated (a rotation).
        if (savedInstanceState == null) openFromNotification(intent)
        setContent {
            // Asked once, the first time a token is there: only then is
            // there anything to notify.
            LaunchedEffect(AppState.settings.lichessTokenOwner) {
                if (AppState.settings.lichessTokenOwner != null) askNotifications()
            }
            // Saved one second after the last change; onStop saves the rest.
            LaunchedEffect(Unit) {
                snapshotFlow { state.revision }.collectLatest {
                    delay(1000)
                    AppState.save(this@MainActivity)
                }
            }
            // A board comes in sight, with the sounds on: the sound output
            // wakes up before the first move, and rests once it is gone.
            LaunchedEffect(Unit) {
                snapshotFlow { state.movesSound }.collect { if (it) keepSpeakerAwake() else letSpeakerRest() }
            }
            // Back: from the board to its list; on a bottom tab, the
            // system's (the app closes). Settings' own Back, registered
            // later, comes first while they are open.
            BackHandler(enabled = state.boardShown) { state.portraitBack() }
            // About, as Settings, in place of the app: Back closes it.
            BackHandler(enabled = state.aboutOpen) { state.aboutOpen = false }
            BackHandler(enabled = state.seeksOpen) { state.seeksOpen = false }
            BackHandler(enabled = state.tvOpen) { state.tvOpen = false }
            BackHandler(enabled = state.notesOpen) { state.notesBack() }
            App(state, settings = {
                // The open section, or null for the list. The arrow and the
                // system's Back both go one step back: section, list, board.
                var section by rememberSaveable { mutableStateOf<SettingsSection?>(null) }
                // Back from Lichess: show how it went.
                LaunchedEffect(AppState.showToken) {
                    if (AppState.showToken) {
                        section = SettingsSection.LichessToken
                        AppState.showToken = false
                    }
                }
                fun back() {
                    if (section == SettingsSection.LichessToken) AppState.forgetTokenStatus()
                    if (section != null) section = null else state.settingsOpen = false
                }
                BackHandler(onBack = ::back)
                PortraitSettings(
                    section = section,
                    onSection = { section = it },
                    onBack = ::back,
                    engine = AppState.settings.engineOptions(),
                    onEngine = { AppState.setEngineOptions(this@MainActivity, it) },
                    accounts = AppState.settings.accounts,
                    checkAccount = { account -> withContext(Dispatchers.IO) { AccountCheck().check(account) } },
                    onAddAccount = { account ->
                        val settings = AppState.settings
                        AppState.updateSettings(this@MainActivity, settings.copy(accounts = settings.accounts + account))
                    },
                    onDeleteAccount = { AppState.deleteAccount(this@MainActivity, it) },
                    tokenOwner = AppState.settings.lichessTokenOwner,
                    tokenExpires = AppState.settings.lichessTokenExpires,
                    tokenStatus = AppState.tokenStatus,
                    tokenBusy = AppState.tokenBusy,
                    tv = state.tv,
                    github = AppState.github,
                    onGetToken = { AppState.getToken(this@MainActivity) },
                    onRemoveToken = { AppState.removeToken(this@MainActivity) },
                    notificationsOff = AppState.settings.lichessTokenOwner != null && !AppState.notificationsOn,
                    onNotifications = ::openNotificationSettings,
                )
            })
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(SETTINGS_OPEN, AppState.analysis(this).settingsOpen)
    }

    private companion object {
        const val SETTINGS_OPEN = "settingsOpen"
    }

    // The browser brings Lichess's answer to the open app, a notification
    // its game.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        AppState.tokenAnswer(this, intent.data)
        openFromNotification(intent)
    }

    private fun openFromNotification(intent: Intent?) {
        if (intent?.action == ReviewService.ACTION_REVIEW) {
            val site = Site.entries.firstOrNull { it.key == intent.getStringExtra(ReviewService.EXTRA_SITE) } ?: return
            val siteId = intent.getStringExtra(ReviewService.EXTRA_GAME) ?: return
            AppState.openReview(this, site, siteId)
            return
        }
        if (intent?.action != AndroidNotifier.ACTION_OPEN) return
        val gameId = intent.getStringExtra(AndroidNotifier.EXTRA_GAME) ?: return
        AppState.openGame(this, gameId, ended = intent.getBooleanExtra(AndroidNotifier.EXTRA_ENDED, false))
    }

    private val notificationsAsk = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        AppState.notificationsOn = AndroidNotifier.enabled(this)
    }

    /** Android 13 and later: the permission, asked once ever; refused, it
     * is given back in Android's settings (see Settings' line). */
    private fun askNotifications() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        val prefs = getSharedPreferences("notifications", Context.MODE_PRIVATE)
        if (prefs.getBoolean("asked", false)) return
        prefs.edit().putBoolean("asked", true).apply()
        notificationsAsk.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    /** Android's notification page for the app. */
    private fun openNotificationSettings() {
        val intent = Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(AndroidSettings.EXTRA_APP_PACKAGE, packageName)
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
    }

    // Out of sight, Stockfish is frozen (battery), unless games wait for a
    // review; back on screen, it continues from where it was.
    override fun onStart() {
        super.onStart()
        // Read each time: it may have changed in Android's settings.
        AppState.notificationsOn = AndroidNotifier.enabled(this)
        AppState.analysis(this).appHidden(false)
        AppState.appShown(this, true)
    }

    // Saved here too: Android may kill an app out of sight without notice.
    override fun onStop() {
        AppState.analysis(this).appHidden(true)
        // Here too, for certain: a sound left on would drain the battery.
        letSpeakerRest()
        AppState.appShown(this, false)
        AppState.save(this)
        super.onStop()
    }
}

/** Freezes Stockfish while the app is hidden, so its search continues on
 * return. A failure (the process already gone) changes nothing to report. */
private object LinuxSignals : Signals {
    override fun freeze(pid: Int) = signal(pid, OsConstants.SIGSTOP)
    override fun thaw(pid: Int) = signal(pid, OsConstants.SIGCONT)

    private fun signal(pid: Int, signal: Int) {
        try {
            Os.kill(pid, signal)
        } catch (e: ErrnoException) {
            Log.w("Aio64", "Signal $signal not sent to the engine", e)
        }
    }
}

/**
 * State that outlives the activity: a rotation recreates the activity, and
 * the board (and the engine) must survive it. Lives as long as the process.
 */
internal object AppState {
    private var state: AnalysisState? = null

    /** The state, or null before the app was first opened in this process. */
    val current: AnalysisState? get() = state

    var settings by mutableStateOf(Settings())
        private set

    /** The notes on GitHub; null before [analysis]. */
    var github: GitHubState? = null
        private set

    /** The state, with the saved trees and settings when the process has
     * just started. */
    fun analysis(context: Context): AnalysisState = state ?: AnalysisState(savedTrees(context) ?: freshTrees()).also {
        state = it
        settings = settingsStore(context).load()
        checkTokenOwner(context)
        // Back where the user left: the tab, the board or the list, and
        // the list positions.
        val last = store(context).load()
        if (last != null) it.restorePlace(last.portraitPlace())
        // One board: opening a game replaces it; an older session's other
        // boards are dropped.
        it.useOneBoard()
        // The account first: setting it goes to page 1.
        it.filterFinished(last?.finishedAccount)
        it.finishedPage = last?.finishedPage ?: 0
        it.aiApp = settings.aiApp
        it.seekChoices = settings.seek.normalized()
        // An ended game stays on the playing board until its game over
        // dialog is closed, then goes to analysis.
        it.keepEndedOnPlayingBoard = true
        val app = context.applicationContext
        it.onAiAppChosen = { id -> updateSettings(app, settings.copy(aiApp = id)) }
        it.onSeekChoices = { choices -> updateSettings(app, settings.copy(seek = choices)) }
        it.soundOn = settings.sound
        it.onSound = { on -> updateSettings(app, settings.copy(sound = on)) }
        it.playSound = ::playMoveSound
        it.explorerLines = settings.explorerLines
        it.onExplorerLines = { lines -> updateSettings(app, settings.copy(explorerLines = lines)) }
        it.book = { ResourceBook.book }
        it.openings = ResourceOpenings
        it.wikibook = WikiReader(StoredWikibook(WikiStore(File(context.filesDir, "wikibook"))))
        // Kept by app updates, deleted on uninstall.
        // Never in "notes", which held the first version's and is still
        // deleted here (developer, 2026-12-22).
        File(context.filesDir, "notes").deleteRecursively()
        val notes = NotesState(NoteStore(File(context.filesDir, "position-notes")), scope, Dispatchers.IO)
        it.notes = notes
        // Saved on GitHub, with a token of their own (Settings).
        github = GitHubState(
            HttpGitHub(TokenStore(app.filesDir, "github-token")),
            settings.notesRepository, notes, scope, Dispatchers.IO,
            onRepository = { name -> updateSettings(app, settings.copy(notesRepository = name)) },
        )
        // The followed accounts' finished games, read from Settings each
        // time; synced from ☰ and once a day in the background.
        val localGames = LocalGames(accounts = { settings.accounts }, gamesFile(context)).also { games -> it.games = games }
        games = localGames
        GamesSyncWorker.schedule(context.applicationContext)
        startCorrespondence(context.applicationContext, it, localGames)
        // Both read ahead in the background, at once. At normal priority: at a
        // low one, Stockfish's search would leave them almost no processor time.
        thread(isDaemon = true, name = "opening-names") { ResourceOpenings.name(0) }
        thread(isDaemon = true, name = "book") { ResourceBook.book }
        // The latest only, for us to reproduce it; never sent anywhere.
        it.onReviewProblem = { text ->
            Log.w("Aio64", "A review was set aside\n$text")
            runCatching { File(app.filesDir, "review-problem.txt").writeText(text) }
        }
        it.restartEngine = { startEngine(app, it) }
        startEngine(app, it)
        scope.launch { it.loadStudied() }
        // Game reviews: here, not in the activity, which Android may close
        // while they go on. The service that keeps the app running for them
        // can only be started in front (or by resumeReviews); it stops by
        // itself.
        scope.launch { it.runReviewQueue() }
        scope.launch {
            snapshotFlow { shownState && it.reviewsPending }.collect { needed -> if (needed) ReviewService.start(app) }
        }
    }

    /**
     * The queued reviews go on without a screen (see [ResumeReceiver]);
     * [done] is called when they have started, or need not. Nothing when the
     * queue is empty, or the app is already running: it sees to them itself.
     */
    fun resumeReviews(context: Context, done: () -> Unit) {
        scope.launch {
            try {
                if (state != null) return@launch
                val file = gamesFile(context)
                if (!file.toFile().exists()) return@launch
                val waiting = LocalGames({ emptyList() }, file).queue()
                // Opened by the user meanwhile.
                if (waiting.isEmpty() || state != null) return@launch
                announceStateChanges()
                AndroidPlatform.init(context)
                val started = analysis(context)
                // Out of sight: only the reviews use the engine, not the board.
                started.appHidden(true)
                // The service ends at once if it finds no review pending: the
                // queue is read first. Well within the 10 seconds Android
                // gives a receiver.
                val pending = withTimeoutOrNull(5_000) { snapshotFlow { started.reviewsPending }.first { it } }
                if (pending != null) ReviewService.start(context)
                else Log.w("Aio64", "The reviews were not resumed: not ready in time (${started.engineStatus})")
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                // Not worth a crash with no app in sight: they go on when it
                // is opened.
                Log.w("Aio64", "The reviews were not resumed", e)
            } finally {
                done()
            }
        }
    }

    /** Compose tells `snapshotFlow` of a changed state only once a screen
     * exists. Without one, this does. */
    private fun announceStateChanges() {
        val written = Channel<Unit>(Channel.CONFLATED)
        scope.launch { for (change in written) Snapshot.sendApplyNotifications() }
        Snapshot.registerGlobalWriteObserver { written.trySend(Unit) }
    }

    private fun settingsStore(context: Context) = SettingsStore(context.filesDir.toPath())

    private var games: LocalGames? = null

    /** Lichess correspondence play; runs only while the app is in front. */
    private var correspondence: Correspondence? = null

    /** The token, read from its encrypted store when the service starts or
     * the token changes; null without one. */
    @Volatile private var lichessToken: String? = null

    /**
     * Lichess correspondence games, wired as the desktop does: the board's
     * confirmed moves, draws and Resign go to Lichess, the board's live game
     * is followed through its stream. Started by [appShown], not here: the
     * service runs only while the app is in front, notifying at once; out
     * of sight, MovesWorker checks every 15 minutes.
     */
    private fun startCorrespondence(context: Context, state: AnalysisState, localGames: LocalGames) {
        lichessToken = tokenStore(context).load()
        scheduleMoves(context)
        val notifier = AndroidNotifier(context)
        // The live game on the board, in front: seen, not notified.
        fun onBoard(gameId: String) = shown && state.boardShown && state.tree.live?.gameId == gameId
        // One for both services: ordinary requests to Lichess go one at a time.
        val lichessApi = HttpLichessApi(token = { lichessToken })
        state.tv = TvGames(lichessApi, Dispatchers.IO, settings.watchedAccounts).also {
            it.onAccounts = { accounts -> updateSettings(context, settings.copy(watchedAccounts = accounts)) }
        }
        val service = Correspondence(
            api = lichessApi,
            store = localGames,
            owner = { lichessAccount(settings.lichessTokenOwner) },
            scope = scope,
            io = Dispatchers.IO,
            onFinished = { record ->
                state.liveEnded(record)
                state.gamesChanged()
            },
            notifier = notifier,
            onBoard = ::onBoard,
        )
        // A game opened on the board: its notification goes.
        scope.launch {
            snapshotFlow { Triple(state.boardShown, state.tree.live?.gameId, shownState) }
                .collect { (_, gameId, _) -> if (gameId != null && onBoard(gameId)) notifier.cancel(gameId) }
        }
        correspondence = service
        state.correspondence = service
        state.lichessOwner = { settings.lichessTokenOwner }
        service.onGameUpdate = state::applyLive
        service.onSync = state::syncChanged
        // Each send's serial goes back with its reply, so that a late reply
        // to a send that timed out cannot end a later one's dialog.
        state.onLiveMove = { live, move ->
            val serial = state.sendSerial
            scope.launch { state.sendResult(serial, service.move(live.gameId, move.uci)) }
        }
        state.onResign = { gameId ->
            val serial = state.sendSerial
            scope.launch { state.sendResult(serial, service.resign(gameId)) }
        }
        state.onDraw = { gameId, accept ->
            val serial = state.sendSerial
            scope.launch { state.sendResult(serial, service.draw(gameId, accept)) }
        }
        // One game stream at most: the live game on the board, followed from
        // when it is shown until another board is.
        scope.launch {
            snapshotFlow { state.revision; state.tree.live?.gameId }
                .collect { if (shown) service.watch(it) }
        }
    }

    /** Whether the app is in front, so the service may run. */
    private var shown = false

    /** [shown], observable. */
    private var shownState by mutableStateOf(false)

    /** Whether notifications may be posted, read when the app comes in
     * front and after the permission was asked. */
    var notificationsOn by mutableStateOf(true)

    /**
     * In front: everything read again and the board's live game followed
     * (an opponent's move while away arrives now). Out of sight: the
     * connections close, as Stockfish freezes, and the background job
     * takes over the notifications.
     */
    fun appShown(context: Context, visible: Boolean) {
        shown = visible
        shownState = visible
        MovesWorker.appInFront = visible
        val service = correspondence ?: return
        if (visible) {
            service.restart()
            service.watch(analysis(context).tree.live?.gameId)
        } else {
            service.stop()
        }
    }

    /** After the token was stored or removed: read it again and restart. */
    private fun tokenChanged(context: Context) {
        lichessToken = tokenStore(context).load()
        scheduleMoves(context)
        if (shown) appShown(context, true)
    }

    /** The background moves check runs while there is a token, whether or
     * not notifications are allowed (see MovesWorker). */
    private fun scheduleMoves(context: Context) {
        val app = context.applicationContext
        if (lichessToken != null) MovesWorker.schedule(app) else MovesWorker.unschedule(app)
    }

    /**
     * A notification's game, on the board: the live game (as a tap in
     * the Ongoing list), or the finished one for an ending. Read from the
     * games database, where the read that notified stored it.
     */
    fun openGame(context: Context, gameId: String, ended: Boolean) {
        val state = analysis(context)
        val owner = settings.lichessTokenOwner ?: return
        val account = lichessAccount(owner) ?: return
        val stored = games ?: return
        state.settingsOpen = false
        state.aboutOpen = false
        state.seeksOpen = false
        state.tvOpen = false
        state.notesOpen = false
        scope.launch {
            if (ended) {
                val record = stored.game(account, gameId)
                if (record == null) state.notice = "This game is no longer stored." else state.openPlayed(record)
            } else {
                val game = correspondence?.games?.firstOrNull { it.gameId == gameId }
                    ?: stored.ongoing(account).firstOrNull { it.gameId == gameId }
                if (game == null) state.notice = "This game is no longer being played." else state.openLive(game, owner)
            }
        }
    }

    /** The reviews' notification was tapped: the game under review, on its
     * Review tab, where Cancel is. */
    fun openReview(context: Context, site: Site, siteId: String) {
        val state = analysis(context)
        state.settingsOpen = false
        state.aboutOpen = false
        state.seeksOpen = false
        state.tvOpen = false
        state.notesOpen = false
        scope.launch { state.openReview(site, siteId) }
    }

    private val handler = Handler(Looper.getMainLooper())

    /** Applies and saves [new]. A failure to save must not stop the app. */
    fun updateSettings(context: Context, new: Settings) {
        settings = new
        try {
            settingsStore(context).save(new)
        } catch (e: IOException) {
            Log.w("Aio64", "The settings were not saved", e)
        }
    }

    // The token itself is in its own encrypted store; the settings hold only
    // its owner's name.
    private fun tokenStore(context: Context) = TokenStore(context.filesDir)

    /** At startup: an owner without a readable token is cleared, a token
     * without an owner deleted. */
    private fun checkTokenOwner(context: Context) {
        val store = tokenStore(context)
        val fixed = LichessToken.consistent(settings, hasToken = store.load() != null)
        if (fixed.lichessTokenOwner == null) store.delete()
        if (fixed != settings) updateSettings(context, fixed)
    }

    // What the Lichess token section shows below its button.
    var tokenStatus by mutableStateOf<String?>(null)
        private set
    var tokenBusy by mutableStateOf(false)
        private set

    /** Set when Lichess answered: Settings opens the token's section. */
    var showToken by mutableStateOf(false)

    fun forgetTokenStatus() {
        if (!tokenBusy) tokenStatus = null
    }

    // Outlives the activity, as this object does.
    private val scope = MainScope()
    private val oauth = LichessOAuth()

    // The attempt under way, kept on disk: Android may kill the app while
    // the browser is open.
    private fun attempts(context: Context) = context.getSharedPreferences("lichess-oauth", Context.MODE_PRIVATE)

    /** Opens the browser on Lichess, where the user authorizes the app. */
    fun getToken(context: Context) {
        val attempt = LichessOAuth.Attempt()
        attempts(context).edit().putString("verifier", attempt.verifier).putString("state", attempt.state).commit()
        tokenStatus = try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(oauth.authorizeUrl(attempt))))
            null
        } catch (e: ActivityNotFoundException) {
            "No browser to open Lichess with."
        }
    }

    /**
     * Lichess's answer, if [uri] is one. Any app can send such an address:
     * without the state of the attempt under way it is ignored, and each
     * attempt is answered once (Android may deliver the same one again).
     */
    fun tokenAnswer(context: Context, uri: Uri?) {
        if (uri == null || !uri.toString().startsWith(LichessOAuth.REDIRECT)) return
        val app = context.applicationContext
        val attempt = attempts(app)
        val verifier = attempt.getString("verifier", null) ?: return
        val state = attempt.getString("state", null) ?: return
        if (uri.getQueryParameter("state") != state) return
        attempt.edit().clear().commit()
        analysis(app).settingsOpen = true
        showToken = true
        val code = uri.getQueryParameter("code")
        if (code == null) {
            tokenStatus = if (uri.getQueryParameter("error") == "access_denied") {
                "Not authorized on Lichess: no token."
            } else {
                "Lichess gave no token: try again."
            }
            return
        }
        tokenBusy = true
        tokenStatus = "Getting the token..."
        scope.launch {
            tokenStatus = try {
                val token = withContext(Dispatchers.IO) { oauth.token(code, verifier) }
                val problem = when (val check = withContext(Dispatchers.IO) { LichessToken.check(HttpTokenApi(token), token) }) {
                    is LichessToken.Check.Refused -> check.message
                    is LichessToken.Check.Ok -> storeToken(app, token, check)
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

    /** Deletes the token here at once, then revokes it on Lichess. */
    private fun dropToken(context: Context) {
        val store = tokenStore(context)
        val token = store.load()
        store.delete()
        tokenStatus = null
        if (token == null) return
        scope.launch {
            try {
                withContext(Dispatchers.IO) { oauth.revoke(token) }
            } catch (e: LichessException) {
                tokenStatus = "The token was deleted from this phone, but not revoked on Lichess. " +
                    "You can do it in \"Authorized apps on Lichess\"."
            }
        }
    }

    /** Stores a token already checked. Null when done, else a message. */
    private fun storeToken(context: Context, token: String, checked: LichessToken.Check.Ok): String? {
        val updated = LichessToken.withOwner(settings, checked.owner, checked.expires)
            ?: return "The token belongs to ${checked.owner}, who is not among the monitored accounts, " +
                "and there are already $MAX_ACCOUNTS: delete one first."
        try {
            tokenStore(context).save(token)
        } catch (e: Exception) {
            // Keystore failures come as several unrelated exception types.
            Log.w("Aio64", "The Lichess token was not stored: ${e::class.simpleName}")
            return "The token could not be stored on this phone."
        }
        updateSettings(context, updated)
        tokenChanged(context)
        return null
    }

    fun removeToken(context: Context) {
        dropToken(context)
        updateSettings(context, LichessToken.withoutToken(settings))
        tokenChanged(context)
    }

    /** The token goes with the account that owns it, and so do its games. */
    fun deleteAccount(context: Context, account: Account) {
        val owned = LichessToken.ownedBy(settings, account)
        if (owned) dropToken(context)
        updateSettings(context, LichessToken.withoutAccount(settings, account))
        if (owned) tokenChanged(context)
        val games = games ?: return
        scope.launch {
            games.delete(account)
            state?.gamesChanged()
        }
    }

    /** Saves the new engine options at once, and restarts the engine with
     * them shortly after the last tap, so several taps restart it once. */
    fun setEngineOptions(context: Context, options: EngineOptions) {
        val app = context.applicationContext
        updateSettings(app, settings.copy(engine = options))
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({
            val state = state
            if (state != null && settings.engineOptions() != startedWith) startEngine(app, state)
        }, 600)
    }

    // The app's private folder: kept by updates, deleted on uninstall.
    private fun store(context: Context) = SessionStore(context.filesDir.toPath())

    // Live games come back live only with a token: without one their state
    // cannot be checked, so they are dropped. (settings are loaded first.)
    private fun savedTrees(context: Context): Trees? = store(context).load()?.restoreTrees(
        liveAllowed = settingsStore(context).load().lichessTokenOwner != null && tokenStore(context).load() != null,
    )

    /** Saves the open trees. A failure (a full disk) must not stop the app:
     * the next change tries again. */
    fun save(context: Context) {
        val state = state ?: return
        try {
            store(context).save(
                state.trees.toSession(window = null, realMoves = state::realMoves).copy(place = state.place, finishedPage = state.finishedPage, finishedAccount = state.finishedAccount),
            )
        } catch (e: IOException) {
            Log.w("Aio64", "The session was not saved", e)
        }
    }

    /** The options the engine was last started with. */
    private var startedWith: EngineOptions? = null

    // One thread starts engines in order, so quick option changes cannot
    // race: the last options win.
    private val engineStarter = Executors.newSingleThreadExecutor { Thread(it, "engine-start").apply { isDaemon = true } }

    /**
     * Stockfish from the app's native library folder, where Android put it at
     * install (packaged as libstockfish.so; see the build). Only the ARM
     * build is bundled: the x86 emulators cannot run it (it crashes under
     * their ARM translation). There a debug build gets "Fake Stockfish",
     * so the engine's screens can be tried (developer, 2026-12-22); a
     * release build gets no engine.
     */
    private fun startEngine(context: Context, state: AnalysisState) {
        val options = settings.engineOptions()
        if (Build.SUPPORTED_ABIS.firstOrNull() != "arm64-v8a") {
            val debug = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
            if (!debug) {
                state.attachEngine(null, "No engine on this device.")
                return
            }
            startedWith = options
            state.engineLines = options.lines
            state.attachEngine(FakeAnalyzer(options.lines, state::onEngineLines))
            return
        }
        startedWith = options
        state.engineRestarting()
        state.engineLines = options.lines
        val executable = File(context.applicationInfo.nativeLibraryDir, "libstockfish.so")
        // In the background, so the screen opens at once.
        engineStarter.execute {
            try {
                val engine = EngineProcess.start(
                    executable, options, LinuxSignals,
                    onDied = { dead -> scope.launch { state.engineDied(dead) } },
                    onLines = state::onEngineLines,
                )
                state.attachEngine(engine)
            } catch (e: EngineException) {
                scope.launch { state.engineNotStarted(e.message.orEmpty()) }
            }
        }
    }
}
