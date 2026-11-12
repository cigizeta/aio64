package io.github.cigizeta.mentes.settings

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * The folder holding Mentes's data. The Gradle tasks pass the repository's
 * data/ folder as the `mentes.dataDir` property; without it (an installed
 * copy) it is %LOCALAPPDATA%\Mentes. Never guessed from anything else.
 */
object DataDir {
    const val PROPERTY = "mentes.dataDir"

    val path: Path by lazy {
        val dir = System.getProperty(PROPERTY)?.takeIf { it.isNotBlank() }?.let { Paths.get(it) }
            ?: localAppData().resolve("Mentes")
        Files.createDirectories(dir)
    }

    private fun localAppData(): Path =
        System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }?.let { Paths.get(it) }
            ?: Paths.get(System.getProperty("user.home"), "AppData", "Local")
}
