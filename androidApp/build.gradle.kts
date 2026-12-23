import java.net.URI
import java.security.MessageDigest
import java.util.Properties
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
// https://github.com/official-stockfish/Stockfish/tree/sf_19. A new version changes
// About's STOCKFISH_TAG too.
val fetchStockfishAndroid = tasks.register<FetchStockfishAndroid>("fetchStockfishAndroid") {
    description = "Downloads the pinned official Stockfish for Android and checks its SHA-256."
    url = "https://github.com/official-stockfish/Stockfish/releases/download/sf_19/stockfish-android-arm64-universal.tar.gz"
    sha256 = "ebb24051aa4a222b4daaf049b882ecf1163d370c128fe02316602643f4d5e426"
    outputDir = layout.buildDirectory.dir("stockfish/jniLibs")
}

/** Gathers the data files the shared code reads (AppFiles) into one folder, for the APK's assets. */
abstract class GatherAssets : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val source: ConfigurableFileCollection

    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @get:Inject abstract val fileSystem: FileSystemOperations

    @TaskAction
    fun gather() {
        fileSystem.sync {
            from(source)
            into(outputDir)
        }
    }
}

// The openings' names (worked out by :bookGen), and the Explorer's book when local.properties names one (copyBook in the
// root build). As assets, not classpath resources as on the desktop: a generated resources folder
// is ignored by the Android build (seen with AGP 9.5.0), without a word.
val dataFiles = files(
    files(rootProject.layout.projectDirectory.dir("bookGen/build/openings")).builtBy(":bookGen:openingNames"),
    files(rootProject.layout.buildDirectory.dir("book")).builtBy(":copyBook"),
)
val gatherAssets = tasks.register<GatherAssets>("gatherAssets") {
    description = "Gathers the openings' names and the Explorer's book for the APK."
    source.from(dataFiles)
    outputDir = layout.buildDirectory.dir("dataFiles")
}

// The engine goes into the APK as a native library (see FetchStockfishAndroid).
androidComponents {
    onVariants { variant ->
        variant.sources.jniLibs?.addGeneratedSourceDirectory(fetchStockfishAndroid, FetchStockfishAndroid::outputDir)
        variant.sources.assets?.addGeneratedSourceDirectory(gatherAssets, GatherAssets::outputDir)
    }
}

// An optional personal signing key, named in the gitignored local.properties. Android installs an
// update only over an app signed with the same key, and the default debug key differs per
// computer; with a personal key no update needs an uninstall, which would delete the saved trees.
// Read through providers, so that editing local.properties invalidates the configuration cache.
val localProps = Properties().apply {
    providers.fileContents(rootProject.layout.projectDirectory.file("local.properties")).asText.orNull?.let { load(it.reader()) }
}
val signingNames = listOf("aio64.keystore", "aio64.keystore.password", "aio64.key.alias", "aio64.key.password")
val signingValues: List<String> = signingNames.mapNotNull { name -> localProps.getProperty(name)?.takeIf { it.isNotBlank() } }
// Half a configuration would silently sign with the debug key.
if (signingValues.isNotEmpty() && signingValues.size < signingNames.size) {
    throw GradleException("The signing key in local.properties needs all of: ${signingNames.joinToString()}.")
}

android {
    if (signingValues.isNotEmpty()) {
        val (keystore, keystorePassword, alias, aliasPassword) = signingValues
        val personal = signingConfigs.create("personal") {
            storeFile = rootProject.file(keystore)
            storePassword = keystorePassword
            keyAlias = alias
            keyPassword = aliasPassword
        }
        buildTypes.getByName("debug") { signingConfig = personal }
    }

    namespace = "io.github.cigizeta.aio64"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "io.github.cigizeta.aio64"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionName = project.version.toString()
        // Frozen like the version. Not 1: Android refuses to install a lower versionCode over a
        // higher one, and 261200 is what the last calendar version (26.12.0) installed.
        versionCode = 261200
    }

    // Native libraries extracted at install, so Stockfish is a real file in
    // nativeLibraryDir that can be run (not only mapped from the APK).
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
        // OSGi metadata, useless on Android: several libraries ship it at
        // the same path, which would stop the build.
        resources {
            excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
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
    // The daily games sync in the background (Apache-2.0).
    implementation(libs.androidx.work.runtime)
}
