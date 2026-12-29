package io.github.cigizeta.aio64.settings

import io.github.cigizeta.aio64.cpuCores
import io.github.cigizeta.aio64.defaultEngineOptions
import io.github.cigizeta.aio64.lichess.SeekChoices
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Everything Aio64 remembers between runs except the Lichess token, which
 * lives in the operating system's credential store. The engine is bundled,
 * so no path is kept (older files' `enginePath` is ignored on reading). */
@Serializable
data class Settings(
    /** The engine options, or null for the platform defaults. */
    val engine: EngineOptions? = null,
    /** The AI app chosen last, by the system's name for it. */
    val aiApp: String? = null,
    /** The monitored accounts: their finished games are synced. */
    val accounts: List<Account> = emptyList(),
    /** The Lichess account that owns the one Lichess token, or null when
     * there is none. Always one of [accounts]. */
    val lichessTokenOwner: String? = null,
    /** When that token expires (epoch milliseconds), or null: no token,
     * never, or not known (tokens set before this was kept). */
    val lichessTokenExpires: Long? = null,
    /** The last choices of a new Lichess seek. */
    val seek: SeekChoices = SeekChoices(),
    /** The Lichess accounts whose games TV shows: independent of [accounts],
     * the monitored ones; an account can be in both lists. Only bots until
     * 2026-12-25: the file keeps the old name, so the list is not lost. */
    @SerialName("watchedBots")
    val watchedAccounts: List<String> = emptyList(),
    /** Whether moves make a sound, on every board (☰). */
    val sound: Boolean = false,
    /** Whether the Explorer shows the table of lines, not the list of moves. */
    val explorerLines: Boolean = false,
    /** The GitHub repository the notes are saved in, as "owner/name", or
     * null: on this device alone. */
    val notesRepository: String? = null,
) {
    /** The options the engine runs with: the saved ones, or the defaults,
     * within the allowed ranges. */
    fun engineOptions(): EngineOptions = (engine ?: defaultEngineOptions()).normalized(cpuCores)
}

@Serializable
data class Account(val site: Site, val username: String)

@Serializable
/** In the order of the sites' names, so no site is favored: Chess.com, then
 * Lichess (developer). Accounts and the choice of site follow it. Stored by
 * name, never by position: the order can change. */
enum class Site { ChessCom, Lichess }

/** One secret in the operating system's credential store. */
interface SecretStore {
    fun load(): String?
    fun save(secret: String)
    fun delete()
}
