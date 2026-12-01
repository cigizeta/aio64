package io.github.cigizeta.aio64.lichess

import java.io.BufferedReader
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/**
 * [LichessApi] over HTTP. Ordinary requests go one at a time, as Lichess
 * asks; the two streams run beside them. The token is read through [token]
 * at each request, so setting or removing it takes effect at once. The
 * User-Agent names the app only, never the user.
 */
class HttpLichessApi(
    private val token: () -> String?,
    private val base: String = "https://lichess.org",
) : LichessApi {
    private companion object {
        const val USER_AGENT = "Aio64 (desktop chess analysis app)"
        const val SITE = "Lichess"
        /** Lichess: after a 429, waiting a minute is enough. */
        const val RETRY_AFTER_MILLIS = 60_000L
        const val EXPORT_OPTIONS = "moves=true&clocks=false&evals=false&opening=false&literate=false"
    }

    private val http: HttpClient = HttpClient.newBuilder()
        .followRedirects(HttpClient.Redirect.NORMAL)
        .connectTimeout(Duration.ofSeconds(15))
        .build()

    /** One ordinary request at a time. */
    private val lock = Any()

    private fun enc(s: String): String = URLEncoder.encode(s, Charsets.UTF_8).replace("+", "%20")

    private fun builder(path: String, auth: Boolean): HttpRequest.Builder {
        val b = HttpRequest.newBuilder(URI.create(base + path)).header("User-Agent", USER_AGENT)
        if (auth) {
            val t = token() ?: throw LichessException("No Lichess token: set one in Settings, Lichess Token.")
            b.header("Authorization", "Bearer $t")
        }
        return b
    }

    private fun check(status: Int, notFound: String = "Lichess: not found.") {
        when {
            status == 401 -> throw LichessException("Lichess refused the token: it may have been revoked.")
            status == 403 -> throw LichessException("Lichess refused the request: the token may lack a scope.")
            status == 404 -> throw LichessException(notFound)
            status == 429 -> throw LichessException("Lichess asks to slow down: trying again in a minute.", RETRY_AFTER_MILLIS)
            status !in 200..299 -> throw LichessException("Lichess answered HTTP $status.")
        }
    }

    private fun <T> send(request: HttpRequest, handler: HttpResponse.BodyHandler<T>): HttpResponse<T> = try {
        http.send(request, handler)
    } catch (e: IOException) {
        throw LichessException("Could not reach $SITE: ${e.message ?: e::class.simpleName}", offline = true)
    }

    /** An ordinary request; returns the body. */
    private fun call(request: HttpRequest, notFound: String = "Lichess: not found."): String = synchronized(lock) {
        val response = send(request, HttpResponse.BodyHandlers.ofString())
        check(response.statusCode(), notFound)
        response.body()
    }

    private fun get(path: String, auth: Boolean = true, accept: String = "application/json"): String =
        call(builder(path, auth).header("Accept", accept).timeout(Duration.ofSeconds(30)).GET().build())

    private fun post(path: String, form: Map<String, String> = emptyMap()): String {
        val body = form.entries.joinToString("&") { (k, v) -> "${enc(k)}=${enc(v)}" }
        return call(
            builder(path, auth = true)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .timeout(Duration.ofSeconds(30))
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build(),
        )
    }

    private fun form(request: GameRequest): Map<String, String> = mapOf(
        "days" to request.days.toString(),
        "rated" to request.rated.toString(),
        "color" to request.color,
        "variant" to "standard",
    )

    override fun accountName(): String =
        LichessPlay.accountName(get("/api/account")) ?: throw LichessException("Lichess sent an unreadable account.")

    override fun tokenScopes(token: String): Set<String>? {
        // Takes the tokens as plain text, comma-separated; needs no token itself.
        val body = call(
            builder("/api/token/test", auth = false)
                .header("Content-Type", "text/plain")
                .timeout(Duration.ofSeconds(30))
                .POST(HttpRequest.BodyPublishers.ofString(token))
                .build(),
        )
        return LichessPlay.tokenScopes(body, token)
    }

    override fun ongoing(): List<OngoingGame> = LichessPlay.ongoing(get("/api/account/playing?nb=50"))

    override fun challenges(): ChallengeLists = LichessPlay.challenges(get("/api/challenge"))

    // The Accept header the official mobile app sends for this endpoint.
    override fun lobbySeeks(): List<Seek> = LichessPlay.seeks(get("/lobby/seeks", accept = "application/vnd.lichess.v5+json"))

    override fun postSeek(request: GameRequest): String =
        LichessPlay.seekId(post("/api/board/seek", form(request))) ?: throw LichessException("Lichess did not confirm the seek.")

    override fun createChallenge(username: String, request: GameRequest) {
        post("/api/challenge/${enc(username)}", form(request))
    }

    override fun acceptChallenge(id: String) {
        post("/api/challenge/${enc(id)}/accept")
    }

    override fun declineChallenge(id: String) {
        post("/api/challenge/${enc(id)}/decline")
    }

    override fun cancelChallenge(id: String) {
        post("/api/challenge/${enc(id)}/cancel")
    }

    override fun move(gameId: String, uci: String) {
        post("/api/board/game/${enc(gameId)}/move/${enc(uci)}")
    }

    override fun resign(gameId: String) {
        post("/api/board/game/${enc(gameId)}/resign")
    }

    override fun draw(gameId: String, accept: Boolean) {
        post("/api/board/game/${enc(gameId)}/draw/${if (accept) "yes" else "no"}")
    }

    // The same JSON as one line of the NDJSON export the sync reads.
    override fun exportGame(gameId: String): String = get("/game/export/${enc(gameId)}?$EXPORT_OPTIONS")

    override fun playerAutocomplete(term: String): List<PlayerHit> {
        if (term.trim().length < 4) return emptyList()
        return LichessPlay.autocomplete(get("/api/player/autocomplete?object=true&term=${enc(term.trim())}", auth = false))
    }

    override fun user(username: String): LichessProfile? = synchronized(lock) {
        val request = builder("/api/user/${enc(username)}", auth = false)
            .header("Accept", "application/json").timeout(Duration.ofSeconds(30)).GET().build()
        val response = send(request, HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() == 404) return null
        check(response.statusCode())
        LichessPlay.profile(response.body())
    }

    override fun events(): LineStream = stream("/api/stream/event")

    override fun gameStream(gameId: String): LineStream = stream("/api/board/game/stream/${enc(gameId)}")

    /**
     * Streams stay open as long as Lichess sends. The timeout covers only
     * the wait for the response headers (with a streamed body, the body is
     * not timed): without it, opening a stream over a connection that
     * accepts but never answers would wait forever, the game stuck at
     * "Connecting to Lichess…" with no retry. Once open, silence is the
     * caller's watchdog's business.
     */
    private fun stream(path: String): LineStream {
        val request = builder(path, auth = true).header("Accept", "application/x-ndjson")
            .timeout(Duration.ofSeconds(20)).GET().build()
        val response = send(request, HttpResponse.BodyHandlers.ofInputStream())
        if (response.statusCode() !in 200..299) {
            response.body().close()
            check(response.statusCode())
        }
        return InputLineStream(response.body())
    }

    private class InputLineStream(private val input: InputStream) : LineStream {
        private val reader: BufferedReader = input.bufferedReader(Charsets.UTF_8)

        @Volatile private var closed = false

        override fun next(): String? {
            if (closed) return null
            val line = try {
                reader.readLine()
            } catch (e: IOException) {
                if (closed) return null
                throw LichessException("Lost the Lichess stream: ${e.message ?: e::class.simpleName}")
            } ?: return null
            // Lichess sends empty lines to keep the connection alive: handed
            // on as "" (one shared string), so the caller knows the stream lives.
            return if (line.isBlank()) "" else line
        }

        override fun close() {
            closed = true
            runCatching { input.close() }
        }
    }
}
