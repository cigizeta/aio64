// A precomputation tool, never shipped: evaluates the positions of the openings files with the
// pinned Stockfish and writes Aio64's engine book into the book folder (never committed). Run on
// the developer's machine, for as long as it takes:
//   ./gradlew :bookGen:run --args="<book version>"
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
    testImplementation(kotlin("test"))
}

application {
    mainClass = "io.github.cigizeta.aio64.bookgen.MainKt"
}

// Plain strings, so the configuration cache can store them. local.properties is read through
// providers.fileContents, so that editing it invalidates the configuration cache.
val bookDir: String = providers.fileContents(rootProject.layout.projectDirectory.file("local.properties"))
    .asText.orNull
    ?.let { text -> Properties().apply { load(text.reader()) }.getProperty("aio64.bookDir") }
    .orEmpty()
val stockfishExe: String =
    rootProject.layout.buildDirectory.file("stockfish/appResources/windows/stockfish.exe").get().asFile.absolutePath

tasks.named<JavaExec>("run") {
    dependsOn(":fetchStockfish")
    systemProperty("aio64.bookDir", bookDir)
    systemProperty("aio64.stockfish", stockfishExe)
}

tasks.withType<Test>().configureEach {
    dependsOn(":fetchStockfish")
    systemProperty("aio64.stockfish", stockfishExe)
}
