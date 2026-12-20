package io.github.cigizeta.aio64.wikibook

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.util.zip.GZIPInputStream

/** A page in Wikibooks' list, its title not yet read. */
class ListedPage(val id: Long, val title: String, val revision: Long, val length: Int)

/**
 * The two requests Aio64 makes to Wikibooks. Both block, and fail with a
 * [WikiException]. Wikimedia asks apps for a User-Agent with their name and a
 * contact: the repository's address, nothing about the user. On
 * HttpURLConnection, since Android has no java.net.http. [address] is a
 * parameter for the tests.
 */
class WikibooksApi(private val address: String = "https://en.wikibooks.org/w/api.php") {
    /** Every page of the book, without their text: 500 for each request. */
    fun list(): List<ListedPage> {
        val ask = mapOf(
            "generator" to "allpages",
            // Without the slash, so that the main page is listed too.
            "gapprefix" to WIKIBOOK_TITLE,
            "gapnamespace" to "0",
            "gapfilterredir" to "nonredirects",
            "gaplimit" to "500",
            "prop" to "info",
        )
        val pages = LinkedHashMap<Long, ListedPage>()
        var more = emptyMap<String, String>()
        repeat(MAX_PARTS) {
            val answer = get(ask + more, MAX_LIST)
            reading {
                // A part may hold no page, and still not be the last.
                for (page in answer.pages()) {
                    val revision = page["lastrevid"]?.jsonPrimitive?.long ?: continue
                    val id = page.getValue("pageid").jsonPrimitive.long
                    val length = page["length"]?.jsonPrimitive?.int ?: 0
                    pages[id] = ListedPage(id, page.getValue("title").jsonPrimitive.content, revision, length)
                }
                more = answer["continue"]?.jsonObject?.mapValues { it.value.jsonPrimitive.content }.orEmpty()
            }
            if (more.isEmpty()) {
                if (pages.isEmpty()) throw WikiException(offline = false, "An empty list.")
                return pages.values.toList()
            }
        }
        throw WikiException(offline = false, "The list does not end.")
    }

    /** The whole page [id] in simplified HTML, without links; null when it is
     * no longer there. */
    fun page(id: Long): WikiPage? {
        val answer = get(mapOf("pageids" to "$id", "prop" to "extracts|info", "redirects" to "1"), MAX_PAGE)
        return reading {
            val page = answer.pages().firstOrNull() ?: return@reading null
            val text = page["extract"]?.jsonPrimitive?.contentOrNull
            if (page["missing"] != null || text == null) null
            else WikiPage(id, page.getValue("lastrevid").jsonPrimitive.long, text)
        }
    }

    private fun JsonObject.pages(): List<JsonObject> =
        get("query")?.jsonObject?.get("pages")?.jsonArray?.map { it.jsonObject }.orEmpty()

    private fun get(parameters: Map<String, String>, limit: Int): JsonObject {
        val all = mapOf("action" to "query", "format" to "json", "formatversion" to "2") + parameters
        val url = address + "?" + all.entries.joinToString("&") { (name, value) -> "$name=${enc(value)}" }
        val text = try {
            text(url, limit)
        } catch (e: IOException) {
            throw WikiException(offline = true, "Wikibooks was not reached: ${e.message}")
        }
        val answer = reading { Json.parseToJsonElement(text).jsonObject }
        if ("error" in answer) throw WikiException(offline = false, "Wikibooks refused the request.")
        return answer
    }

    private fun text(url: String, limit: Int): String {
        val connection = URI.create(url).toURL().openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("User-Agent", USER_AGENT)
            connection.setRequestProperty("Accept-Encoding", "gzip")
            val status = connection.responseCode
            if (status != 200) throw WikiException(offline = false, "Wikibooks answered HTTP $status.")
            val zipped = connection.contentEncoding.equals("gzip", ignoreCase = true)
            return connection.inputStream.use { raw -> (if (zipped) GZIPInputStream(raw) else raw).upTo(limit) }.decodeToString()
        } finally {
            connection.disconnect()
        }
    }

    private fun InputStream.upTo(limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val n = read(buffer)
            if (n < 0) return out.toByteArray()
            out.write(buffer, 0, n)
            if (out.size() > limit) throw WikiException(offline = false, "The answer is too large.")
        }
    }

    /** An answer in another shape than expected is a failure like the others. */
    private inline fun <T> reading(block: () -> T): T = try {
        block()
    } catch (e: IllegalArgumentException) {
        throw WikiException(offline = false, "Unexpected answer: ${e.message}")
    } catch (e: NoSuchElementException) {
        throw WikiException(offline = false, "Unexpected answer: ${e.message}")
    }

    // The charset by name: the overload taking a Charset needs Android 13.
    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    companion object {
        const val USER_AGENT = "Aio64 (chess analysis app; https://github.com/cigizeta/aio64)"

        /** Sanity limits: a page is 1 KB on average, a part of the list 130. */
        const val MAX_PAGE = 256 * 1024
        private const val MAX_LIST = 4 * 1024 * 1024
        private const val MAX_PARTS = 100
    }
}
