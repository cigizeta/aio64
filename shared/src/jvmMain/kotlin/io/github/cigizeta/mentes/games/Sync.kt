package io.github.cigizeta.mentes.games

import io.github.cigizeta.mentes.settings.Account
import io.github.cigizeta.mentes.settings.Site
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneOffset

class SyncException(message: String) : Exception(message)

data class SyncCounts(var added: Int = 0, var skipped: Int = 0, var rejected: Int = 0)

/**
 * Fetches finished games of public accounts (no login, no token). Requests
 * go one at a time, as both sites ask, with a generic User-Agent naming the
 * app only (no personal details).
 */
object Sync {
    private const val USER_AGENT = "Mentes (desktop chess analysis app)"
    private const val LICHESS = "https://lichess.org"
    private const val CHESSCOM = "https://api.chess.com/pub/player"
    private const val BATCH = 100
    /** Lichess's limit for the export by IDs. */
    private const val IDS_PER_REQUEST = 300
    private const val CURSOR = "lichess_cursor"
    // Moves are needed; clocks, evaluations and openings are not stored.
    private const val EXPORT_OPTIONS = "moves=true&clocks=false&evals=false&opening=false&literate=false"
    /** Chess.com's data may refresh up to a day late: a month counts as
     * complete only this long after its end. */
    private val SETTLE: Duration = Duration.ofDays(2)

    private val http: HttpClient = HttpClient.newBuilder()
        .followRedirects(HttpClient.Redirect.NORMAL)
        .connectTimeout(Duration.ofSeconds(15))
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    private fun request(url: String): HttpRequest.Builder =
        HttpRequest.newBuilder(URI.create(url)).header("User-Agent", USER_AGENT).timeout(Duration.ofMinutes(10))

    private fun enc(s: String): String = URLEncoder.encode(s, Charsets.UTF_8).replace("+", "%20")

    private fun <T> send(req: HttpRequest, handler: HttpResponse.BodyHandler<T>, site: String): HttpResponse<T> = try {
        http.send(req, handler)
    } catch (e: IOException) {
        throw SyncException("Could not reach $site: ${e.message ?: e::class.simpleName}")
    }

    private fun check(status: Int, site: String, notFound: String) {
        when {
            status == 404 -> throw SyncException(notFound)
            status == 429 -> throw SyncException("$site asks to slow down: try again in a minute.")
            status !in 200..299 && status != 304 -> throw SyncException("$site answered HTTP $status.")
        }
    }

    /** Null if [account] exists on its site, else a plain message. */
    fun checkAccount(account: Account): String? {
        val (url, site) = when (account.site) {
            Site.Lichess -> "$LICHESS/api/user/${enc(account.username)}" to "Lichess"
            Site.ChessCom -> "$CHESSCOM/${enc(account.username.lowercase())}" to "Chess.com"
        }
        return try {
            val response = send(request(url).GET().build(), HttpResponse.BodyHandlers.discarding(), site)
            if (response.statusCode() == 404) "No $site player \"${account.username}\"." else {
                check(response.statusCode(), site, "No $site player \"${account.username}\".")
                null
            }
        } catch (e: SyncException) {
            e.message
        }
    }

    fun sync(db: AccountDb, progress: (String) -> Unit): SyncCounts = when (db.account.site) {
        Site.Lichess -> syncLichess(db, progress)
        Site.ChessCom -> syncChessCom(db, progress)
    }

    /**
     * Lichess's export filters by creation time, never by end, so a plain
     * cursor would miss a game created before the last sync but finished
     * after it (a correspondence game can last months). Hence: every game
     * created up to the cursor is either stored or listed in pending (its
     * ID only), and each sync re-checks the pending IDs.
     */
    private fun syncLichess(db: AccountDb, progress: (String) -> Unit): SyncCounts {
        val counts = SyncCounts()
        val label = db.account.label
        val cursor = db.getMeta(CURSOR)?.toLongOrNull() ?: 0L
        val since = if (cursor > 0) "&since=$cursor" else ""
        val url = "$LICHESS/api/games/user/${enc(db.account.username)}" +
            "?finished=true&ongoing=true&sort=dateAsc&$EXPORT_OPTIONS$since"
        val response = send(
            request(url).header("Accept", "application/x-ndjson").GET().build(),
            HttpResponse.BodyHandlers.ofLines(),
            "Lichess",
        )
        check(response.statusCode(), "Lichess", "No Lichess player \"${db.account.username}\".")

        var newest = cursor
        var seen = 0
        val batch = mutableListOf<Parsed>()
        fun flush() {
            db.transaction {
                for (parsed in batch) {
                    apply(db, parsed, counts)
                    val created = when (parsed) {
                        is Parsed.Game -> parsed.record.startedAt
                        is Parsed.Ongoing -> parsed.startedAt
                        else -> null
                    }
                    if (created != null && created > newest) newest = created
                }
                db.setMeta(CURSOR, newest.toString())
            }
            batch.clear()
            progress("$label: $seen games read, ${counts.added} new")
        }
        response.body().use { lines ->
            for (line in lines.iterator()) {
                if (line.isBlank()) continue
                seen++
                batch += Lichess.parse(line)
                if (batch.size >= BATCH) flush()
            }
        }
        flush()

        // The games pending since earlier syncs: finished ones are stored,
        // unplayed or variant ones forgotten, the rest stay pending.
        val pending = db.pendingIds()
        for (ids in pending.chunked(IDS_PER_REQUEST)) {
            val byIds = send(
                request("$LICHESS/api/games/export/_ids?$EXPORT_OPTIONS")
                    .header("Accept", "application/x-ndjson")
                    .header("Content-Type", "text/plain")
                    .POST(HttpRequest.BodyPublishers.ofString(ids.joinToString(",")))
                    .build(),
                HttpResponse.BodyHandlers.ofLines(),
                "Lichess",
            )
            check(byIds.statusCode(), "Lichess", "Lichess export by IDs not found.")
            val parsed = byIds.body().use { lines -> lines.toList().filter { it.isNotBlank() }.map(Lichess::parse) }
            db.transaction { parsed.forEach { apply(db, it, counts) } }
            progress("$label: ${pending.size} pending games checked, ${counts.added} new")
        }
        return counts
    }

