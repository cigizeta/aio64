package io.github.cigizeta.mentes.lichess

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.prepareGet
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.utils.io.readUTF8Line
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlin.coroutines.cancellation.CancellationException

private const val LICHESS = "https://lichess.org"

/** A failure worth showing to the user as is. */
class LichessException(message: String) : Exception(message)

/**
 * Read-only calls for M1. The HTTP engine is the one on the platform's
 * classpath: OkHttp on Android, the JDK client on desktop. The token is
 * never logged.
 */
class LichessClient(private val token: String) {
    private val http = HttpClient {
        install(ContentNegotiation) { json(LichessJson) }
    }

    /** Owner and scopes of the token; null when Lichess does not know it. */
    suspend fun testToken(): TokenInfo? = call {
        val response = http.post("$LICHESS/api/token/test") {
            contentType(ContentType.Text.Plain)
            setBody(token)
        }
        response.check()
        response.body<Map<String, TokenInfo?>>()[token]
    }

    suspend fun account(): Account = call {
        val response = http.get("$LICHESS/api/account") { bearerAuth(token) }
        response.check()
        response.body()
    }

    suspend fun playing(): Playing = call {
        val response = http.get("$LICHESS/api/account/playing") { bearerAuth(token) }
        response.check()
        response.body()
    }

    /**
     * The game as it stands: only the stream's first line (`gameFull`) is
     * read, then the connection is closed. Keeping the stream open for live
     * updates comes with playing moves.
     */
    suspend fun gameFull(gameId: String): GameFull = call {
        var result: GameFull? = null
        http.prepareGet("$LICHESS/api/board/game/stream/$gameId") { bearerAuth(token) }.execute { response ->
            response.check()
            val channel = response.bodyAsChannel()
            while (result == null) {
                val line = channel.readUTF8Line() ?: break
                if (line.isNotBlank()) result = LichessJson.decodeFromString<GameFull>(line)
            }
        }
        result ?: throw LichessException("Lichess sent no game data.")
    }

    fun close() = http.close()

    private suspend fun HttpResponse.check() {
        if (status.isSuccess()) return
        throw LichessException(
            when (status.value) {
                401 -> "Your Lichess token no longer works; enter a new one in Settings."
                429 -> "Lichess rate limit; try again in a minute."
                else -> "Lichess answered HTTP ${status.value}."
            },
        )
    }

    private suspend fun <T> call(block: suspend () -> T): T =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: LichessException) {
            throw e
        } catch (e: Exception) {
            throw LichessException("Cannot reach Lichess. Check the network connection.")
        }
}
