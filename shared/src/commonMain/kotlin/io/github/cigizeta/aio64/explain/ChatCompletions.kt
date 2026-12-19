package io.github.cigizeta.aio64.explain

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.readLine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * Any server that speaks the OpenAI-compatible protocol and needs no API key
 * (Ollama, LM Studio, ...), through that protocol only: nothing here is
 * specific to one server. Aio64 never accepts a key: an app given to anyone
 * must not be able to run up a bill on someone's credit card. So no
 * `Authorization` header is ever sent, and a [baseUrl] that [EndpointUrl]
 * refuses is refused on every request.
 */
class ChatCompletions(
    baseUrl: String,
    override val model: String,
) : Explainer {
    private val base = baseUrl.trim().trimEnd('/')

    private companion object {
        /** One for all: a new one for every change in Settings would leave
         * its threads behind. */
        val client by lazy {
            HttpClient {
                expectSuccess = false
                install(HttpTimeout) {
                    connectTimeoutMillis = 15_000
                    // No byte for this long (before the first or between two): give up.
                    socketTimeoutMillis = 60_000
                }
            }
        }
    }

    override suspend fun stream(
        system: String,
        user: String,
        onReasoning: (String) -> Unit,
        onDelta: (String) -> Unit,
    ): String? {
        val body = buildJsonObject {
            put("model", model)
            put("stream", true)
            putJsonArray("messages") {
                addJsonObject { put("role", "system"); put("content", system) }
                addJsonObject { put("role", "user"); put("content", user) }
            }
        }
        return guarded {
            client.preparePost("$base/chat/completions") {
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }.execute { response ->
                if (!response.status.isSuccess()) throw ExplainException(httpMessage(response.status.value, response.bodyAsText()))
                val channel = response.bodyAsChannel()
                var finish: String? = null
                while (true) {
                    val line = channel.readLine() ?: break
                    when (val event = Sse.parse(line)) {
                        null -> continue
                        SseEvent.Done -> break
                        is SseEvent.Delta -> {
                            event.reasoning?.let(onReasoning)
                            event.text?.let(onDelta)
                            event.finishReason?.let { finish = it }
                        }
                    }
                }
                finish
            }
        }
    }

    /** A plain message on whether the endpoint answers and lists [model]. */
    suspend fun testConnection(): String = guarded {
        val response = client.get("$base/models")
        val text = response.bodyAsText()
        // The list is optional in practice: without it, questions may work.
        if (response.status.value == 404) {
            throw ExplainException(
                "The server answers, but has no list of models at this address. Most addresses end in /v1; " +
                    "if yours is right, Explain may work all the same.",
            )
        }
        if (!response.status.isSuccess()) throw ExplainException(httpMessage(response.status.value, text))
        val ids = runCatching {
            Json.parseToJsonElement(text).jsonObject["data"]!!.jsonArray.mapNotNull {
                (it as? JsonObject)?.get("id")?.jsonPrimitive?.content
            }
        }.getOrDefault(emptyList())
        when {
            ids.isEmpty() -> "Connected."
            model.isBlank() -> "Connected: ${ids.size} models available."
            ids.any { it == model || it.endsWith("/$model") } -> "Connected: model \"$model\" is available."
            else -> "Connected, but \"$model\" is not in the endpoint's list of ${ids.size} models."
        }
    }

    /** Runs [block] off the UI thread, where Android forbids any network
     * call, closing a connection included. */
    private suspend fun <T> guarded(block: suspend () -> T): T = try {
        EndpointUrl.refusal(base)?.let { throw ExplainException(it) }
        withContext(Dispatchers.Default) { block() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: ExplainException) {
        throw e
    } catch (e: HttpRequestTimeoutException) {
        throw ExplainException(SILENT)
    } catch (e: Exception) {
        val reason = e.message?.takeIf { it.isNotBlank() } ?: e::class.simpleName
        throw ExplainException(
            when {
                reason?.contains("connect timeout", ignoreCase = true) == true ->
                    "Could not reach the server: check the address, and that the server accepts other devices."
                reason?.contains("timeout", ignoreCase = true) == true -> SILENT
                else -> "Could not reach the endpoint: $reason"
            },
        )
    }

    private fun httpMessage(code: Int, body: String): String = when (code) {
        401, 403 -> "The server asks for a key: Aio64 never uses one."
        404 -> "Not found: check the base URL and the model name."
        429 -> "Rate limit or quota reached: ${Sse.serverMessage(body)}"
        else -> "The endpoint answered HTTP $code: ${Sse.serverMessage(body)}"
    }
}

private const val SILENT = "No answer from the endpoint for 60 seconds."
