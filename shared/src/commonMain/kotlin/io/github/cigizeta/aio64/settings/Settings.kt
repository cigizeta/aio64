package io.github.cigizeta.aio64.settings

import io.github.cigizeta.aio64.cpuCores
import io.github.cigizeta.aio64.defaultEngineOptions
import kotlinx.serialization.Serializable

/** Everything Aio64 remembers between runs except the Explain key, which
 * lives in the operating system's credential store. The engine is bundled,
 * so no path is kept (older files' `enginePath` is ignored on reading). */
@Serializable
data class Settings(
    /** The engine options, or null for the platform defaults. */
    val engine: EngineOptions? = null,
    /** OpenAI-compatible base URL, e.g. https://api.openai.com/v1. */
    val explainBaseUrl: String = "",
    val explainModel: String = "",
    val accounts: List<Account> = emptyList(),
) {
    /** The options the engine runs with: the saved ones, or the defaults,
     * within the allowed ranges. */
    fun engineOptions(): EngineOptions = (engine ?: defaultEngineOptions()).normalized(cpuCores)
}

@Serializable
data class Account(val site: Site, val username: String)

@Serializable
enum class Site { Lichess, ChessCom }

/** Where the Explain API key is kept. */
interface SecretStore {
    fun load(): String?
    fun save(secret: String)
    fun delete()
}
