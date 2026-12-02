rootProject.name = "aio64"

pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        google()
    }
}

plugins {
    // Lets Gradle download the JDK required by the toolchain and by the
    // daemon JVM criteria, so the build never depends on the system JDK.
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        mavenCentral()
        google()
    }
}

include(":shared")
include(":desktopApp")
include(":androidApp")
include(":iconGen")
include(":bookGen")
