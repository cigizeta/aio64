package io.github.cigizeta.aio64

import android.content.Context
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import io.github.cigizeta.aio64.chess.Trees
import io.github.cigizeta.aio64.engine.EngineException
import io.github.cigizeta.aio64.engine.EngineProcess
import io.github.cigizeta.aio64.settings.SessionStore
import io.github.cigizeta.aio64.ui.AnalysisState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import java.io.File
import java.io.IOException
import kotlin.concurrent.thread

/**
 * The analysis board with Stockfish and the saved session, for now without
 * settings, games or Lichess. The desktop wiring (desktopApp's main) comes over one service at
 * a time.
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
                // Nothing to set on Android yet: Settings closes at once.
                LaunchedEffect(Unit) { state.settingsOpen = false }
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

    /** The state, with the saved trees when the process has just started. */
    fun analysis(context: Context): AnalysisState = state ?: AnalysisState(savedTrees(context) ?: freshTrees()).also {
        state = it
        startEngine(context.applicationContext, it)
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
        val options = defaultEngineOptions()
        state.engineRestarting()
        state.engineLines = options.lines
        val executable = File(context.applicationInfo.nativeLibraryDir, "libstockfish.so")
        // In the background, so the screen opens at once.
        thread(isDaemon = true, name = "engine-start") {
            try {
                state.attachEngine(EngineProcess.start(executable, options, state::onEngineLines))
            } catch (e: EngineException) {
                state.attachEngine(null, "Engine failed to start: ${e.message}")
            }
        }
    }
}
