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
// The MSI dialogs' banner and background, from the same SVG; apart from iconsDir, which is on the
// app's classpath, where they have no use.
val msiArtDir = layout.buildDirectory.dir("generated/msi")
val generateIcons = tasks.register<JavaExec>("generateIcons") {
    description = "Renders aio64.ico and the MSI dialogs' artwork from the icon SVG."
    classpath = iconGen
    mainClass = "io.github.cigizeta.aio64.icongen.MainKt"
    javaLauncher = javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(25) }
    // Skia loads its native library; Java 25 warns unless that is allowed.
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    inputs.file(iconSvg)
    outputs.dir(iconsDir)
    outputs.dir(msiArtDir)
    // Plain strings: a lambda reading the script's variables would capture the script object,
    // which the configuration cache cannot store.
    args(iconSvg.asFile.absolutePath, iconsDir.get().asFile.absolutePath, msiArtDir.get().asFile.absolutePath)
}

// The icon lives once, in the repository's assets/ folder; the window loads
// aio64-icon.svg from the classpath and renders it at 256 pixels (Main.kt),
// so Windows only ever scales it down for the taskbar, staying sharp.
// The Explorer's book, when local.properties names one (copyBook in the root build).
// The rendered aio64.ico is on the classpath too: the toasts' icon, which
// the app copies to the data folder, since Windows reads it from a file.
sourceSets.main {
    resources.srcDir(rootProject.layout.projectDirectory.dir("assets"))
    resources.srcDir(files(iconsDir).builtBy(generateIcons))
    resources.srcDir(files(rootProject.layout.buildDirectory.dir("book")).builtBy(":copyBook"))
}

// In development the app keeps its data in the repository's gitignored
// data/ folder; a release, started without this property, uses
// %LOCALAPPDATA%\io.github.cigizeta.aio64.
// Forward slashes: jpackage writes the jvmArgs into Aio64.exe's .cfg, whose
// launcher reads backslashes as escapes (as Alfiere found). Java takes either.
val devDataDir: String = rootProject.layout.projectDirectory.dir("data").asFile.absolutePath.replace('\\', '/')

// Two channels, as Alfiere's (Channel.kt). The dev build, the default, is
// `run` and the packaged dev exe alike: the repository's data/ folder and
// the dev identity (toasts, link, task), so both share one window, one
// token and one database. A release (`-Paio64.release`) has neither: its
// own data folder and identity, and its own build folder, so neither build
// overwrites the other.
val release: Boolean = providers.gradleProperty("aio64.release").isPresent

// A dev aid: one sample toast under the dev identity, to see how it looks.
tasks.register<JavaExec>("sampleToast") {
    description = "Shows one sample toast under Aio64 (dev)."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass = "io.github.cigizeta.aio64.MainKt"
    javaLauncher = javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(25) }
    jvmArgs("--enable-native-access=ALL-UNNAMED", "-Daio64.dataDir=$devDataDir", "-Daio64.channel=dev")
    args("--sample-toast")
}

compose.desktop {
    application {
        mainClass = "io.github.cigizeta.aio64.MainKt"
        // JNA (Credential Manager) loads native code; see shared/build.gradle.kts.
        jvmArgs += listOf("--enable-native-access=ALL-UNNAMED")
        // The version for the About dialog, from gradle.properties (under
        // `run` and in the installed app alike): never typed twice.
        jvmArgs += listOf("-Daio64.version=${project.version}")
        if (!release) jvmArgs += listOf("-Daio64.dataDir=$devDataDir", "-Daio64.channel=dev")

        nativeDistributions {
            outputBaseDir.set(layout.buildDirectory.dir(if (release) "release" else "compose/binaries"))
            targetFormats(TargetFormat.Deb, TargetFormat.Msi, TargetFormat.Dmg)
            packageName = "Aio64"
            packageVersion = project.version.toString()
            // Aio64.exe's "Company", which Windows shows as the publisher (Settings, Apps,
            // Startup); "Unknown" without it. The same name as the MSI's Manufacturer.
            vendor = "cigizeta"
            // The Lichess sign-in's short-lived loopback address (LichessSignIn):
            // not in the runtime jpackage trims down by default.
            modules("jdk.httpserver")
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

// The release MSI, from our own WiX source (msi/aio64.wxs) as Alfiere's,
// not Compose's packageMsi, which cannot run `Aio64.exe --uninstall` when
// Aio64 is removed. Needs WiX v7 on PATH (`dotnet tool install --global
// wix`), only for whoever builds a release, with its EULA accepted once by
// that person (`wix eula accept wix7`); the build never accepts it for them.
val msiVersion = project.version.toString()
val releaseAppDir = layout.buildDirectory.dir("release/main/app/Aio64")
val msiFile = layout.buildDirectory.file("release/msi/Aio64-$msiVersion.msi")
val wxsFile = layout.projectDirectory.file("msi/aio64.wxs")
// Not "packageReleaseMsi": Compose has a task of that name (its ProGuard
// build's MSI).
tasks.register<Exec>("packageWixMsi") {
    description = "Builds the release MSI with WiX; run with -Paio64.release."
    group = "distribution"
    dependsOn("createDistributable", generateIcons)
    inputs.file(wxsFile)
    inputs.dir(releaseAppDir)
    inputs.dir(msiArtDir)
    outputs.file(msiFile)
    val isRelease = release
    doFirst {
        if (!isRelease) throw GradleException("packageWixMsi needs -Paio64.release: a dev build must never become an MSI.")
    }
    commandLine(
        "wix.exe", "build",
        "-arch", "x64",
        // The installer's dialogs; added once with `wix extension add -g WixToolset.UI.wixext/<wix version>`.
        "-ext", "WixToolset.UI.wixext",
        "-d", "Version=$msiVersion",
        "-d", "SourceDir=${releaseAppDir.get().asFile.absolutePath}",
        "-d", "Icon=${iconsDir.get().file("aio64.ico").asFile.absolutePath}",
        "-d", "Banner=${msiArtDir.get().file("banner.bmp").asFile.absolutePath}",
        "-d", "Dialog=${msiArtDir.get().file("dialog.bmp").asFile.absolutePath}",
        "-o", msiFile.get().asFile.absolutePath,
        wxsFile.asFile.absolutePath,
    )
}
