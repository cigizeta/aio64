package io.github.cigizeta.mentes

import io.github.cigizeta.mentes.engine.EngineException
import io.github.cigizeta.mentes.engine.EngineProcess
import java.io.File
import java.nio.file.Path

/** An engine found on this PC: the name it reports and its executable. */
data class FoundEngine(val name: String, val path: String)

/**
 * Finds UCI engines on this PC so the user picks one from a list instead of
 * navigating folders (%LOCALAPPDATA%, where winget installs, is hidden in
 * Explorer). Only files named like a known engine are started, never an
 * arbitrary .exe; each is checked by a real UCI handshake. Slow (starts
 * processes): call off the UI thread.
 */
object EngineFinder {
    private val KNOWN = listOf(
        "stockfish", "lc0", "berserk", "ethereal", "rubichess", "koivisto", "seer",
        "obsidian", "caissa", "alexandria", "plentychess", "viridithas", "reckless",
        "komodo", "dragon", "torch", "igel", "clover", "stormphrax",
    )

    fun find(): List<FoundEngine> {
        val seen = mutableSetOf<Path>()
        return candidates().mapNotNull { file ->
            val real = runCatching { file.toPath().toRealPath() }.getOrNull() ?: return@mapNotNull null
            if (!seen.add(real)) return@mapNotNull null
            check(file.absolutePath)
        }
    }

    /** The name the engine reports, or null if it does not start as UCI. */
    fun check(path: String): FoundEngine? = try {
        val engine = EngineProcess.start(path) { _, _ -> }
        val name = engine.name
        engine.close()
        FoundEngine(name, path)
    } catch (_: EngineException) {
        null
    }

    private fun candidates(): List<File> {
        val dirs = mutableListOf<File>()
        System.getenv("PATH").orEmpty().split(File.pathSeparator).filter { it.isNotBlank() }.forEach { dirs += File(it) }
        System.getenv("LOCALAPPDATA")?.let { local ->
            dirs += File(local, "Microsoft\\WinGet\\Links")
            // winget packages: <package>\ and <package>\<subfolder>\.
            File(local, "Microsoft\\WinGet\\Packages").listFiles { f -> f.isDirectory }.orEmpty().forEach { pkg ->
                dirs += pkg
                dirs += pkg.listFiles { f -> f.isDirectory }.orEmpty()
            }
        }
        listOfNotNull(System.getenv("ProgramFiles"), System.getenv("ProgramFiles(x86)")).forEach { pf ->
            File(pf).listFiles { f -> f.isDirectory && isKnown(f.name) }.orEmpty().forEach { dirs += it }
        }
        File(System.getProperty("user.home"), "Downloads").listFiles { f -> f.isDirectory && isKnown(f.name) }
            .orEmpty().forEach { dir ->
                dirs += dir
                dirs += dir.listFiles { f -> f.isDirectory }.orEmpty()
            }
        return dirs.distinct().flatMap { dir ->
            dir.listFiles { f -> f.isFile && f.name.endsWith(".exe", ignoreCase = true) && isKnown(f.name) }.orEmpty().toList()
        }
    }

    private fun isKnown(name: String): Boolean = name.lowercase().let { n -> KNOWN.any { n.startsWith(it) } }
}
