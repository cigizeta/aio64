package io.github.cigizeta.aio64.settings

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * The folder holding Aio64's data. The Gradle tasks pass the repository's
 * data/ folder as the `aio64.dataDir` property; without it (an installed
 * copy) it is %LOCALAPPDATA%\Aio64. Never guessed from anything else.
 */
object DataDir {
    const val PROPERTY = "aio64.dataDir"

    val path: Path by lazy {
        val dir = System.getProperty(PROPERTY)?.takeIf { it.isNotBlank() }?.let { Paths.get(it) }
            ?: localAppData().resolve("Aio64")
        Files.createDirectories(dir)
    }

    private fun localAppData(): Path =
        System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }?.let { Paths.get(it) }
            ?: Paths.get(System.getProperty("user.home"), "AppData", "Local")
}
