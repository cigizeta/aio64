package io.github.cigizeta.aio64

import com.sun.net.httpserver.HttpServer
import io.github.cigizeta.aio64.lichess.LichessException
import io.github.cigizeta.aio64.lichess.LichessOAuth
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * The Lichess token through the browser, as on Android: Lichess answers to
 * a short-lived address on this computer, `http://127.0.0.1:<port>`, the
 * usual way for desktop apps (a port the system picks, open only while
 * waiting). The answer must carry the attempt's state; anything else is
 * ignored.
 */
object LichessSignIn {
    private const val PATH = "/lichess-token"
    private const val WAIT_MINUTES = 5L

    /**
     * Opens [authorize] (the browser on Lichess) and waits for Lichess's
     * answer, then exchanges it for the token. Blocking; a LichessException
     * says what went wrong, for the user.
     */
    fun token(authorize: (url: String) -> Unit): String {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val oauth = LichessOAuth(redirect = "http://127.0.0.1:${server.address.port}$PATH")
        val attempt = LichessOAuth.Attempt()
        val answer = CompletableFuture<Map<String, String>>()
        server.createContext(PATH) { exchange ->
            val query = parse(exchange.requestURI.rawQuery)
            val ours = query["state"] == attempt.state
            val page = if (ours) {
                "<p>Aio64 has Lichess's answer: you can close this tab.</p>"
            } else {
                "<p>Not an answer Aio64 is waiting for.</p>"
            }
            val body = "<!DOCTYPE html><html><head><meta charset=\"utf-8\"><title>Aio64</title></head><body>$page</body></html>"
                .toByteArray()
            exchange.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
            exchange.sendResponseHeaders(if (ours) 200 else 400, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
            if (ours) answer.complete(query)
        }
        server.start()
        try {
            authorize(oauth.authorizeUrl(attempt))
            val query = try {
                answer.get(WAIT_MINUTES, TimeUnit.MINUTES)
            } catch (e: TimeoutException) {
                throw LichessException("No answer from Lichess: try again.")
            }
            val code = query["code"] ?: throw LichessException(
                if (query["error"] == "access_denied") "Not authorized on Lichess: no token." else "Lichess gave no token: try again.",
            )
            return oauth.token(code, attempt.verifier)
        } finally {
            server.stop(0)
        }
    }

    private fun parse(raw: String?): Map<String, String> = raw.orEmpty().split('&')
        .mapNotNull { pair ->
            val i = pair.indexOf('=')
            if (i <= 0) null else pair.substring(0, i) to URLDecoder.decode(pair.substring(i + 1), "UTF-8")
        }
        .toMap()
}
