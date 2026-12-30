package io.github.cigizeta.aio64.notes

import com.sun.net.httpserver.HttpServer
import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.settings.SecretStore
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.Base64
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The requests themselves, against a local server standing for GitHub. */
class GitHubTest {
    private class Memory(var secret: String? = null) : SecretStore {
        override fun load() = secret
        override fun save(secret: String) {
            this.secret = secret
        }
        override fun delete() {
            secret = null
        }
    }

    /** What each "METHOD /path" is answered, one after the other, the last
     * one again and again. Placeholders, not shaped like real tokens. */
    private val answers = mutableMapOf<String, ArrayDeque<Pair<Int, String>>>()
    private val asked = mutableListOf<String>()
    private val bodies = mutableListOf<String>()
    private val authorizations = mutableListOf<String?>()

    private fun on(request: String, vararg answer: Pair<Int, String>) {
        answers[request] = ArrayDeque(answer.toList())
    }

    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
        createContext("/") { exchange ->
            val request = "${exchange.requestMethod} ${exchange.requestURI}"
            asked += request
            bodies += exchange.requestBody.readBytes().decodeToString()
            authorizations += exchange.requestHeaders.getFirst("Authorization")
            val queue = answers[request]
            val (status, body) = when {
                queue == null -> 404 to "{}"
                queue.size > 1 -> queue.removeFirst()
                else -> queue.first()
            }
            val bytes = body.toByteArray()
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.write(bytes)
            exchange.close()
        }
        start()
    }
    private val base = "http://${server.address.hostString}:${server.address.port}"

    @AfterTest
    fun stop() = server.stop(0)

    private val secrets = Memory()
    private fun github() = HttpGitHub(secrets, base)

    private fun connected(): HttpGitHub {
        on("GET /user", 200 to """{"login":"alice"}""")
        return github().also { it.connect("TOKEN") }
    }

    private val key = noteKey(Position.start())
    private val repo = "/repos/alice/notes"
    private val file = "$repo/contents/${notePath(key)}"

    @Test
    fun aTokenIsKeptUntilRemoved() {
        val github = connected()
        assertEquals("alice", github.login)
        assertEquals("Bearer TOKEN", authorizations.last())
        assertEquals("alice", github().login, "after a restart")
        github.disconnect()
        assertNull(github.login)
        assertNull(secrets.secret)
    }

    @Test
    fun aTokenGitHubDoesNotKnowIsNotKept() {
        on("GET /user", 401 to "{}")
        val github = github()
        assertFailsWith<GitHubException> { github.connect("TOKEN") }
        assertNull(github.login)
        assertNull(secrets.secret)
        asked.clear()
        assertFailsWith<GitHubException> { github.connect("two words") }
        assertTrue(asked.isEmpty(), "not sent at all")
    }

    @Test
    fun anExpiredTokenIsForgotten() {
        val github = connected()
        on("GET $repo/git/trees/notes?recursive=1", 401 to "{}")
        assertFailsWith<GitHubException> { github.notes("alice/notes").list() }
        assertNull(github.login)
        assertNull(secrets.secret)
    }

    @Test
    fun withoutTheBranchTheDefaultOneIsRead() {
        on("GET $repo", 200 to """{"default_branch":"trunk"}""")
        on(
            "GET $repo/git/trees/trunk?recursive=1",
            200 to """{"truncated":false,"tree":[{"path":"README.md","type":"blob","sha":"r"},
                {"path":"notes","type":"tree","sha":"t"},{"path":"${notePath(key)}","type":"blob","sha":"n"}]}""",
        )
        assertEquals(mapOf(key to "n"), connected().notes("alice/notes").list())
        assertTrue(asked.none { it.startsWith("POST $repo") }, "reading makes no branch")
    }

    @Test
    fun aPartialListIsAFailure() {
        on("GET $repo/git/trees/notes?recursive=1", 200 to """{"truncated":true,"tree":[]}""")
        assertFailsWith<GitHubException> { connected().notes("alice/notes").list() }
    }

    @Test
    fun aRepositoryNotShownIsAFailure() {
        assertFailsWith<GitHubException> { connected().notes("alice/notes").list() }
    }

    @Test
    fun aWriteMakesTheBranchFirst() {
        on("GET $repo", 200 to """{"default_branch":"trunk"}""")
        on("GET $repo/git/ref/heads/trunk", 200 to """{"object":{"sha":"COMMIT"}}""")
        on("POST $repo/git/refs", 201 to "{}")
        on("PUT $file", 201 to """{"content":{"sha":"NEW"}}""")
        assertEquals("NEW", connected().notes("alice/notes").write(key, "text\n", sha = null))
        assertTrue(bodies.any { "refs/heads/notes" in it && "COMMIT" in it })
        val sent = bodies.last()
        assertTrue(Base64.getEncoder().encodeToString("text\n".toByteArray()) in sent)
        assertTrue("\"branch\":\"notes\"" in sent)
    }

    @Test
    fun anOldShaIsRefused() {
        on("GET $repo/git/ref/heads/notes", 200 to "{}")
        val notes = connected().notes("alice/notes")
        for (status in listOf(409, 422)) {
            on("PUT $file", status to "{}")
            on("DELETE $file", status to "{}")
            assertFailsWith<RemoteChangedException> { notes.write(key, "text", "OLD") }
            assertFailsWith<RemoteChangedException> { notes.delete(key, "OLD") }
        }
        on("DELETE $file", 404 to "{}")
        notes.delete(key, "OLD")
    }

    @Test
    fun readsWhatGitHubBreaksIntoLines() {
        val text = "una città, più lunga di una riga ".repeat(5)
        val encoded = Base64.getMimeEncoder(60, "\n".toByteArray()).encodeToString(text.toByteArray()).replace("\n", "\\n")
        on("GET $repo/git/blobs/n", 200 to """{"content":"$encoded"}""")
        on("GET $file?ref=notes", 200 to """{"content":"$encoded","sha":"n"}""")
        val notes = connected().notes("alice/notes")
        assertEquals(text, notes.read("n"))
        assertEquals(RemoteFile(text, "n"), notes.find(key))
    }

    @Test
    fun aRepositorysName() {
        assertEquals("alice/chess-notes", repositoryName(" alice/chess-notes "))
        assertEquals("alice/chess-notes", repositoryName("https://github.com/alice/chess-notes.git"))
        assertNull(repositoryName("chess-notes"))
        assertNull(repositoryName("alice/chess/notes"))
    }
}
