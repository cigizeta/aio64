package io.github.cigizeta.aio64.games

import io.github.cigizeta.aio64.settings.Site
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.time.Duration
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneOffset

class SyncException(message: String) : Exception(message)

data class SyncCounts(var added: Int = 0, var skipped: Int = 0, var rejected: Int = 0) {
    /** Each rejected game's reason, as the parser gives it ("live/123: ..."),
     * for the sync's summary: to find the games (developer, 2026-12-23). */
    val unreadable: MutableList<String> = mutableListOf()
}

/**
 * Fetches finished games of public accounts (no login, no token). Requests
 * go one at a time, as both sites ask, with a generic User-Agent naming the
 * app only (no personal details). Through HttpURLConnection, which the
 * phone has too (java.net.http it has not).
 */
object Sync {
    private const val USER_AGENT = "Aio64 (chess analysis app)"
    private const val LICHESS = "https://lichess.org"
    private const val CHESSCOM = "https://api.chess.com/pub/player"
    private const val BATCH = 100
    /** Lichess's limit for the export by IDs. */
    private const val IDS_PER_REQUEST = 300
    // Moves are needed; clocks, evaluations and openings are not stored.
    private const val EXPORT_OPTIONS = "moves=true&clocks=false&evals=false&opening=false&literate=false"
    /** Chess.com's data may refresh up to a day late: a month counts as
     * complete only this long after its end. */
    private val SETTLE: Duration = Duration.ofDays(2)

    private val json = Json { ignoreUnknownKeys = true }

