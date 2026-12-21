package io.github.cigizeta.aio64.lichess

import com.sun.net.httpserver.HttpServer
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class LichessOAuthTest {
    // The example of the PKCE standard (RFC 7636, appendix B).
    private val verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
    private val challenge = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"

    @Test
    fun asksForTheScopesWithTheChallengeOnly() {
        val url = LichessOAuth("http://lichess").authorizeUrl(LichessOAuth.Attempt(verifier, "STATE"))
        assertEquals(
            "http://lichess/oauth?response_type=code&client_id=io.github.cigizeta.aio64" +
                "&redirect_uri=io.github.cigizeta.aio64%3A%2F%2Flichess-token" +
                "&code_challenge_method=S256&code_challenge=$challenge" +
                "&scope=board%3Aplay%20challenge%3Aread%20challenge%3Awrite&state=STATE",
            url,
        )
    }

    @Test
    fun everyAttemptIsNew() {
        val a = LichessOAuth.Attempt()
        val b = LichessOAuth.Attempt()
        assertEquals(4, setOf(a.verifier, a.state, b.verifier, b.state).size)
        // Lichess refuses a verifier shorter than 43.
        assertTrue(a.verifier.length >= 43)
        assertNotEquals(a.verifier, a.state)
    }

    @Test
    fun exchangesTheCodeAndRevokes() {
        val asked = CopyOnWriteArrayList<String>()
        val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.createContext("/api/token") { exchange ->
            val sent = exchange.requestBody.readBytes().decodeToString()
            val auth = exchange.requestHeaders.getFirst("Authorization")
            asked += "${exchange.requestMethod} ${auth ?: sent}"
            when {
                exchange.requestMethod == "DELETE" -> exchange.sendResponseHeaders(if (auth == "Bearer TOKEN") 204 else 401, -1)
                "code=CODE&" in sent -> {
                    val body = """{"token_type":"Bearer","access_token":"TOKEN","expires_in":31536000}""".toByteArray()
                    exchange.sendResponseHeaders(200, body.size.toLong())
                    exchange.responseBody.write(body)
                }
                else -> exchange.sendResponseHeaders(400, -1)
            }
            exchange.close()
        }
        server.start()
        val oauth = LichessOAuth("http://${server.address.hostString}:${server.address.port}")
        try {
            assertEquals("TOKEN", oauth.token("CODE", verifier))
            assertFailsWith<LichessException> { oauth.token("USED", verifier) }
            oauth.revoke("TOKEN")
            // Already revoked: nothing to complain about.
            oauth.revoke("GONE")
        } finally {
            server.stop(0)
        }
        assertEquals(
            "POST grant_type=authorization_code&code=CODE&code_verifier=$verifier" +
                "&redirect_uri=io.github.cigizeta.aio64%3A%2F%2Flichess-token&client_id=io.github.cigizeta.aio64",
            asked.first(),
        )
        assertEquals(listOf("DELETE Bearer TOKEN", "DELETE Bearer GONE"), asked.takeLast(2))
        assertTrue(assertFailsWith<LichessException> { oauth.revoke("TOKEN") }.offline)
    }
}
