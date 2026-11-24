package io.github.cigizeta.aio64.settings

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * The folder holding Aio64's data. The Gradle tasks pass the repository's
 * data/ folder as the `aio64.dataDir` property; without it (an installed
 * copy) it is %LOCALAPPDATA%\io.github.cigizeta.aio64, named after the
 * app's reverse-domain identifier (the package, and the future Android
 * application ID). Local, not Roaming: the games database can reach
 * 200 MB and must not follow the user between PCs. Never guessed from
 * anything else.
 */
object DataDir {
    const val PROPERTY = "aio64.dataDir"
    const val INSTALLED_NAME = "io.github.cigizeta.aio64"

    val path: Path by lazy {
        val dir = System.getProperty(PROPERTY)?.takeIf { it.isNotBlank() }?.let { Paths.get(it) }
            ?: localAppData().resolve(INSTALLED_NAME)
        Files.createDirectories(dir)
    }

    private fun localAppData(): Path =
        System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }?.let { Paths.get(it) }
            ?: Paths.get(System.getProperty("user.home"), "AppData", "Local")
}
