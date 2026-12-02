package io.github.cigizeta.aio64

import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import io.github.cigizeta.aio64.ui.AnalysisState

/**
 * The analysis board, for now without engine, games, Lichess or saving:
 * the first Android step. The desktop wiring (desktopApp's main) comes
 * over one service at a time.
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
        // Phones stay in portrait; tablets (smallest side 600dp or more,
        // Android's usual line) rotate freely.
        if (resources.configuration.smallestScreenWidthDp < 600) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        val state = AppState.analysis
        setContent {
            App(state, settings = {
                // Nothing to set on Android yet: Settings closes at once.
                LaunchedEffect(Unit) { state.settingsOpen = false }
            })
        }
    }
}

/**
 * State that outlives the activity: a rotation recreates the activity, and
 * the board must survive it. Lives as long as the process.
 */
private object AppState {
    val analysis: AnalysisState by lazy {
        AnalysisState(freshTrees()).also { it.attachEngine(null, "No engine on Android yet.") }
    }
}
