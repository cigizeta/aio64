package io.github.cigizeta.aio64

/**
 * Which Aio64 this is on Windows: the release, or the dev build that
 * `./gradlew :desktopApp:run` and the packaged dev exe start with
 * `-Daio64.channel=dev`. Each has its own identity (the AppUserModelID the
 * toasts show under, the URL scheme, the scheduled task), so both can be
 * installed side by side. Without the property it is the release: the safe
 * default for anything shipped.
 */
object Channel {
    const val RELEASE_ID = "io.github.cigizeta.aio64"

    val dev: Boolean = System.getProperty("aio64.channel") == "dev"

    /** The reverse-domain identity: the AppUserModelID, scheme and task. */
    val id: String = if (dev) "$RELEASE_ID.dev" else RELEASE_ID

    /** The toasts' header and the window's title. */
    val name: String = if (dev) "Aio64 (dev)" else "Aio64"
}
