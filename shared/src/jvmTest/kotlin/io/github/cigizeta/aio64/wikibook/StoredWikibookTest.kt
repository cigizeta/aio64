package io.github.cigizeta.aio64.wikibook

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.concurrent.CopyOnWriteArrayList
import java.util.zip.GZIPOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Against a small server on this machine, never the real Wikibooks. */
class StoredWikibookTest {
    private val asked = CopyOnWriteArrayList<Map<String, String>>()
    private val agents = CopyOnWriteArrayList<String>()

    /** Runs [block] with the server's address and an empty folder. [answer]
     * gives a status and a body for a request's parameters. */
    private fun served(answer: (Map<String, String>) -> Pair<Int, String>, block: suspend (WikibooksApi, File) -> Unit) {
        val folder = kotlin.io.path.createTempDirectory("wikibook").toFile()
        val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.createContext("/") { exchange ->
            val parameters = exchange.requestURI.rawQuery.split('&')
                .associate { URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
            asked += parameters
            agents += exchange.requestHeaders.getFirst("User-Agent")
            val (status, body) = answer(parameters)
            val bytes = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(body.toByteArray()) } }.toByteArray()
            exchange.responseHeaders.add("Content-Encoding", "gzip")
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            runBlocking { block(WikibooksApi("http://127.0.0.1:${server.address.port}/w/api.php"), folder) }
        } finally {
            server.stop(0)
            folder.deleteRecursively()
        }
    }

    private fun listed(id: Int, line: String, revision: Int = 10) =
        """{"pageid":$id,"ns":0,"title":"Chess Opening Theory/$line","lastrevid":$revision,"length":100}"""

    private val first = """{"continue":{"gapcontinue":"next","continue":"gapcontinue||"},"query":{"pages":[${listed(1, "1. e4")},${listed(2, "Not moves")}]}}"""
    private val second = """{"batchcomplete":true,"query":{"pages":[${listed(3, "1. d4")}]}}"""

    private fun page(id: String?, text: String) =
        """{"query":{"pages":[{"pageid":$id,"title":"x","extract":"$text","lastrevid":10}]}}"""

    private fun wiki(parameters: Map<String, String>): Pair<Int, String> = when {
        parameters["generator"] == null -> 200 to page(parameters["pageids"], "Text.")
        parameters["gapcontinue"] == null -> 200 to first
        else -> 200 to second
    }

    @Test
    fun theListIsReadInPartsAndStoredForAWeek() = served(::wiki) { api, folder ->
        var now = 1_000_000_000_000
        val book = StoredWikibook(WikiStore(folder), api) { now }
        assertNull(book.list())
        val list = book.freshList()
        assertEquals(listOf("1. e4", "1. d4"), list.entries.map { it.moves })
        assertEquals(2, asked.size)
        assertTrue(agents.all { it == WikibooksApi.USER_AGENT })

        // Another start of the app: from the file, nothing asked.
        val again = StoredWikibook(WikiStore(folder), api) { now }
        assertEquals(list.entries, assertNotNull(again.list()).entries)
        again.freshList()
        assertEquals(2, asked.size)

        now += 8L * 24 * 60 * 60 * 1000
        assertTrue(again.isOld(again.list()!!))
        assertFalse(again.isOld(again.freshList()))
        assertEquals(4, asked.size)
    }

    @Test
    fun aListThatBreaksInTheMiddleLeavesTheOldOne() {
        var broken = false
        served({ if (broken && it["gapcontinue"] != null) 503 to "" else wiki(it) }) { api, folder ->
            var now = 0L
            val book = StoredWikibook(WikiStore(folder), api) { now }
            book.freshList()
            broken = true
            now = 30L * 24 * 60 * 60 * 1000
            assertFalse(assertFailsWith<WikiException> { book.freshList() }.offline)
            assertEquals(2, book.list()?.entries?.size)
            assertEquals(2, WikiStore(folder).list()?.entries?.size)
        }
    }

    @Test
    fun aPageIsAskedOnceUntilItsRevisionChanges() = served(::wiki) { api, folder ->
        val book = StoredWikibook(WikiStore(folder), api)
        val entry = book.freshList().entries.first()
        asked.clear()
        assertNull(book.stored(entry))
        assertEquals("Text.", book.page(entry)?.html)
        assertEquals("Text.", book.page(entry)?.html)
        assertEquals("Text.", book.stored(entry)?.html)
        assertEquals(1, asked.size)
        book.page(entry.copy(revision = 11))
        assertEquals(2, asked.size)
    }

    @Test
    fun missingPagesAndStrangeAnswers() {
        var answer = 200 to """{"query":{"pages":[{"pageid":7,"missing":true}]}}"""
        served({ answer }) { api, _ ->
            assertNull(api.page(7))
            for (bad in listOf(
                429 to "", 200 to "<html>", 200 to "[]", 200 to """{"error":{"code":"x"}}""",
                200 to """{"query":{"pages":[{"pageid":7,"extract":"No revision"}]}}""",
                200 to page("7", "x".repeat(WikibooksApi.MAX_PAGE)),
            )) {
                answer = bad
                assertFalse(assertFailsWith<WikiException>(bad.second.take(80)) { api.page(7) }.offline)
            }
            answer = 200 to "{}"
            assertFailsWith<WikiException>("an empty list") { api.list() }
        }
    }

    @Test
    fun noServerMeansNoConnection() {
        var api: WikibooksApi? = null
        served(::wiki) { it, _ -> api = it }
        assertTrue(assertFailsWith<WikiException> { api!!.page(1) }.offline)
    }

    @Test
    fun theStoreKeepsItsLimitAndIgnoresDamagedFiles() = served(::wiki) { _, folder ->
        val store = WikiStore(folder, limit = 1000)
        store.save(WikiPage(1, 1, "a".repeat(600)))
        store.save(WikiPage(2, 1, "b".repeat(600)))
        assertNotNull(store.page(1))
        assertNull(store.page(2), "over the limit")
        store.save(WikiPage(1, 2, "c".repeat(700)))
        assertEquals(2, store.page(1)?.revision, "a new text replaces the old one's room")
        File(folder, "html/1.json").writeText("{")
        File(folder, "index.json").writeText("no")
        assertNull(store.page(1))
        assertNull(store.list())
    }
}
