plugins {
    alias(libs.plugins.kotlinMultiplatform)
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
        jvmMain.dependencies {
            implementation(libs.ktor.client.java)
            implementation(libs.jna)
            // Account and master databases (Apache-2.0).
            implementation(libs.sqlite.jdbc)
            // Reading .pgn.zst for the master database (BSD-2-Clause).
            implementation(libs.zstd.jni)
            // sqlite-jdbc and Ktor log through SLF4J, which warns at startup
            // when no logger is present; this one discards everything (MIT).
            runtimeOnly(libs.slf4j.nop)
        }
        jvmTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
