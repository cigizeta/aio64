import java.net.URI
import java.security.MessageDigest
import javax.inject.Inject
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

/**
 * Downloads the official Stockfish release for Android (ARM, 64 bit), checks
 * its SHA-256, and extracts its one executable as `arm64-v8a/libstockfish.so`
 * under [outputDir], a jniLibs folder. Since Android 10 an app may not run an
 * executable from its own storage, but may from its native library folder,
 * where Android puts a jniLibs file at install. Up to date (no download)
 * while the URL, the checksum and the output are unchanged.
 */
abstract class FetchStockfishAndroid : DefaultTask() {
    @get:Input abstract val url: Property<String>

    /** Empty until pinned: the task then fails and prints the actual checksum to pin. */
    @get:Input abstract val sha256: Property<String>

    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @get:Inject abstract val archives: ArchiveOperations

    @get:Inject abstract val files: FileSystemOperations

    @TaskAction
    fun fetch() {
        val bytes = URI(url.get()).toURL().openStream().use { it.readBytes() }
        val actual = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        val expected = sha256.get().lowercase()
        if (actual != expected) {
            throw GradleException(
                if (expected.isEmpty()) "Stockfish for Android's checksum is not pinned yet. SHA-256 of ${url.get()}: $actual"
                else "Stockfish for Android does not match the pinned checksum.\n  expected $expected\n  actual   $actual",
            )
        }
        // The archive also holds the sources and the licence; only the
        // executable is kept.
        val archive = temporaryDir.resolve("stockfish.tar.gz").apply { writeBytes(bytes) }
        val out = outputDir.get().asFile
        files.delete { delete(out) }
        files.copy {
            from(archives.tarTree(archive)) {
                include("**/stockfish-android-arm64-universal")
                eachFile { path = "arm64-v8a/libstockfish.so" }
            }
            includeEmptyDirs = false
            into(out)
        }
        if (!out.resolve("arm64-v8a/libstockfish.so").isFile) {
            throw GradleException("No stockfish-android-arm64-universal in the archive.")
        }
    }
}

// The pinned engine for Android: official Stockfish 19 (tag sf_19), GPLv3, the
// same release as the Windows one; source at
// https://github.com/official-stockfish/Stockfish/tree/sf_19.
val fetchStockfishAndroid = tasks.register<FetchStockfishAndroid>("fetchStockfishAndroid") {
    description = "Downloads the pinned official Stockfish for Android and checks its SHA-256."
    url = "https://github.com/official-stockfish/Stockfish/releases/download/sf_19/stockfish-android-arm64-universal.tar.gz"
    sha256 = "ebb24051aa4a222b4daaf049b882ecf1163d370c128fe02316602643f4d5e426"
    outputDir = layout.buildDirectory.dir("stockfish/jniLibs")
}

// The engine goes into the APK as a native library (see FetchStockfishAndroid).
androidComponents {
    onVariants { variant ->
        variant.sources.jniLibs?.addGeneratedSourceDirectory(fetchStockfishAndroid, FetchStockfishAndroid::outputDir)
    }
}

// versionCode from the CalVer version YY.MM.N: YY * 10000 + MM * 100 + N, so 26.12.0 is 261200.
// Android refuses to install a lower versionCode over a higher one, so it must only grow.
val calVer = Regex("""([1-9]\d)\.([1-9]|1[0-2])\.(0|[1-9]\d?)""")
val (calYear, calMonth, calRelease) =
    (calVer.matchEntire(project.version.toString()) ?: error("version ${project.version} is not YY.MM.N"))
        .destructured

android {
    namespace = "io.github.cigizeta.aio64"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "io.github.cigizeta.aio64"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionName = project.version.toString()
        versionCode = calYear.toInt() * 10000 + calMonth.toInt() * 100 + calRelease.toInt()
    }

    // Native libraries extracted at install, so Stockfish is a real file in
    // nativeLibraryDir that can be run (not only mapped from the APK).
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }

    // Android's dexer does not accept Java 25 class files.
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.androidx.activity.compose)
}
