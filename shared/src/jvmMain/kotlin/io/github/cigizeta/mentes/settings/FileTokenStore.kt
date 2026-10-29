package io.github.cigizeta.mentes.settings

import java.io.File

/**
 * The token as a plain file in the user's own profile (%APPDATA%\Mentes on
 * Windows), readable only by that user by default. Not encrypted: that
 * would need a native bridge to DPAPI, not worth it for a token that can
 * only play correspondence moves.
 */
class FileTokenStore : TokenStore {
    private val file: File = run {
        val appData = System.getenv("APPDATA")
        val dir = if (appData != null) File(appData, "Mentes") else File(System.getProperty("user.home"), ".mentes")
        File(dir, "token")
    }

    override fun load(): String? = file.takeIf { it.isFile }?.readText()?.trim()?.ifEmpty { null }

    override fun save(token: String) {
        file.parentFile.mkdirs()
        file.writeText(token)
    }

    override fun clear() {
        file.delete()
    }
}
