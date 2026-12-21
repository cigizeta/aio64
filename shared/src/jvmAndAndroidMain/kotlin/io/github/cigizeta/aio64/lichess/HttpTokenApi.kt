package io.github.cigizeta.aio64.lichess

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

/** [TokenApi] over HTTP for a [token] not stored yet. */
class HttpTokenApi(
    private val token: String,
    private val base: String = "https://lichess.org",
) : TokenApi {
    override fun accountName(): String {
        val body = lichessRequest("$base/api/account") { setRequestProperty("Authorization", "Bearer $token") }
        return LichessPlay.accountName(body) ?: throw LichessException("Lichess sent an unreadable account.")
    }

    // Takes the tokens as plain text, comma-separated; needs no login.
    override fun tokenInfo(token: String): TokenInfo? =
        LichessPlay.tokenInfo(lichessRequest("$base/api/token/test") { post("text/plain", token) }, token)
}

internal fun HttpURLConnection.post(contentType: String, body: String) {
    requestMethod = "POST"
    doOutput = true
    setRequestProperty("Content-Type", contentType)
    outputStream.use { it.write(body.toByteArray()) }
}

/**
 * One request to Lichess; returns the answer's body. [prepare] sets it up,
 * and sends its body if it has one. [alsoFine] is an error status that is
 * no error here: the body is then empty. On HttpURLConnection, since Android
 * has no java.net.http. The User-Agent names the app only, and no message
 * carries a token.
 */
internal fun lichessRequest(url: String, alsoFine: Int? = null, prepare: HttpURLConnection.() -> Unit): String {
    val connection = URI.create(url).toURL().openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 15_000
        connection.readTimeout = 15_000
        connection.setRequestProperty("User-Agent", "Aio64 (chess analysis app)")
        connection.setRequestProperty("Accept", "application/json")
        connection.prepare()
        val status = connection.responseCode
        if (status == alsoFine) return ""
        when (status) {
            in 200..299 -> return connection.inputStream.use { it.readBytes().decodeToString() }
            401 -> throw LichessException("Lichess refused the token: it may have been revoked.")
            429 -> throw LichessException("Lichess asks to slow down: try again in a minute.")
            else -> throw LichessException("Lichess answered HTTP $status.")
        }
    } catch (e: IOException) {
        throw LichessException("Could not reach Lichess: check the connection.", offline = true)
    } finally {
        connection.disconnect()
    }
}
