package io.github.cigizeta.aio64.games

import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.Site
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder

/**
 * Asks a site whether an account exists: public data, no login, a generic
 * User-Agent naming the app only. On HttpURLConnection, since Android has no
 * java.net.http. The addresses are parameters for the tests.
 */
class AccountCheck(
    private val lichess: String = "https://lichess.org/api/user",
    private val chessCom: String = "https://api.chess.com/pub/player",
) {
    /** Null if [account] exists on its site, else a plain message. Blocking. */
    fun check(account: Account): String? {
        val site = account.site.title
        val url = when (account.site) {
            Site.Lichess -> "$lichess/${enc(account.username)}"
            Site.ChessCom -> "$chessCom/${enc(account.username.lowercase())}"
        }
        val status = try {
            status(url)
        } catch (e: IOException) {
            return "Could not reach $site: check the connection."
        }
        return when (status) {
            in 200..299 -> null
            404 -> "No $site player \"${account.username}\"."
            429 -> "$site asks to slow down: try again in a minute."
            else -> "$site answered HTTP $status."
        }
    }

    private fun status(url: String): Int {
        val connection = URI.create(url).toURL().openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("User-Agent", "Aio64 (chess analysis app)")
            return connection.responseCode
        } finally {
            connection.disconnect()
        }
    }

    // The charset by name: the overload taking a Charset needs Android 13.
    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
}
