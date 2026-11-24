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
// %LOCALAPPDATA%\io.github.cigizeta.aio64. Only the run task sets it,
// never the package.
val devDataDir: String = rootProject.layout.projectDirectory.dir("data").asFile.absolutePath
tasks.withType<JavaExec>().configureEach {
    if (name == "run") systemProperty("aio64.dataDir", devDataDir)
}

// A release always carries the engine book: packaging fails without it (a plain
// build or `run` without the book folder still works, without the Book source).
// A plain string, so the configuration cache can store it.
val embeddedBook: String =
    project(":shared").layout.buildDirectory.file("generated/book/book/aio64-book.bin").get().asFile.absolutePath
val requireBook = tasks.register("requireBook") {
    description = "Fails unless the pinned engine book is embedded."
    dependsOn(":shared:copyBook")
    val book = embeddedBook
    doLast {
        if (!File(book).isFile) {
            throw GradleException(
                "A release needs the engine book: set aio64.bookDir in local.properties and pin " +
                    "aio64.book.version / aio64.book.sha256 in gradle.properties.",
            )
        }
    }
}

compose.desktop {
    application {
        mainClass = "io.github.cigizeta.aio64.MainKt"
        // JNA (Credential Manager) loads native code; see shared/build.gradle.kts.
        jvmArgs += listOf("--enable-native-access=ALL-UNNAMED")
        // The version for the About dialog, from gradle.properties (under
        // `run` and in the installed app alike): never typed twice.
        jvmArgs += listOf("-Daio64.version=${project.version}")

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

// Every task that packages the app needs the .ico and the engine book first.
tasks.matching { it.name == "createDistributable" || it.name.startsWith("package") }
    .configureEach { dependsOn(generateIcons, requireBook) }

// Every task that runs or packages the app needs the engine first.
tasks.matching {
    it.name == "run" || it.name.startsWith("prepareAppResources") ||
        it.name == "createDistributable" || it.name.startsWith("package")
}.configureEach { dependsOn(":fetchStockfish") }
