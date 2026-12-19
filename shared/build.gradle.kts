import java.security.MessageDigest
import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKmpLibrary)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

/**
 * Copies the pinned engine book from the book folder into the app's resources
 * (book/aio64-book.bin), after checking its SHA-256. Without a book folder or
 * without a pinned checksum, nothing is copied and the app runs without the
 * Explorer's Book source (someone building from source), and so it does when
 * the pinned book is missing; one that is different fails the build.
 */
abstract class CopyBook : DefaultTask() {
    @get:Input abstract val bookDir: Property<String>
    @get:Input abstract val version: Property<String>
    @get:Input abstract val sha256: Property<String>
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val out = outputDir.get().asFile.resolve("book")
        out.deleteRecursively()
        val expected = sha256.get().trim().lowercase()
        if (bookDir.get().isBlank() || expected.isEmpty()) {
            logger.warn("No engine book: " + if (expected.isEmpty()) "none pinned yet (aio64.book.sha256)." else "no aio64.bookDir in local.properties.")
            return
        }
        val name = "aio64-book-${version.get()}.bin"
        val source = File(bookDir.get(), name)
        // Only a warning: the folder also receives the books :bookGen makes, and need not hold this one.
        if (!source.isFile) {
            logger.warn("No engine book: $name is not in the book folder (aio64.bookDir).")
            return
        }
        val bytes = source.readBytes()
        val actual = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        if (actual != expected) {
            throw GradleException("$name does not match the pinned checksum.\n  expected $expected\n  actual   $actual")
        }
        out.mkdirs()
        out.resolve("aio64-book.bin").writeBytes(bytes)
    }
}

// Read through providers.fileContents, so that editing local.properties invalidates the
// configuration cache.
val localBookDir: String = providers.fileContents(rootProject.layout.projectDirectory.file("local.properties"))
    .asText.orNull
    ?.let { text -> Properties().apply { load(text.reader()) }.getProperty("aio64.bookDir") }
    .orEmpty()
val copyBook = tasks.register<CopyBook>("copyBook") {
    description = "Copies the pinned engine book into the app's resources, after checking its SHA-256."
    bookDir = localBookDir
    version = providers.gradleProperty("aio64.book.version").orElse("1")
    sha256 = providers.gradleProperty("aio64.book.sha256").orElse("")
    outputDir = layout.buildDirectory.dir("generated/book")
}

// The bundled Stockfish, fetched by the root build; the engine test runs it.
// A plain string, so the configuration cache can store it.
val stockfishExe: String =
    rootProject.layout.buildDirectory.file("stockfish/appResources/windows/stockfish.exe").get().asFile.absolutePath

tasks.withType<Test>().configureEach {
    // JNA (Credential Manager) loads native code; Java 25 warns unless
    // allowed, and a future release will refuse.
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    dependsOn(":fetchStockfish")
    systemProperty("aio64.stockfish", stockfishExe)
}

kotlin {
    jvmToolchain(25)

    jvm()

    android {
        namespace = "io.github.cigizeta.aio64.shared"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
        // Android's dexer does not accept Java 25 class files.
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    // Plain JVM code both targets run (the engine process) goes in
    // jvmAndAndroidMain: Android is a JVM too, while commonMain stays free of
    // java.*. Declared as a group of the default hierarchy, which Kotlin
    // prefers to explicit dependsOn edges.
    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate {
        common {
            group("jvmAndAndroid") {
                withJvm()
                withCompilations { it.platformType == org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType.androidJvm }
            }
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
            // Explain answers are Markdown (Apache-2.0).
            implementation(libs.markdown.renderer.m3)
        }
        androidMain.dependencies {
            // Ktor's engine for Explain (Apache-2.0): Android has no
            // java.net.http, which the desktop's engine needs.
            implementation(libs.ktor.client.okhttp)
        }
        // The engine book, when the build has one (copyBook).
        jvmMain.get().resources.srcDir(copyBook)
        jvmMain.dependencies {
            implementation(libs.ktor.client.java)
            implementation(libs.jna)
            // Account databases (Apache-2.0).
            implementation(libs.sqlite.jdbc)
            // sqlite-jdbc and Ktor log through SLF4J, which warns at startup
            // when no logger is present; this one discards everything (MIT).
            runtimeOnly(libs.slf4j.nop)
        }
        jvmTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
