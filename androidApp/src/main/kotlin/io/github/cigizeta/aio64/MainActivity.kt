package io.github.cigizeta.aio64

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import io.github.cigizeta.aio64.book.ResourceBook
import io.github.cigizeta.aio64.chess.Trees
import io.github.cigizeta.aio64.engine.EngineException
import io.github.cigizeta.aio64.engine.EngineProcess
import io.github.cigizeta.aio64.explain.EndpointUrl
import io.github.cigizeta.aio64.games.AccountCheck
import io.github.cigizeta.aio64.games.MAX_ACCOUNTS
import io.github.cigizeta.aio64.games.ResourceOpenings
import io.github.cigizeta.aio64.lichess.HttpTokenApi
import io.github.cigizeta.aio64.lichess.LichessException
import io.github.cigizeta.aio64.lichess.LichessOAuth
import io.github.cigizeta.aio64.lichess.LichessToken
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.EngineOptions
import io.github.cigizeta.aio64.settings.SessionStore
import io.github.cigizeta.aio64.settings.Settings
import io.github.cigizeta.aio64.settings.SettingsStore
import io.github.cigizeta.aio64.ui.AnalysisState
import io.github.cigizeta.aio64.ui.PortraitSettings
import io.github.cigizeta.aio64.ui.SettingsSection
import io.github.cigizeta.aio64.wikibook.StoredWikibook
import io.github.cigizeta.aio64.wikibook.WikiReader
import io.github.cigizeta.aio64.wikibook.WikiStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import kotlin.concurrent.thread

/**
 * The analysis board with Stockfish, the Explorer's book, Explain, the saved
 * session and the settings, for now without games or playing on Lichess. The desktop wiring
 * (desktopApp's main) comes over one service at a time.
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
        AppState.tokenAnswer(this, intent?.data)
        state.beforeExplain = beforeExplain
        setContent {
            // Saved one second after the last change; onStop saves the rest.
            LaunchedEffect(Unit) {
                snapshotFlow { state.revision }.collectLatest {
                    delay(1000)
                    AppState.save(this@MainActivity)
                }
            }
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
                    state = state,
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
                    onGetToken = { AppState.getToken(this@MainActivity) },
                    onRemoveToken = { AppState.removeToken(this@MainActivity) },
                )
            })
        }
    }

    private val beforeExplain: suspend (String) -> String? = { networkRefusal(it) }

    private val askNetwork = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        AppState.networkAnswer?.complete(granted)
        AppState.networkAnswer = null
    }

    /**
     * Asks for the permission that Android 17 wants before an app reaches
     * the home network, when [url] is there. Null to go on, else a message:
     * without the permission a connection would only time out.
     */
    private suspend fun networkRefusal(url: String): String? {
        if (Build.VERSION.SDK_INT < LOCAL_NETWORK_SDK || !EndpointUrl.isHome(url)) return null
        if (checkSelfPermission(LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED) return null
        // One question at a time: a second caller waits for the same answer.
        val answer = AppState.networkAnswer ?: CompletableDeferred<Boolean>().also {
            AppState.networkAnswer = it
            askNetwork.launch(LOCAL_NETWORK)
        }
        return if (answer.await()) null else
            "Aio64 may not reach devices on your network: allow Nearby devices for it in Android's settings."
    }

    override fun onDestroy() {
        // Not a newer activity's.
        val state = AppState.analysis(this)
        if (state.beforeExplain === beforeExplain) state.beforeExplain = null
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(SETTINGS_OPEN, AppState.analysis(this).settingsOpen)
    }

    private companion object {
        const val SETTINGS_OPEN = "settingsOpen"

        /** Android 17, the first with the permission. */
        const val LOCAL_NETWORK_SDK = 37
        const val LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"
    }

    // The browser brings Lichess's answer to the open app.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        AppState.tokenAnswer(this, intent.data)
    }

    // Out of sight, no search (battery); back on screen, it resumes.
    override fun onStart() {
        super.onStart()
        AppState.analysis(this).appHidden(false)
    }

    // Saved here too: Android may kill an app out of sight without notice.
    override fun onStop() {
        AppState.analysis(this).appHidden(true)
        AppState.save(this)
        super.onStop()
    }
}