    // The charset by name: the Charset overload is missing before Android 13.
    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    /**
     * Sends one request to [site] and hands the open connection to [read]
     * after its status was checked (404 is [notFound]); disconnects after.
     * A network failure, while sending or reading, is a [SyncException].
     */
    private fun <T> exchange(
        url: String,
        site: String,
        notFound: String,
        headers: Map<String, String> = emptyMap(),
        body: String? = null,
        read: (HttpURLConnection) -> T,
    ): T {
        val conn = URI.create(url).toURL().openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 10 * 60_000
            conn.setRequestProperty("User-Agent", USER_AGENT)
            headers.forEach(conn::setRequestProperty)
            if (body != null) {
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.outputStream.use { it.write(body.toByteArray()) }
            }
            val status = conn.responseCode
            when {
                status == 404 -> throw SyncException(notFound)
                status == 429 -> throw SyncException("$site asks to slow down: try again in a minute.")
                status !in 200..299 && status != 304 -> throw SyncException("$site answered HTTP $status.")
            }
            return read(conn)
        } catch (e: IOException) {
            throw SyncException("Could not reach $site: ${e.message ?: e::class.simpleName}")
        } finally {
            conn.disconnect()
        }
    }

    private fun HttpURLConnection.text(): String = inputStream.bufferedReader().use { it.readText() }

    /** Syncs one account; [added] hears of each new game as it is stored. */
    fun sync(db: AccountGames, progress: (String) -> Unit, added: () -> Unit = {}): SyncCounts = when (db.account.site) {
        Site.Lichess -> syncLichess(db, progress, added)
        Site.ChessCom -> syncChessCom(db, progress, added)
    }

    /**
     * Lichess's export filters by creation time, never by end, so a plain
     * cursor would miss a game created before the last sync but finished
     * after it (a correspondence game can last months). Hence: every game
     * created up to the cursor is either stored or listed in pending (its
     * ID only), and each sync re-checks the pending IDs.
     */
    private fun syncLichess(db: AccountGames, progress: (String) -> Unit, added: () -> Unit): SyncCounts {
        val counts = SyncCounts()
        val label = db.account.label
        val cursor = db.lichessCursor
        // The first sync asks for the newest games only, as many as are
        // kept (older ones would be downloaded to be deleted), newest first;
        // later ones for what came since, oldest first.
        val first = cursor == 0L
        val order = if (first) "sort=dateDesc&max=$MAX_GAMES_PER_ACCOUNT" else "sort=dateAsc&since=$cursor"
        val url = "$LICHESS/api/games/user/${enc(db.account.username)}" +
            "?finished=true&ongoing=true&$order&$EXPORT_OPTIONS"
        val ndjson = mapOf("Accept" to "application/x-ndjson")

        var newest = cursor
        var seen = 0
        // Each game stored as its line arrives, with the cursor, in one
        // transaction: the count grows one by one, and an interrupted sync
        // resumes right after the last game stored. Lichess sends about 20
        // games a second, few enough commits. Newest first (the first
        // sync), the cursor moves only at the end: an interrupted first sync
        // starts over, the games already stored skipped.
        exchange(url, "Lichess", "No Lichess player \"${db.account.username}\".", ndjson) { conn ->
            conn.inputStream.bufferedReader().useLines { lines ->
                for (line in lines) {
                    if (line.isBlank()) continue
                    seen++
                    val parsed = Lichess.parse(line)
                    db.transaction {
                        apply(db, parsed, counts, added)
                        val created = when (parsed) {
                            is Parsed.Game -> parsed.record.startedAt
                            is Parsed.Ongoing -> parsed.startedAt
                            else -> null
                        }
                        if (created != null && created > newest) {
                            newest = created
                            if (!first) db.lichessCursor = newest
                        }
                    }
                    if (seen % BATCH == 0) progress("$label: $seen games read, ${counts.added} new")
                }
            }
        }
        if (first && newest > 0) db.lichessCursor = newest
        progress("$label: $seen games read, ${counts.added} new")

        // The games pending since earlier syncs: finished ones are stored,
        // unplayed or variant ones forgotten, the rest stay pending.
        val pending = db.pendingIds()
        for (ids in pending.chunked(IDS_PER_REQUEST)) {
            val parsed = exchange(
                "$LICHESS/api/games/export/_ids?$EXPORT_OPTIONS",
                "Lichess",
                "Lichess export by IDs not found.",
                ndjson + ("Content-Type" to "text/plain"),
                body = ids.joinToString(","),
            ) { conn -> conn.text().lines().filter { it.isNotBlank() }.map(Lichess::parse) }
            db.transaction { parsed.forEach { apply(db, it, counts, added) } }
            progress("$label: ${pending.size} pending games checked, ${counts.added} new")
        }
        return counts
    }

    private fun apply(db: AccountGames, parsed: Parsed, counts: SyncCounts, added: () -> Unit) {
        when (parsed) {
            is Parsed.Game -> {
                if (db.storeGame(parsed.record)) {
                    counts.added++
                    added()
                }
                if (db.account.site == Site.Lichess) db.deletePending(parsed.record.siteId)
            }
            is Parsed.Ongoing -> db.addPending(parsed.siteId, parsed.startedAt)
            is Parsed.Skipped -> {
                counts.skipped++
                if (db.account.site == Site.Lichess) parsed.siteId?.let(db::deletePending)
            }
            is Parsed.Rejected -> {
                counts.rejected++
                counts.unreadable += parsed.reason
            }
        }
    }

    private val ARCHIVE_URL = Regex("""^https://api\.chess\.com/pub/player/[^/]+/games/(\d{4})/(\d{2})$""")

    /** One archive month as fetched: null [body] when unchanged (304). */
    private class Fetched(val body: String?, val etag: String?, val lastModified: String?)

    /**
     * Chess.com's monthly archives hold finished games only. A month is
     * fetched again until it is over (plus [SETTLE]) and never after that;
     * unchanged months answer 304.
     */
    private fun syncChessCom(db: AccountGames, progress: (String) -> Unit, added: () -> Unit): SyncCounts {
        val counts = SyncCounts()
        val label = db.account.label
        val user = enc(db.account.username.lowercase())
        val list = exchange("$CHESSCOM/$user/games/archives", "Chess.com", "No Chess.com player \"${db.account.username}\".") {
            it.text()
        }
        val archives = runCatching {
            (json.parseToJsonElement(list).jsonObject["archives"] as JsonArray).map { (it as JsonPrimitive).content }
        }.getOrElse { throw SyncException("Chess.com sent an unreadable archive list.") }

        // Newest month first. Once as many games are stored as are kept,
        // older months never fetched are only marked complete, never to be
        // downloaded (they would be deleted at once); months already
        // followed are still fetched. The month that passes the limit is
        // stored whole: the oldest games beyond it go at the end.
        var full = false
        for (url in archives.asReversed()) {
            // Only Chess.com's own archive URLs are followed.
            val match = ARCHIVE_URL.find(url) ?: throw SyncException("Unexpected Chess.com archive URL: $url")
            val (year, month) = match.destructured
            val key = "$year-$month"
            val known = db.archive(key)
            if (known?.complete == true) continue
            if (full && known == null) {
                db.saveArchive(key, GamesDb.Archive(null, null, complete = true))
                continue
            }

            val conditions = buildMap {
                known?.etag?.let { put("If-None-Match", it) }
                known?.lastModified?.let { put("If-Modified-Since", it) }
            }
            val fetched = exchange(url, "Chess.com", "Chess.com archive $key not found.", conditions) { conn ->
                if (conn.responseCode == 304) Fetched(null, known?.etag, known?.lastModified)
                else Fetched(conn.text(), conn.getHeaderField("ETag"), conn.getHeaderField("Last-Modified"))
            }
            val complete = Instant.now().isAfter(
                YearMonth.of(year.toInt(), month.toInt()).plusMonths(1).atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC).plus(SETTLE),
            )
            if (fetched.body == null) {
                db.saveArchive(key, GamesDb.Archive(fetched.etag, fetched.lastModified, complete))
                continue
            }
            val games = runCatching {
                (json.parseToJsonElement(fetched.body).jsonObject["games"] as? JsonArray).orEmpty()
            }.getOrElse { throw SyncException("Chess.com sent an unreadable archive for $key.") }
            db.transaction {
                for (game in games) {
                    when (val parsed = ChessCom.parse(game)) {
                        is Parsed.Game -> if (db.storeGame(parsed.record)) {
                            counts.added++
                            added()
                        }
                        is Parsed.Rejected -> {
                            counts.rejected++
                            counts.unreadable += parsed.reason
                        }
                        else -> counts.skipped++
                    }
                }
                db.saveArchive(key, GamesDb.Archive(fetched.etag, fetched.lastModified, complete))
            }
            if (db.count() >= MAX_GAMES_PER_ACCOUNT) full = true
            progress("$label: $key, ${counts.added} new")
        }
        return counts
    }
}
