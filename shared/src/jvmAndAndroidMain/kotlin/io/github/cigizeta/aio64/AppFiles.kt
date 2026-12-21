package io.github.cigizeta.aio64

import java.io.InputStream

/**
 * The data files embedded in the app (the openings' names, the book), by
 * path, such as "openings/a.tsv". On the desktop they are classpath
 * resources; on Android, assets, set by [AndroidPlatform] at startup, since
 * the Android build leaves generated classpath resources out of the app.
 */
object AppFiles {
    @Volatile
    internal var source: (String) -> InputStream? = { path -> AppFiles::class.java.getResourceAsStream("/$path") }

    /** The file at [path], or null when this build does not have it. */
    fun open(path: String): InputStream? = source(path)
}
