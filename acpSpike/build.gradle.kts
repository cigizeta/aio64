// Throwaway feasibility spike: talk to Claude through ACP using the
// developer's claude.ai subscription. Delete once the question is settled.

plugins {
    alias(libs.plugins.kotlinJvm)
    application
}

kotlin {
    jvmToolchain(25)
}

dependencies {
    implementation(libs.acp)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    runtimeOnly(libs.slf4j.simple)
}

application {
    mainClass = "io.github.cigizeta.mentes.acpspike.MainKt"
}