    private fun apply(db: AccountDb, parsed: Parsed, counts: SyncCounts) {
        when (parsed) {
            is Parsed.Game -> {
                if (db.storeGame(parsed.record)) counts.added++
                if (db.account.site == Site.Lichess) db.deletePending(parsed.record.siteId)
            }
            is Parsed.Ongoing -> db.addPending(parsed.siteId, parsed.startedAt)
            is Parsed.Skipped -> {
                counts.skipped++
                if (db.account.site == Site.Lichess) parsed.siteId?.let(db::deletePending)
            }
            is Parsed.Rejected -> counts.rejected++
        }
    }

    private val ARCHIVE_URL = Regex("""^https://api\.chess\.com/pub/player/[^/]+/games/(\d{4})/(\d{2})$""")

    /**
     * Chess.com's monthly archives hold finished games only. A month is
     * fetched again until it is over (plus [SETTLE]) and never after that;
     * unchanged months answer 304.
     */
    private fun syncChessCom(db: AccountDb, progress: (String) -> Unit): SyncCounts {
        val counts = SyncCounts()
        val label = db.account.label
        val user = enc(db.account.username.lowercase())
        val list = send(request("$CHESSCOM/$user/games/archives").GET().build(), HttpResponse.BodyHandlers.ofString(), "Chess.com")
        check(list.statusCode(), "Chess.com", "No Chess.com player \"${db.account.username}\".")
        val archives = runCatching {
            (json.parseToJsonElement(list.body()).jsonObject["archives"] as JsonArray).map { (it as JsonPrimitive).content }
        }.getOrElse { throw SyncException("Chess.com sent an unreadable archive list.") }

        for (url in archives) {
            // Only Chess.com's own archive URLs are followed.
            val match = ARCHIVE_URL.find(url) ?: throw SyncException("Unexpected Chess.com archive URL: $url")
            val (year, month) = match.destructured
            val key = "$year-$month"
            val known = db.archive(key)
            if (known?.complete == true) continue

            val req = request(url).GET()
            known?.etag?.let { req.header("If-None-Match", it) }
            known?.lastModified?.let { req.header("If-Modified-Since", it) }
            val response = send(req.build(), HttpResponse.BodyHandlers.ofString(), "Chess.com")
            check(response.statusCode(), "Chess.com", "Chess.com archive $key not found.")
            val complete = Instant.now().isAfter(
                YearMonth.of(year.toInt(), month.toInt()).plusMonths(1).atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC).plus(SETTLE),
            )
            if (response.statusCode() == 304) {
                db.saveArchive(key, AccountDb.Archive(known?.etag, known?.lastModified, complete))
                continue
            }
            val games = runCatching {
                (json.parseToJsonElement(response.body()).jsonObject["games"] as? JsonArray).orEmpty()
            }.getOrElse { throw SyncException("Chess.com sent an unreadable archive for $key.") }
            db.transaction {
                for (game in games) {
                    when (val parsed = ChessCom.parse(game)) {
                        is Parsed.Game -> if (db.storeGame(parsed.record)) counts.added++
                        is Parsed.Rejected -> counts.rejected++
                        else -> counts.skipped++
                    }
                }
                val headers = response.headers()
                db.saveArchive(
                    key,
                    AccountDb.Archive(headers.firstValue("ETag").orElse(null), headers.firstValue("Last-Modified").orElse(null), complete),
                )
            }
            progress("$label: $key, ${counts.added} new")
        }
        return counts
    }
}
