package io.github.cigizeta.aio64.games

import com.sun.net.httpserver.HttpServer
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.Site
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AccountCheckTest {
    /** Against a local server standing for both sites. */
    @Test
    fun answers() {
        val asked = CopyOnWriteArrayList<String>()
        val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.rawPath
            asked += path
            val status = when (path.substringAfterLast('/')) {
                "Alice", "bob" -> 200
                "busy" -> 429
                "broken" -> 500
                else -> 404
            }
            exchange.sendResponseHeaders(status, -1)
            exchange.close()
        }
        server.start()
        val base = "http://${server.address.hostString}:${server.address.port}"
        val check = AccountCheck("$base/lichess", "$base/chesscom")
        try {
            assertNull(check.check(Account(Site.Lichess, "Alice")))
            // Chess.com's addresses are in lower case.
            assertNull(check.check(Account(Site.ChessCom, "Bob")))
            assertEquals("No Lichess player \"nobody\".", check.check(Account(Site.Lichess, "nobody")))
            assertEquals("No Chess.com player \"a b/c\".", check.check(Account(Site.ChessCom, "a b/c")))
            assertEquals("Lichess asks to slow down: try again in a minute.", check.check(Account(Site.Lichess, "busy")))
            assertEquals("Lichess answered HTTP 500.", check.check(Account(Site.Lichess, "broken")))
            assertEquals(listOf("/lichess/Alice", "/chesscom/bob", "/lichess/nobody", "/chesscom/a%20b%2Fc"), asked.take(4))
        } finally {
            server.stop(0)
        }
        // Nobody listens any more.
        assertEquals("Could not reach Lichess: check the connection.", check.check(Account(Site.Lichess, "Alice")))
    }

    @Test
    fun accountsAreOrderedBySiteThenName() {
        fun l(name: String) = Account(Site.Lichess, name)
        fun c(name: String) = Account(Site.ChessCom, name)
        assertEquals(
            listOf(c("Alice"), c("zoe"), l("alice"), l("Bob"), l("carl")),
            listOf(c("zoe"), l("carl"), l("Bob"), c("Alice"), l("alice")).inOrder(),
        )
    }
}
