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

// In development the app keeps its data in the repository's gitignored
// data/ folder; an installed copy, started without this property, uses
// %LOCALAPPDATA%\Mentes. Only the run task sets it, never the package.
val devDataDir: String = rootProject.layout.projectDirectory.dir("data").asFile.absolutePath
tasks.withType<JavaExec>().configureEach {
    if (name == "run") systemProperty("mentes.dataDir", devDataDir)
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
