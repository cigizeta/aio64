import java.net.URI
import java.security.MessageDigest
import java.util.Properties
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

plugins {
    alias(libs.plugins.kotlinJvm) apply false
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.kotlinSerialization) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidKmpLibrary) apply false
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

/**
 * Makes sure an Android device is ready for adb, without Android Studio. With [anyDevice] false
 * (the `emulator` task) that is an emulator; with true (for `androidRun`) a connected phone will
 * do too, and the emulator starts only when nothing is connected. The emulator starts detached
 * on port 5554 (so its serial is known), logs to build/emulator.log, and the task returns once
 * Android has finished booting. Safe to run again: a running device is reused.
 */
abstract class EnsureDevice : DefaultTask() {
    /** The Android SDK: sdk.dir from local.properties, else ANDROID_HOME. Empty when neither. */
    @get:Input abstract val sdkDir: Property<String>

    /** The AVD to start: -Pavd, else aio64.avd from local.properties, else the only one. */
    @get:Input abstract val avd: Property<String>

    @get:Input abstract val anyDevice: Property<Boolean>

    @get:Internal abstract val logFile: RegularFileProperty

    @TaskAction
    fun ensure() {
        val sdk = sdkDir.get().ifBlank {
            throw GradleException("No Android SDK: set sdk.dir in local.properties or ANDROID_HOME.")
        }
        val exe = if (System.getProperty("os.name").startsWith("Windows")) ".exe" else ""
        val adb = File(sdk, "platform-tools/adb$exe").path
        val emulator = File(sdk, "emulator/emulator$exe").path

        run(adb, "start-server")
        val devices = devices(adb)
        val ready = devices.filter { it.second == "device" }
        val wanted = if (anyDevice.get()) ready else ready.filter { it.first.startsWith("emulator-") }
        if (wanted.isNotEmpty()) {
            logger.lifecycle("Already connected: ${wanted.joinToString { it.first }}")
            return
        }
        devices.filter { it.second == "unauthorized" }.forEach {
            logger.lifecycle("${it.first} is unauthorized: allow USB debugging on its screen.")
        }

        // Checked before starting, so a wrong name fails at once.
        val avds = run(emulator, "-list-avds").lines().map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("INFO") && !it.startsWith("WARNING") && !it.startsWith("ERROR") }
        val requested = avd.get()
        val name = when {
            requested.isNotBlank() -> requested.takeIf { it in avds }
                ?: throw GradleException("No AVD named $requested. Installed: ${avds.joinToString()}")
            avds.size == 1 -> avds.single()
            else -> throw GradleException(
                "Choose an AVD with aio64.avd=<name> in local.properties (or -Pavd=<name>). " +
                    "Installed: ${avds.joinToString().ifEmpty { "none" }}",
            )
        }

        val log = logFile.get().asFile.apply { parentFile.mkdirs() }
        logger.lifecycle("Starting $name (log: build/emulator.log)")
        val process = ProcessBuilder(emulator, "-avd", name, "-port", "5554")
            .redirectErrorStream(true)
            .redirectOutput(log)
            .start()

        // No adb wait-for-device: it has no timeout of its own.
        val serial = "emulator-5554"
        val deadline = System.currentTimeMillis() + 180_000
        var warned = false
        while (System.currentTimeMillis() < deadline) {
            if (!process.isAlive) throw GradleException("The emulator stopped.\n" + tail(log))
            val state = devices(adb).firstOrNull { it.first == serial }?.second
            if (state == "unauthorized" && !warned) {
                logger.lifecycle("$serial is unauthorized: tap Allow (with Always allow) on its screen.")
                warned = true
            }
            if (state == "device" && run(adb, "-s", serial, "shell", "getprop", "sys.boot_completed").trim() == "1") {
                logger.lifecycle("$serial ready")
                return
            }
            Thread.sleep(2000)
        }
        throw GradleException("$name did not finish booting in 180 s.\n" + tail(log))
    }

    /** adb's devices as (serial, state) pairs. */
    private fun devices(adb: String): List<Pair<String, String>> =
        run(adb, "devices").lines().drop(1).mapNotNull { line ->
            val parts = line.trim().split(Regex("""\s+"""))
            if (parts.size >= 2) parts[0] to parts[1] else null
        }

    private fun run(vararg command: String): String {
        val process = ProcessBuilder(*command).redirectErrorStream(true).start()
        val out = process.inputStream.bufferedReader().readText()
        process.waitFor(60, TimeUnit.SECONDS)
        return out
    }

    private fun tail(log: File): String =
        if (log.isFile) log.readLines().takeLast(20).joinToString("\n") else "(no log)"
}

// Read through providers, so that editing local.properties invalidates the configuration cache.
val localProps: Properties = Properties().apply {
    providers.fileContents(layout.projectDirectory.file("local.properties")).asText.orNull?.let { load(it.reader()) }
}
val androidSdk: String = localProps.getProperty("sdk.dir")
    ?: providers.environmentVariable("ANDROID_HOME").orNull
    ?: ""
val chosenAvd: String = providers.gradleProperty("avd").orNull ?: localProps.getProperty("aio64.avd") ?: ""

tasks.register<EnsureDevice>("emulator") {
    group = "android"
    description = "Starts the Android emulator (aio64.avd or -Pavd) and waits until it has booted."
    sdkDir = androidSdk
    avd = chosenAvd
    anyDevice = false
    logFile = layout.buildDirectory.file("emulator.log")
}

val androidDevice = tasks.register<EnsureDevice>("androidDevice") {
    description = "Makes sure a device is connected: the phone if plugged in, else the emulator."
    sdkDir = androidSdk
    avd = chosenAvd
    anyDevice = true
    logFile = layout.buildDirectory.file("emulator.log")
}

/** Opens the installed app on every connected device. */
abstract class LaunchApp : DefaultTask() {
    @get:Input abstract val sdkDir: Property<String>
    @get:Input abstract val component: Property<String>

    @TaskAction
    fun launch() {
        val exe = if (System.getProperty("os.name").startsWith("Windows")) ".exe" else ""
        val adb = File(sdkDir.get(), "platform-tools/adb$exe").path
        val serials = ProcessBuilder(adb, "devices").redirectErrorStream(true).start()
            .inputStream.bufferedReader().readLines().drop(1)
            .map { it.trim().split(Regex("""\s+""")) }
            .filter { it.size >= 2 && it[1] == "device" }
            .map { it[0] }
        serials.forEach { serial ->
            val process = ProcessBuilder(adb, "-s", serial, "shell", "am", "start", "-n", component.get())
                .redirectErrorStream(true).start()
            process.inputStream.bufferedReader().readText()
            process.waitFor(60, TimeUnit.SECONDS)
            logger.lifecycle("Launched on $serial")
        }
    }
}

tasks.register<LaunchApp>("androidRun") {
    group = "android"
    description = "Installs Aio64 on the phone if connected, else on the emulator, and opens it."
    sdkDir = androidSdk
    component = "io.github.cigizeta.aio64/.MainActivity"
    dependsOn(androidDevice, ":androidApp:installDebug")
}

// The device must be up before the APK is installed.
project(":androidApp").tasks.matching { it.name == "installDebug" }.configureEach {
    mustRunAfter(androidDevice)
}
