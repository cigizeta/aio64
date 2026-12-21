package io.github.cigizeta.aio64.book

import io.github.cigizeta.aio64.AppFiles

/**
 * The book of games embedded in this build, `book/aio64-book.a64`, copied in
 * by the build from the book folder.
 */
object ResourceBook {
    /** Null when the build has none. Read whole on first use (a few
     * megabytes), so not on the UI's thread. A damaged book counts as none. */
    val book: GameBook? by lazy {
        val bytes = AppFiles.open("book/aio64-book.a64")?.use { it.readBytes() }
        try {
            bytes?.let(::GameBook)
        } catch (_: BookFormatException) {
            null
        }
    }
}
