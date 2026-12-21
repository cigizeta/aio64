package io.github.cigizeta.aio64.lichess

import com.sun.net.httpserver.HttpServer
import java.net.InetAddress
import java.net.InetSocketAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class HttpTokenApiTest {
    /** The whole check against a local server standing for Lichess. */
    @Test
    fun checksAToken() {
        // Placeholders, not shaped like real tokens.
        val good = "TOKEN"
        val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        fun answer(path: String, body: (sent: String, auth: String?) -> String?) = server.createContext(path) { exchange ->
            val sent = exchange.requestBody.readBytes().decodeToString()
            val bytes = body(sent, exchange.requestHeaders.getFirst("Authorization"))?.toByteArray()
            if (bytes == null) {
                exchange.sendResponseHeaders(401, -1)
            } else {
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.write(bytes)
            }
            exchange.close()
        }
        answer("/api/token/test") { sent, _ ->
            if (sent == good) {
                """{"$sent":{"userId":"alice","scopes":"board:play,challenge:read,challenge:write","expires":1830000000000}}"""
            } else {
                """{"$sent":null}"""
            }
        }
        answer("/api/account") { _, auth -> if (auth == "Bearer $good") """{"username":"Alice"}""" else null }
        server.start()
        val base = "http://${server.address.hostString}:${server.address.port}"
        fun check(token: String) = LichessToken.check(HttpTokenApi(token, base), token)
        try {
            assertEquals(LichessToken.Check.Ok("Alice", expires = 1_830_000_000_000), check(good))
            assertEquals(LichessToken.Check.Refused("Lichess does not know this token."), check("OTHER"))
        } finally {
            server.stop(0)
        }
        val offline = assertIs<LichessToken.Check.Refused>(check(good))
        assertEquals("Could not reach Lichess: check the connection.", offline.message)
    }
}
