// A tool, never shipped: counts the moves of a PGN collection and writes the opening books into the
// book folder (never committed):
//   ./gradlew :bookGen:run --args="'<PGN file>' --min-games 10"
// The book folder is `aio64.bookDir` in the gitignored local.properties.
import java.util.Properties

plugins {
    alias(libs.plugins.kotlinJvm)
    application
}

kotlin {
    jvmToolchain(25)
}

dependencies {
    implementation(project(":shared"))
    // Compressed collections, read as they are: .zst (BSD-2-Clause), .7z and .bz2 (Apache-2.0),
    // .xz and what .7z is usually made with (0BSD). In this tool only, never in the app.
    implementation(libs.zstd.jni)
    implementation(libs.commons.compress)
    implementation(libs.xz)
    testImplementation(kotlin("test"))
}

application {
    mainClass = "io.github.cigizeta.aio64.bookgen.MainKt"
    // zstd-jni loads native code; Java 25 warns unless that is allowed.
    applicationDefaultJvmArgs = listOf("--enable-native-access=ALL-UNNAMED")
}

// A plain string, so the configuration cache can store it. local.properties is read through
// providers.fileContents, so that editing it invalidates the configuration cache.
val bookDir: String = providers.fileContents(rootProject.layout.projectDirectory.file("local.properties"))
    .asText.orNull
    ?.let { text -> Properties().apply { load(text.reader()) }.getProperty("aio64.bookDir") }
    .orEmpty()

tasks.named<JavaExec>("run") {
    systemProperty("aio64.bookDir", bookDir)
    // A relative path to the PGN file starts where the command is typed.
    workingDir = rootProject.projectDir
}

// The openings' names by position, for the Android app (its build runs this).
val openingsDir = layout.buildDirectory.dir("openings")
tasks.register<JavaExec>("openingNames") {
    description = "Works out the position of every named opening, for the Android app."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass = "io.github.cigizeta.aio64.bookgen.OpeningNames"
    javaLauncher = javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(25) }
    outputs.dir(openingsDir)
    args(openingsDir.get().asFile.absolutePath)
}

tasks.withType<Test>().configureEach {
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}
