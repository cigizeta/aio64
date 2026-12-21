package io.github.cigizeta.aio64

import android.content.Context
import java.io.FileNotFoundException

/**
 * What the shared code needs from the app, filled by the activity at
 * startup: the application context (clipboard), the version name, and the
 * embedded files ([AppFiles]).
 */
object AndroidPlatform {
    @Volatile
    private var appContext: Context? = null

    @Volatile
    internal var versionName: String = "dev"
        private set

    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        AppFiles.source = { path ->
            try {
                app.assets.open(path)
            } catch (_: FileNotFoundException) {
                null
            }
        }
        versionName = runCatching {
            app.packageManager.getPackageInfo(app.packageName, 0).versionName
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "dev"
    }

    internal val context: Context
        get() = appContext ?: error("AndroidPlatform.init was not called")
}
