package io.github.cigizeta.aio64

import android.content.Context
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import io.github.cigizeta.aio64.engine.EngineException
import io.github.cigizeta.aio64.engine.EngineProcess
import io.github.cigizeta.aio64.ui.AnalysisState
import java.io.File
import kotlin.concurrent.thread

/**
 * The analysis board with Stockfish, for now without games, Lichess or
 * saving. The desktop wiring (desktopApp's main) comes over one service at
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

    override fun onStop() {
        AppState.analysis(this).appHidden(true)
        super.onStop()
    }
}

/**
 * State that outlives the activity: a rotation recreates the activity, and
 * the board (and the engine) must survive it. Lives as long as the process.
 */
private object AppState {
    private var state: AnalysisState? = null

    fun analysis(context: Context): AnalysisState = state ?: AnalysisState(freshTrees()).also {
        state = it
        startEngine(context.applicationContext, it)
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
