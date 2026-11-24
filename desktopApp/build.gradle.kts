import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    jvmToolchain(25)
}

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    // The Settings dialog lives here (it needs the Windows file picker).
    implementation(libs.compose.material3)
}

// The icon lives once, in the repository's assets/ folder; the window loads
// aio64-icon.svg from the classpath as its icon. Its declared size is 512
// so that Windows only ever scales it down for the taskbar, staying sharp.
sourceSets.main { resources.srcDir(rootProject.layout.projectDirectory.dir("assets")) }

// In development the app keeps its data in the repository's gitignored
// data/ folder; an installed copy, started without this property, uses
// %LOCALAPPDATA%\Mentes. Only the run task sets it, never the package.
val devDataDir: String = rootProject.layout.projectDirectory.dir("data").asFile.absolutePath
tasks.withType<JavaExec>().configureEach {
    if (name == "run") systemProperty("mentes.dataDir", devDataDir)
}

// The master database, built offline while the app is closed. Resumable:
// running the same command again continues where it stopped. Files are
// given on the command line, e.g.
//   ./gradlew :desktopApp:buildMaster --args="games.pgn.zst"
// (the task appends the mode, build or append, after them).
listOf("buildMaster" to "build", "appendMaster" to "append").forEach { (taskName, mode) ->
    tasks.register<JavaExec>(taskName) {
        group = "mentes"
        description = "${mode.replaceFirstChar { it.uppercase() }} the master database from PGN files (resumable)."
        classpath = sourceSets["main"].runtimeClasspath
        mainClass = "io.github.cigizeta.mentes.games.MasterBuildKt"
        systemProperty("mentes.dataDir", devDataDir)
        jvmArgs("--enable-native-access=ALL-UNNAMED", "-Xmx2g")
        argumentProviders += CommandLineArgumentProvider { listOf(mode) }
    }
}

compose.desktop {
    application {
        mainClass = "io.github.cigizeta.mentes.MainKt"
        // JNA (Credential Manager) loads native code; see shared/build.gradle.kts.
        jvmArgs += listOf("--enable-native-access=ALL-UNNAMED")

        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.Msi, TargetFormat.Dmg)
            packageName = "mentes"
            packageVersion = project.version.toString()
        }
    }
}
