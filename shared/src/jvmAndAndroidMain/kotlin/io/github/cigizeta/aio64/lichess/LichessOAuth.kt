package io.github.cigizeta.aio64.lichess

import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * Gets a token from Lichess without copying one (OAuth with PKCE, which
 * needs no registration and no secret in the app):
 *
 * 1. The browser opens [authorizeUrl]; the user authorizes the app there.
 * 2. Lichess opens [redirect] with a one-time code and the attempt's state.
 * 3. [token] exchanges the code for the token. That needs the attempt's
 *    verifier, which never left the app: another app that caught the code
 *    cannot use it.
 *
 * [redirect]: Android's own scheme ([REDIRECT]); the desktop's, a
 * short-lived address on this computer (`http://127.0.0.1:<port>/...`).
 */
class LichessOAuth(
    private val base: String = "https://lichess.org",
    private val redirect: String = REDIRECT,
) {
    companion object {
        /** Where Lichess sends the answer. Android's manifest has it too.
         * Lichess wants a scheme with dots for an app. */
        const val REDIRECT = "io.github.cigizeta.aio64://lichess-token"
        private const val CLIENT_ID = "io.github.cigizeta.aio64"
    }

    /** One try at getting a token: the answer must carry [state], and
     * [verifier] stays in the app. */
    class Attempt(val verifier: String, val state: String) {
        constructor() : this(random(), random())

        private companion object {
            fun random(): String = base64(ByteArray(32).also { SecureRandom().nextBytes(it) })
        }
    }

    fun authorizeUrl(attempt: Attempt): String {
        val challenge = base64(MessageDigest.getInstance("SHA-256").digest(attempt.verifier.toByteArray()))
        return "$base/oauth?" + form(
            "response_type" to "code",
            "client_id" to CLIENT_ID,
            "redirect_uri" to redirect,
            "code_challenge_method" to "S256",
            "code_challenge" to challenge,
            "scope" to REQUIRED_SCOPES.sorted().joinToString(" "),
            "state" to attempt.state,
        )
    }

    /** The token for the answer's [code]. Blocking. */
    fun token(code: String, verifier: String): String {
        val body = lichessRequest("$base/api/token") {
            post(
                "application/x-www-form-urlencoded",
                form(
                    "grant_type" to "authorization_code",
                    "code" to code,
                    "code_verifier" to verifier,
                    "redirect_uri" to redirect,
                    "client_id" to CLIENT_ID,
                ),
            )
        }
        return LichessPlay.accessToken(body) ?: throw LichessException("Lichess sent no token: try again.")
    }

    /** Makes Lichess forget [token]. One it already forgot is fine. Blocking. */
    fun revoke(token: String) {
        lichessRequest("$base/api/token", alsoFine = 401) {
            requestMethod = "DELETE"
            setRequestProperty("Authorization", "Bearer $token")
        }
    }

    // The charset by name: the overload taking a Charset needs Android 13.
    private fun form(vararg fields: Pair<String, String>): String =
        fields.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8").replace("+", "%20")}" }
}

private fun base64(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
