import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    jvmToolchain(25)
}

// The build-time icon renderer (the iconGen module), run below; never part of the app.
val iconGen: Configuration = configurations.create("iconGen")

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    // The Settings screen lives here.
    implementation(libs.compose.material3)
    iconGen(project(":iconGen"))
}

// The installer's .ico, rendered from assets/aio64-icon.svg at build time, never committed.
val iconSvg = rootProject.layout.projectDirectory.file("assets/aio64-icon.svg")
val iconsDir = layout.buildDirectory.dir("generated/icons")
val generateIcons = tasks.register<JavaExec>("generateIcons") {
    description = "Renders aio64.ico from the icon SVG."
    classpath = iconGen
    mainClass = "io.github.cigizeta.aio64.icongen.MainKt"
    javaLauncher = javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(25) }
    // Skia loads its native library; Java 25 warns unless that is allowed.
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    inputs.file(iconSvg)
    outputs.dir(iconsDir)
    // Plain strings: a lambda reading the script's variables would capture the script object,
    // which the configuration cache cannot store.
    args(iconSvg.asFile.absolutePath, iconsDir.get().asFile.absolutePath)
}

// The icon lives once, in the repository's assets/ folder; the window loads
// aio64-icon.svg from the classpath and renders it at 256 pixels (Main.kt),
// so Windows only ever scales it down for the taskbar, staying sharp.
sourceSets.main { resources.srcDir(rootProject.layout.projectDirectory.dir("assets")) }

// In development the app keeps its data in the repository's gitignored
// data/ folder; an installed copy, started without this property, uses
// %LOCALAPPDATA%\Aio64. Only the run task sets it, never the package.
val devDataDir: String = rootProject.layout.projectDirectory.dir("data").asFile.absolutePath
tasks.withType<JavaExec>().configureEach {
    if (name == "run") systemProperty("aio64.dataDir", devDataDir)
}

// The master database, built offline while the app is closed. Resumable:
// running the same command again continues where it stopped. Files are
// given on the command line, e.g.
//   ./gradlew :desktopApp:buildMaster --args="games.pgn.zst"
// (the task appends the mode, build or append, after them).
listOf("buildMaster" to "build", "appendMaster" to "append").forEach { (taskName, mode) ->
    tasks.register<JavaExec>(taskName) {
        group = "aio64"
        description = "${mode.replaceFirstChar { it.uppercase() }} the master database from PGN files (resumable)."
        classpath = sourceSets["main"].runtimeClasspath
        mainClass = "io.github.cigizeta.aio64.games.MasterBuildKt"
        systemProperty("aio64.dataDir", devDataDir)
        jvmArgs("--enable-native-access=ALL-UNNAMED", "-Xmx2g")
        argumentProviders += CommandLineArgumentProvider { listOf(mode) }
    }
}

compose.desktop {
    application {
        mainClass = "io.github.cigizeta.aio64.MainKt"
        // JNA (Credential Manager) loads native code; see shared/build.gradle.kts.
        jvmArgs += listOf("--enable-native-access=ALL-UNNAMED")

        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.Msi, TargetFormat.Dmg)
            packageName = "Aio64"
            packageVersion = project.version.toString()
            // The bundled Stockfish (fetchStockfish in the root build), as an app
            // resource: windows/stockfish.exe lands in the app's resources folder,
            // found at run time through compose.application.resources.dir, both
            // under `run` and in the installed app.
            appResourcesRootDir.set(rootProject.layout.buildDirectory.dir("stockfish/appResources"))
            // jpackage needs an .ico; generateIcons renders it from aio64-icon.svg.
            windows {
                iconFile.set(iconsDir.map { it.file("aio64.ico") })
            }
        }
    }
}

// Every task that packages the app needs the .ico first.
tasks.matching { it.name == "createDistributable" || it.name.startsWith("package") }
    .configureEach { dependsOn(generateIcons) }

// Every task that runs or packages the app needs the engine first.
tasks.matching {
    it.name == "run" || it.name.startsWith("prepareAppResources") ||
        it.name == "createDistributable" || it.name.startsWith("package")
}.configureEach { dependsOn(":fetchStockfish") }
