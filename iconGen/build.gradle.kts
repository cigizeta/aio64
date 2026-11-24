// A build-time tool, never shipped: renders assets/aio64-icon.svg into the .ico the Windows
// installer needs, so the SVG stays the only source and no raster file is committed.
// It uses Skia through Compose's desktop runtime, already part of the build: no new dependency.
plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    jvmToolchain(25)
}

dependencies {
    implementation(compose.desktop.currentOs)
}
