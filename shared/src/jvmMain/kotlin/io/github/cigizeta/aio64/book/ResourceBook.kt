package io.github.cigizeta.aio64.book

/**
 * The book embedded in this build, the classpath resource
 * `/book/aio64-book.bin` (copied in by the build from the book folder,
 * after checking its pinned SHA-256). A build made without the book folder
 * has no such resource: then [NoBook].
 */
object ResourceBook {
    const val RESOURCE = "/book/aio64-book.bin"

    /** Loaded once; a damaged book counts as none. */
    val service: BookService by lazy {
        val bytes = ResourceBook::class.java.getResourceAsStream(RESOURCE)?.use { it.readBytes() }
            ?: return@lazy NoBook
        try {
            BytesBook(bytes)
        } catch (_: BookFormatException) {
            NoBook
        }
    }
}
