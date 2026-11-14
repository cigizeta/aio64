package io.github.cigizeta.mentes.settings

import kotlinx.serialization.Serializable

/** Everything Mentes remembers between runs except the Explain key, which
 * lives in the operating system's credential store. */
@Serializable
data class Settings(
    /** Full path to the Stockfish executable, or null if not set. */
    val enginePath: String? = null,
    /** OpenAI-compatible base URL, e.g. https://api.openai.com/v1. */
    val explainBaseUrl: String = "",
    val explainModel: String = "",
    val accounts: List<Account> = emptyList(),
)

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
