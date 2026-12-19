package io.github.cigizeta.aio64.explain

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Against a local server standing for any OpenAI-compatible one. */
class ChatCompletionsTest {
    private val asked = CopyOnWriteArrayList<String>()
    private val keys = CopyOnWriteArrayList<String>()

    private fun withServer(block: suspend (base: String) -> Unit) {
        val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            asked += "${exchange.requestMethod} $path"
            exchange.requestHeaders["Authorization"]?.let { keys += it }
            exchange.requestBody.readBytes()
            val (status, body) = when (path) {
                "/v1/models" -> 200 to """{"data":[{"id":"small"},{"id":"vendor/big"}]}"""
                "/v1/chat/completions" -> 200 to listOf(
                    """data: {"choices":[{"delta":{"reasoning":"hmm"}}]}""",
                    """data: {"choices":[{"delta":{"content":"Good "}}]}""",
                    """data: {"choices":[{"delta":{"content":"move."},"finish_reason":"stop"}]}""",
                    "data: [DONE]",
                ).joinToString("\n\n", postfix = "\n\n")
                "/paid/models", "/paid/chat/completions" -> 401 to """{"error":{"message":"no key"}}"""
                else -> 404 to "nothing here"
            }
            val bytes = body.encodeToByteArray()
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            runBlocking { block("http://${server.address.hostString}:${server.address.port}") }
        } finally {
            server.stop(0)
        }
    }

    private suspend fun ask(base: String, onReasoning: (String) -> Unit = {}, onDelta: (String) -> Unit = {}) =
        ChatCompletions(base, "small").stream("system", "user", onReasoning, onDelta)

    @Test
    fun streamsTheAnswerWithoutAKey() = withServer { server ->
        var thinking = ""
        var text = ""
        // The final slash is not doubled.
        val finish = ask("$server/v1/", { thinking += it }, { text += it })
        assertEquals("stop", finish)
        assertEquals("hmm", thinking)
        assertEquals("Good move.", text)
        assertEquals(listOf("POST /v1/chat/completions"), asked.toList())
        assertEquals(emptyList(), keys.toList())
    }

    @Test
    fun testsTheConnection() = withServer { server ->
        suspend fun test(model: String) = ChatCompletions("$server/v1", model).testConnection()
        assertEquals("Connected: model \"small\" is available.", test("small"))
        assertEquals("Connected: model \"big\" is available.", test("big"))
        assertEquals("Connected: 2 models available.", test(""))
        assertEquals("Connected, but \"other\" is not in the endpoint's list of 2 models.", test("other"))
        assertEquals("GET /v1/models", asked.first())
        assertEquals(emptyList(), keys.toList())
    }

    @Test
    fun errorsAreExplained() = withServer { server ->
        val noKey = "The server asks for a key: Aio64 never uses one."
        assertEquals(noKey, assertFailsWith<ExplainException> { ask("$server/paid") }.message)
        assertEquals(noKey, assertFailsWith<ExplainException> { ChatCompletions("$server/paid", "m").testConnection() }.message)
        val noList = assertFailsWith<ExplainException> { ChatCompletions("$server/other", "m").testConnection() }.message.orEmpty()
        assertTrue("Explain may work all the same" in noList, noList)
        assertEquals("Not found: check the base URL and the model name.", assertFailsWith<ExplainException> { ask("$server/other") }.message)
    }

    @Test
    fun aRefusedAddressIsNeverContacted() = withServer { server ->
        assertFailsWith<ExplainException> { ask("$server/v1?key=abc") }
        assertFailsWith<ExplainException> { ChatCompletions("$server/v1?key=abc", "m").testConnection() }
        assertEquals(emptyList(), asked.toList())
    }
}
