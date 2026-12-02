import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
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
