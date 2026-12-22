package io.github.cigizeta.aio64

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import io.github.cigizeta.aio64.settings.DataDir
import org.jetbrains.skia.Image
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

/**
 * Ask AI on the desktop: the AI websites in place of Android's apps, the
 * same seven (developer, 2026-12-22). A question goes to the clipboard and
 * the site opens in the browser; when the question is short enough and the
 * site reads one from its address ([prefill]), it is put there too, so the
 * chat opens filled in.
 */
object AiSites {
    /** One site: [home] opened as is; [prefill] its address with the
     * question appended, URL-encoded, or null if it reads none. */
    class Site(val id: String, val name: String, val home: String, val prefill: String?)

    // The addresses with a question are those the sites are known to read;
    // to be confirmed by use (see the Windows pass plan's open points).
    val all = listOf(
        Site("chatgpt", "ChatGPT", "https://chatgpt.com/", "https://chatgpt.com/?q="),
        Site("claude", "Claude", "https://claude.ai/new", "https://claude.ai/new?q="),
        Site("deepseek", "DeepSeek", "https://chat.deepseek.com/", null),
        Site("gemini", "Gemini", "https://gemini.google.com/app", null),
        Site("grok", "Grok", "https://grok.com/", "https://grok.com/?q="),
        Site("mistral", "Mistral", "https://chat.mistral.ai/chat", "https://chat.mistral.ai/chat?q="),
        Site("perplexity", "Perplexity", "https://www.perplexity.ai/", "https://www.perplexity.ai/search?q="),
    )

    /** An address every site and browser takes: longer ones may be cut
     * without a word. */
    const val MAX_ADDRESS = 2000

    /** The address to open for [question]: the site's with the question
     * when it fits in [MAX_ADDRESS], else its home (the question pasted). */
    fun address(site: Site, question: String): Pair<String, Shared> {
        val prefill = site.prefill ?: return site.home to Shared.Pasted
        val full = prefill + URLEncoder.encode(question, "UTF-8").replace("+", "%20")
        return if (full.length <= MAX_ADDRESS) full to Shared.Sent else site.home to Shared.Pasted
    }

    // --- Icons: the sites' favicons, kept in the data folder ---

    /** Fetched again after this long: a site's icon may change. */
    private const val ICON_AGE_MS = 30L * 24 * 60 * 60 * 1000

    private val dir: File get() = DataDir.path.resolve("ai-icons").toFile()
    private val fetching = ConcurrentHashMap.newKeySet<String>()

    /** The site's favicon if kept, else a blank; a missing or old icon is
     * fetched in the background, for the next time the list is read. */
    fun icon(site: Site): ImageBitmap {
        val file = File(dir, "${site.id}.png")
        val kept = if (file.isFile) runCatching { Image.makeFromEncoded(file.readBytes()).toComposeImageBitmap() }.getOrNull() else null
        if (kept == null || System.currentTimeMillis() - file.lastModified() > ICON_AGE_MS) fetch(site, file)
        return kept ?: blank
    }

    private fun fetch(site: Site, file: File) {
        if (!fetching.add(site.id)) return
        thread(isDaemon = true, name = "icon-${site.id}") {
            try {
                // Google's favicon service first: it serves any site's icon
                // as a PNG (it is sent the site's name only). Many sites'
                // own favicon.ico is refused to a client that is not a
                // browser, or comes as an icon Skia draws blank, so it is
                // only the fallback.
                val host = URI(site.home).host
                val sources = listOf(
                    "https://www.google.com/s2/favicons?domain=$host&sz=64",
                    URI(site.home).resolve("/favicon.ico").toString(),
                )
                val bytes = sources.firstNotNullOfOrNull { download(it) }
                if (bytes != null) {
                    dir.mkdirs()
                    file.writeBytes(bytes)
                    aiIconsArrived.intValue++
                }
            } finally {
                fetching.remove(site.id)
            }
        }
    }

    /** The image at [address], or null if it cannot be had or Skia cannot
     * draw it. No icon: the blank stays, tried again next start. */
    private fun download(address: String): ByteArray? = runCatching {
        val connection = URI(address).toURL().openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
            if (connection.responseCode != 200) return@runCatching null
            val bytes = connection.inputStream.use { it.readBytes() }
            bytes.takeIf { Image.makeFromEncoded(it).width > 1 }
        } finally {
            connection.disconnect()
        }
    }.getOrNull()

    /** Until a favicon is kept: an empty, transparent image, so the names
     * stay aligned (developer: no drawn letters in the list). */
    private val blank: ImageBitmap by lazy { ImageBitmap(1, 1) }
}