/**
 * State that outlives the activity: a rotation recreates the activity, and
 * the board (and the engine) must survive it. Lives as long as the process.
 */
private object AppState {
    private var state: AnalysisState? = null

    var settings by mutableStateOf(Settings())
        private set

    /** The state, with the saved trees and settings when the process has
     * just started. */
    fun analysis(context: Context): AnalysisState = state ?: AnalysisState(savedTrees(context) ?: freshTrees()).also {
        state = it
        settings = settingsStore(context).load()
        checkTokenOwner(context)
        it.explainScope = scope
        it.configureExplain(settings.explainBaseUrl, settings.explainModel)
        val app = context.applicationContext
        it.onExplainChanged = { url, model ->
            updateSettings(app, settings.copy(explainBaseUrl = url, explainModel = model))
        }
        it.book = { ResourceBook.book }
        it.openings = ResourceOpenings
        it.wikibook = WikiReader(StoredWikibook(WikiStore(File(context.filesDir, "wikibook"))))
        // Both read ahead in the background, at once. At normal priority: at a
        // low one, Stockfish's search would leave them almost no processor time.
        thread(isDaemon = true, name = "opening-names") { ResourceOpenings.name(0) }
        thread(isDaemon = true, name = "book") { ResourceBook.book }
        startEngine(context.applicationContext, it)
    }

    private fun settingsStore(context: Context) = SettingsStore(context.filesDir.toPath())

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

    /** The question about the home network under way, or null. Here, since
     * Android may recreate the activity while its dialog is open. */
    var networkAnswer: CompletableDeferred<Boolean>? = null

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

    // What the Lichess Token section shows below its button.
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
            ?: return "The token belongs to ${checked.owner}, who is not among the accounts, " +
                "and there are already $MAX_ACCOUNTS: delete one first."
        try {
            tokenStore(context).save(token)
        } catch (e: Exception) {
            // Keystore failures come as several unrelated exception types.
            Log.w("Aio64", "The Lichess token was not stored: ${e::class.simpleName}")
            return "The token could not be stored on this phone."
        }
        updateSettings(context, updated)
        return null
    }

    fun removeToken(context: Context) {
        dropToken(context)
        updateSettings(context, LichessToken.withoutToken(settings))
    }

    /** The token goes with the account that owns it. */
    fun deleteAccount(context: Context, account: Account) {
        if (LichessToken.ownedBy(settings, account)) dropToken(context)
        updateSettings(context, LichessToken.withoutAccount(settings, account))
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

    // Without a Lichess token a live game's state could not be checked.
    private fun savedTrees(context: Context): Trees? = store(context).load()?.restoreTrees(liveAllowed = false)

    /** Saves the open trees. A failure (a full disk) must not stop the app:
     * the next change tries again. */
    fun save(context: Context) {
        val state = state ?: return
        try {
            store(context).save(state.trees.toSession(window = null, realMoves = state::realMoves))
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
     * their ARM translation), so they get no engine.
     */
    private fun startEngine(context: Context, state: AnalysisState) {
        if (Build.SUPPORTED_ABIS.firstOrNull() != "arm64-v8a") {
            state.attachEngine(null, "No engine on this device.")
            return
        }
        val options = settings.engineOptions()
        startedWith = options
        state.engineRestarting()
        state.engineLines = options.lines
        val executable = File(context.applicationInfo.nativeLibraryDir, "libstockfish.so")
        // In the background, so the screen opens at once.
        engineStarter.execute {
            try {
                state.attachEngine(EngineProcess.start(executable, options, state::onEngineLines))
            } catch (e: EngineException) {
                state.attachEngine(null, "Engine failed to start: ${e.message}")
            }
        }
    }
}
