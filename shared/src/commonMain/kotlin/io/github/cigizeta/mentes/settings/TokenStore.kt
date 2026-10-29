package io.github.cigizeta.mentes.settings

/** Where the Lichess token lives on this device; never in the repository. */
interface TokenStore {
    fun load(): String?
    fun save(token: String)
    fun clear()
}
