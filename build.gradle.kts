import java.net.URI
import java.security.MessageDigest
import java.util.zip.ZipInputStream

plugins {
    alias(libs.plugins.kotlinJvm) apply false
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.kotlinSerialization) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.composeCompiler) apply false
}

/**
 * Downloads an official Stockfish release archive, checks its SHA-256, and extracts the one
 * executable inside. The release binaries embed the network, so this file is the whole engine.
 * Up to date (no download) while the URL, the checksum and the extracted file are unchanged.
 */
abstract class FetchStockfish : DefaultTask() {
    @get:Input abstract val url: Property<String>

    /** Empty until pinned: the task then fails and prints the actual checksum to pin. */
    @get:Input abstract val sha256: Property<String>

    @get:OutputFile abstract val executable: RegularFileProperty

    @TaskAction
    fun fetch() {
        val bytes = URI(url.get()).toURL().openStream().use { it.readBytes() }
        val actual = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        val expected = sha256.get().lowercase()
        if (actual != expected) {
            throw GradleException(
                if (expected.isEmpty()) "Stockfish's checksum is not pinned yet. SHA-256 of ${url.get()}: $actual"
                else "Stockfish download does not match the pinned checksum.\n  expected $expected\n  actual   $actual",
            )
        }
        ZipInputStream(bytes.inputStream()).use { zip ->
            val exes = mutableListOf<String>()
            val out = executable.get().asFile
            out.parentFile.mkdirs()
            generateSequence { zip.nextEntry }.forEach { entry ->
                if (!entry.isDirectory && entry.name.endsWith(".exe", ignoreCase = true)) {
                    exes += entry.name
                    if (exes.size == 1) out.outputStream().use { zip.copyTo(it) }
                }
            }
            if (exes.size != 1) throw GradleException("Expected one .exe in the Stockfish archive, found: $exes")
        }
    }
}

// The pinned engine: official Stockfish 19 (tag sf_19, commit edb0d9db6731067ec50ce619ff372b463bc4dd5d),
// GPLv3, source at https://github.com/official-stockfish/Stockfish/tree/sf_19. Changing the
// version means a new Aio64 release. The file lands where Compose's app resources expect a
// Windows-only file (<root>/windows/), so `run` and the installer both carry it.
val stockfishAppResources = layout.buildDirectory.dir("stockfish/appResources")
tasks.register<FetchStockfish>("fetchStockfish") {
    description = "Downloads the pinned official Stockfish for Windows and checks its SHA-256."
    url = "https://github.com/official-stockfish/Stockfish/releases/download/sf_19/stockfish-windows-x86-64-universal.zip"
    sha256 = "3c8bf1f9ea66a09350a40df4f632288285ac206d99f33ab5842c408fc30b48a7"
    executable = stockfishAppResources.map { it.file("windows/stockfish.exe") }
}
