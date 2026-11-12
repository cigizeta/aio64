package io.github.cigizeta.mentes.explain

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.readUTF8Line
import kotlinx.coroutines.CancellationException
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
 * An OpenAI-compatible chat completions endpoint (OpenAI, OpenRouter,
 * Ollama, LM Studio, Google AI Studio's compatible endpoint, ...). The key
 * may be null for local servers that need none. The key is never logged
 * and never part of an error message.
 */
class ChatCompletions(
    baseUrl: String,
    override val model: String,
    private val apiKey: String?,
) : Explainer {
    private val base = baseUrl.trim().trimEnd('/')

    private val client = HttpClient {
        expectSuccess = false
        install(HttpTimeout) {
            connectTimeoutMillis = 15_000
            // No byte for this long (before the first or between two): give up.
            socketTimeoutMillis = 60_000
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
                apiKey?.takeIf { it.isNotBlank() }?.let { header(HttpHeaders.Authorization, "Bearer $it") }
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }.execute { response ->
                if (!response.status.isSuccess()) throw ExplainException(httpMessage(response.status.value, response.bodyAsText()))
                val channel = response.bodyAsChannel()
                var finish: String? = null
                while (true) {
                    val line = channel.readUTF8Line() ?: break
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
        val response = client.get("$base/models") {
            apiKey?.takeIf { it.isNotBlank() }?.let { header(HttpHeaders.Authorization, "Bearer $it") }
        }
        val text = response.bodyAsText()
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

    private suspend fun <T> guarded(block: suspend () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: ExplainException) {
        throw e
    } catch (e: HttpRequestTimeoutException) {
        throw ExplainException("No answer from the endpoint for 60 seconds.")
    } catch (e: Exception) {
        val reason = e.message?.takeIf { it.isNotBlank() } ?: e::class.simpleName
        if (reason?.contains("timeout", ignoreCase = true) == true) {
            throw ExplainException("No answer from the endpoint for 60 seconds.")
        }
        throw ExplainException("Could not reach the endpoint: $reason")
    }

    private fun httpMessage(code: Int, body: String): String = when (code) {
        401, 403 -> "The API key was rejected."
        404 -> "Not found: check the base URL and the model name."
        429 -> "Rate limit or quota reached: ${Sse.serverMessage(body)}"
        else -> "The endpoint answered HTTP $code: ${Sse.serverMessage(body)}"
    }
}
