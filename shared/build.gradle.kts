import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKmpLibrary)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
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
        // The group declared above has no accessor of its own.
        matching { it.name == "jvmAndAndroidMain" }.configureEach {
            dependencies {
                // Reads and cleans the Wikibook's HTML (MIT).
                implementation(libs.jsoup)
            }
        }
        androidMain.dependencies {
            // Ktor's engine for Explain (Apache-2.0): Android has no
            // java.net.http, which the desktop's engine needs.
            implementation(libs.ktor.client.okhttp)
        }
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
