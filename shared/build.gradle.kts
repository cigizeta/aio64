plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

// JNA (Credential Manager) loads native code; Java 25 warns unless allowed,
// and a future release will refuse.
tasks.withType<Test>().configureEach {
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}

kotlin {
    jvmToolchain(25)

    jvm()

    sourceSets {
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
            // Explain answers are Markdown (Apache-2.0).
            implementation(libs.markdown.renderer.m3)
        }
        jvmMain.dependencies {
            implementation(libs.ktor.client.java)
            implementation(libs.jna)
        }
        jvmTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
