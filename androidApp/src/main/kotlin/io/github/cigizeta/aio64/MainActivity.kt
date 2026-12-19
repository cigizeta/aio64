package io.github.cigizeta.aio64

import android.content.Context
import android.graphics.Color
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import io.github.cigizeta.aio64.chess.Trees
import io.github.cigizeta.aio64.engine.EngineException
import io.github.cigizeta.aio64.engine.EngineProcess
import io.github.cigizeta.aio64.games.AccountCheck
import io.github.cigizeta.aio64.lichess.LichessToken
import io.github.cigizeta.aio64.settings.EngineOptions
import io.github.cigizeta.aio64.settings.SessionStore
import io.github.cigizeta.aio64.settings.Settings
import io.github.cigizeta.aio64.settings.SettingsStore
import io.github.cigizeta.aio64.ui.AnalysisState
import io.github.cigizeta.aio64.ui.PortraitSettings
import io.github.cigizeta.aio64.ui.SettingsSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors

/**
 * The analysis board with Stockfish, the saved session and the engine's
 * settings, for now without games or Lichess. The desktop wiring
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
                fun back() {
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
                    onDeleteAccount = { account ->
                        AppState.updateSettings(this@MainActivity, LichessToken.withoutAccount(AppState.settings, account))
                    },
                )
            })
        }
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
