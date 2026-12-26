package io.github.cigizeta.aio64.lichess

import java.io.BufferedReader
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder

/**
 * [LichessApi] and [TvApi] over HTTP. Ordinary requests go one at a time, as Lichess
 * asks; the streams run beside them. The token is read through [token]
 * at each request, so setting or removing it takes effect at once. The
 * User-Agent names the app only, never the user. Through HttpURLConnection,
 * which the phone has too (java.net.http it has not).
 */
class HttpLichessApi(
    private val token: () -> String?,
    private val base: String = "https://lichess.org",
) : LichessApi, TvApi {
    private companion object {
        const val USER_AGENT = "Aio64 (chess analysis app)"
        const val SITE = "Lichess"
        /** Lichess: after a 429, waiting a minute is enough. */
        const val RETRY_AFTER_MILLIS = 60_000L
        const val EXPORT_OPTIONS = "moves=true&clocks=false&evals=false&opening=false&literate=false"
        const val CONNECT_MILLIS = 15_000
        const val REQUEST_MILLIS = 30_000
        /** A stream's wait for its response's headers (see [stream]). */
        const val STREAM_HEADERS_MILLIS = 20_000
    }

    /** One ordinary request at a time. */
    private val lock = Any()

    // The charset by name: the Charset overload is missing before Android 13.
    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private fun offline(e: IOException) =
        LichessException("Could not reach $SITE: ${e.message ?: e::class.simpleName}", offline = true)

    /** A connection to [path], not yet sent. */
    private fun open(path: String, auth: Boolean, accept: String): HttpURLConnection {
        val t = if (auth) token() ?: throw LichessException("No Lichess token: set one in Settings, Lichess token.") else null
        val conn = try {
            URI.create(base + path).toURL().openConnection() as HttpURLConnection
        } catch (e: IOException) {
            throw offline(e)
        }
        conn.instanceFollowRedirects = true
        conn.connectTimeout = CONNECT_MILLIS
        conn.readTimeout = REQUEST_MILLIS
        conn.setRequestProperty("User-Agent", USER_AGENT)
        conn.setRequestProperty("Accept", accept)
        if (t != null) conn.setRequestProperty("Authorization", "Bearer $t")
        return conn
    }

    private fun check(status: Int, notFound: String = "Lichess: not found.") {
        when {
            status == 401 -> throw LichessException("Lichess refused the token: it may have been revoked.")
            status == 403 -> throw LichessException("Lichess refused the request: the token may lack a scope.")
            status == 404 -> throw LichessException(notFound, notFound = true)
            status == 429 -> throw LichessException("Lichess asks to slow down: trying again in a minute.", RETRY_AFTER_MILLIS)
            status !in 200..299 -> throw LichessException("Lichess answered HTTP $status.")
        }
    }

    /**
     * Sends [conn] (with [form] as a POST body when given) and returns its
     * status and body (the error body for a failed status, or ""). A
     * network failure is an offline [LichessException].
     */
    private fun exchange(
        conn: HttpURLConnection,
        form: String? = null,
        contentType: String = "application/x-www-form-urlencoded",
    ): Pair<Int, String> = try {
        if (form != null) {
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", contentType)
            conn.outputStream.use { it.write(form.toByteArray(Charsets.UTF_8)) }
        }
        val status = conn.responseCode
        val input = if (status in 200..299) conn.inputStream else conn.errorStream
        status to (input?.use { it.readBytes().toString(Charsets.UTF_8) } ?: "")
    } catch (e: IOException) {
        throw offline(e)
    } finally {
        conn.disconnect()
    }

    /** An ordinary request; returns the body. */
    private fun call(conn: HttpURLConnection, form: String? = null, notFound: String = "Lichess: not found."): String =
        synchronized(lock) {
            val (status, body) = exchange(conn, form)
            check(status, notFound)
            body
        }

    private fun get(path: String, auth: Boolean = true, accept: String = "application/json"): String =
        call(open(path, auth, accept))

    private fun post(path: String, form: Map<String, String> = emptyMap()): String =
        call(
            open(path, auth = true, accept = "application/json"),
            form = form.entries.joinToString("&") { (k, v) -> "${enc(k)}=${enc(v)}" },
        )

    override fun ongoing(): List<OngoingGame> = LichessPlay.ongoing(get("/api/account/playing?nb=50"))

    // The playing list's own secondsLeft is not the clock (your full time on
    // the opponent's turn, off on yours): the export's last move time is.
    // Nor does that list have your own rating; the export has both players'.
    // No moves, no PGN: only the game's fields. Up to 300 IDs a request.
    override fun exportInfo(gameIds: List<String>): Map<String, ExportInfo> =
        exportFields(gameIds, auth = true, LichessPlay::exportInfo)

    private fun <T> exportFields(gameIds: List<String>, auth: Boolean, parse: (String) -> Map<String, T>): Map<String, T> {
        if (gameIds.isEmpty()) return emptyMap()
        return gameIds.chunked(300).flatMap { ids ->
            val conn = open("/api/games/export/_ids?moves=false&pgnInJson=false", auth, accept = "application/x-ndjson")
            val body = synchronized(lock) {
                val (status, text) = exchange(conn, ids.joinToString(","), contentType = "text/plain")
                check(status)
                text
            }
            parse(body).entries
        }.associate { it.key to it.value }
    }

    // TV, the watched accounts: public data, so no token goes with these.

    override fun user(username: String): LichessUser {
        val conn = open("/api/user/${enc(username)}", auth = false, accept = "application/json")
        return LichessPlay.user(call(conn, notFound = "No Lichess player \"$username\"."))
            ?: throw LichessException("Lichess's answer could not be understood.")
    }

    // Never with withGameIds too: Lichess then leaves the details out.
    override fun nowPlaying(usernames: List<String>): List<NowPlaying> =
        LichessPlay.nowPlaying(get("/api/users/status?ids=${usernames.joinToString(",") { enc(it) }}&withGameMetas=true", auth = false))
            ?: throw LichessException("Lichess's answer could not be understood.")

    override fun gamePlayers(gameIds: List<String>): Map<String, GamePlayers> =
        exportFields(gameIds, auth = false, LichessPlay::gamePlayers)

    override fun watchStream(gameId: String): LineStream = stream("/api/stream/game/${enc(gameId)}", auth = false)

    // The Accept header the official mobile app sends for this endpoint.
    override fun lobbySeeks(): List<Seek> =
        LichessPlay.seeks(get("/lobby/seeks", accept = "application/vnd.lichess.v5+json"))
            ?: throw LichessException("Lichess's list of seeks could not be understood.")

    override fun postSeek(request: SeekRequest): String =
        LichessPlay.seekId(post("/api/board/seek", request.form())) ?: throw LichessException("Lichess did not confirm the seek.")

    override fun myRating(): MyRating =
        LichessPlay.myRating(get("/api/account")) ?: throw LichessException("Lichess did not give your correspondence rating.")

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

    override fun events(): LineStream = stream("/api/stream/event")

    override fun gameStream(gameId: String): LineStream = stream("/api/board/game/stream/${enc(gameId)}")

    /**
     * Streams stay open as long as Lichess sends. The read timeout covers
     * the wait for the response's headers: without it, opening a stream
     * over a connection that accepts but never answers would wait forever,
     * the game stuck at "Connecting to Lichess…" with no retry. Once open,
     * the body is read with no timeout: silence is the caller's watchdog's
     * business, and closing the stream ends a read in progress.
     */
    private fun stream(path: String, auth: Boolean = true): LineStream {
        val conn = open(path, auth, accept = "application/x-ndjson")
        conn.readTimeout = STREAM_HEADERS_MILLIS
        val status = try {
            conn.responseCode
        } catch (e: IOException) {
            conn.disconnect()
            throw offline(e)
        }
        if (status !in 200..299) {
            conn.disconnect()
            check(status)
        }
        conn.readTimeout = 0
        return try {
            ConnectionLineStream(conn)
        } catch (e: IOException) {
            conn.disconnect()
            throw offline(e)
        }
    }

    private class ConnectionLineStream(private val conn: HttpURLConnection) : LineStream {
        private val reader: BufferedReader = conn.inputStream.bufferedReader(Charsets.UTF_8)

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
            // Disconnect first: it closes the socket at once, ending a read
            // blocked in another thread. Closing the input stream first waits
            // for that read to let go of it, until Lichess's next line.
            runCatching { conn.disconnect() }
            // The reader, not conn.inputStream: asked again after a
            // disconnect, the connection might try to reconnect.
            runCatching { reader.close() }
        }
    }
}
