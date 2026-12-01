package io.github.cigizeta.aio64.players

import io.github.cigizeta.aio64.settings.Site
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/**
 * Public profiles from both sites, no token, one request at a time, with a
 * generic User-Agent naming the app only (no personal details). Chess.com
 * is never rate limited at one request at a time.
 */
class HttpProfiles : Profiles {
    private val http: HttpClient = HttpClient.newBuilder()
        .followRedirects(HttpClient.Redirect.NORMAL)
        .connectTimeout(Duration.ofSeconds(15))
        .build()

    private val lock = Any()

    override fun profile(site: Site, username: String): PlayerProfile? = synchronized(lock) {
        read(site, username)?.let { it.copy(country = it.country?.let(::countryName)) }
    }

    override fun suggest(term: String): List<io.github.cigizeta.aio64.lichess.PlayerHit> = synchronized(lock) {
        val body = get("https://lichess.org/api/player/autocomplete?object=true&term=${enc(term)}", "Lichess")
        body?.let { io.github.cigizeta.aio64.lichess.LichessPlay.autocomplete(it) }.orEmpty()
    }

    /**
     * "IQ" -> "Iraq". Both sites give two-letter codes, plus a few of their
     * own (Chess.com "XE" for England, Lichess "GB-SCT", "_earth"...): those
     * stay as given rather than guessed.
     */
    private fun countryName(code: String): String {
        if (code.length != 2 || !code.all { it.isLetter() }) return code
        val name = java.util.Locale.of("", code.uppercase()).getDisplayCountry(java.util.Locale.ENGLISH)
        return name.takeIf { it.isNotBlank() && !it.equals(code, ignoreCase = true) } ?: code
    }

    private fun read(site: Site, username: String): PlayerProfile? {
        return when (site) {
            Site.Lichess -> get("https://lichess.org/api/user/${enc(username)}", "Lichess")
                ?.let { ProfileParsers.lichess(it) ?: throw ProfileException("Lichess sent an unreadable profile.") }
            Site.ChessCom -> {
                // Chess.com's player URLs take the name in lower case.
                val base = "https://api.chess.com/pub/player/${enc(username.lowercase())}"
                val player = get(base, "Chess.com") ?: return null
                // Without stats the card still shows, with no ratings.
                val stats = runCatching { get("$base/stats", "Chess.com") }.getOrNull()
                ProfileParsers.chessCom(player, stats) ?: throw ProfileException("Chess.com sent an unreadable profile.")
            }
        }
    }

    /** The body, or null on 404 (no such player). */
    private fun get(url: String, site: String): String? {
        val request = HttpRequest.newBuilder(URI.create(url))
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .timeout(Duration.ofSeconds(30))
            .GET()
            .build()
        val response = try {
            http.send(request, HttpResponse.BodyHandlers.ofString())
        } catch (e: IOException) {
            throw ProfileException("Could not reach $site: ${e.message ?: e::class.simpleName}")
        }
        return when (val status = response.statusCode()) {
            404 -> null
            429 -> throw ProfileException("$site asks to slow down: try again in a minute.")
            in 200..299 -> response.body()
            else -> throw ProfileException("$site answered HTTP $status.")
        }
    }

    private fun enc(s: String): String = URLEncoder.encode(s, Charsets.UTF_8).replace("+", "%20")

    private companion object {
        const val USER_AGENT = "Aio64 (desktop chess analysis app)"
    }
}
