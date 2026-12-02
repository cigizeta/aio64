package io.github.cigizeta.aio64

import android.content.Context

/**
 * What the Android actuals need from the app, filled once by the activity
 * at startup: the application context (clipboard) and the version name.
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
        versionName = runCatching {
            app.packageManager.getPackageInfo(app.packageName, 0).versionName
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "dev"
    }

    internal val context: Context
        get() = appContext ?: error("AndroidPlatform.init was not called")
}
