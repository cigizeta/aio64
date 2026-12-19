package io.github.cigizeta.aio64.lichess

import io.github.cigizeta.aio64.games.MAX_ACCOUNTS
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.Settings
import io.github.cigizeta.aio64.settings.Site

/**
 * The one Lichess token: at most one in the app (against abuse such as
 * rating farming with several accounts), owned by one synced Lichess
 * account. The token itself lives in the credential store; Settings keeps
 * only its owner.
 */
object LichessToken {
    sealed interface Check {
        /** The token works; [owner] is its Lichess account, [expires] when
         * it stops working (epoch milliseconds, null for never). */
        data class Ok(val owner: String, val expires: Long? = null) : Check
        data class Refused(val message: String) : Check
    }

    /** Lichess's page with the apps the user authorized, where they are
     * revoked. The page of the API access tokens lists only those created
     * by hand. */
    const val MANAGE_URL = "https://lichess.org/account/security"

    /**
     * Checks [token] with Lichess: known, with exactly the scopes Aio64
     * needs (more would only make a stolen token more harmful), and whose
     * owner is [api]'s account ([api] must use [token]). Blocking.
     */
    fun check(api: TokenApi, token: String): Check = try {
        val info = api.tokenInfo(token)
        val scopes = info?.scopes.orEmpty()
        val needed = REQUIRED_SCOPES.sorted().joinToString(", ")
        when {
            info == null ->Check.Refused("Lichess does not know this token.")
            !scopes.containsAll(REQUIRED_SCOPES) -> Check.Refused(
                "The token lacks: ${(REQUIRED_SCOPES - scopes).sorted().joinToString(", ")}. Create one with $needed.",
            )
            scopes != REQUIRED_SCOPES -> Check.Refused(
                "The token allows more than Aio64 needs: ${(scopes - REQUIRED_SCOPES).sorted().joinToString(", ")}. " +
                    "Create one with only $needed.",
            )
            else -> Check.Ok(api.accountName(), info.expires)
        }
    } catch (e: LichessException) {
        Check.Refused(e.message ?: "Lichess could not check the token.")
    }

    /**
     * [settings] with [owner]'s token: the account is added when it is not
     * synced yet. Null when that would exceed the account cap.
     */
    fun withOwner(settings: Settings, owner: String, expires: Long? = null): Settings? {
        val existing = settings.accounts.firstOrNull { it.site == Site.Lichess && it.username.equals(owner, ignoreCase = true) }
        if (existing != null) return settings.copy(lichessTokenOwner = existing.username, lichessTokenExpires = expires)
        if (settings.accounts.size >= MAX_ACCOUNTS) return null
        return settings.copy(
            accounts = settings.accounts + Account(Site.Lichess, owner),
            lichessTokenOwner = owner,
            lichessTokenExpires = expires,
        )
    }

    fun withoutToken(settings: Settings): Settings = settings.copy(lichessTokenOwner = null, lichessTokenExpires = null)

    /** True when deleting [account] must also delete the token. */
    fun ownedBy(settings: Settings, account: Account): Boolean =
        account.site == Site.Lichess && settings.lichessTokenOwner.equals(account.username, ignoreCase = true)

    /** [settings] without [account]; the token goes with its owner. */
    fun withoutAccount(settings: Settings, account: Account): Settings =
        (if (ownedBy(settings, account)) withoutToken(settings) else settings).copy(accounts = settings.accounts - account)

    /**
     * Startup: the owner and the stored token must agree. An owner without
     * a token, or one no longer among the accounts, is cleared; the caller
     * deletes a stored token when the result has no owner.
     */
    fun consistent(settings: Settings, hasToken: Boolean): Settings {
        val owner = settings.lichessTokenOwner ?: return settings
        val synced = settings.accounts.any { it.site == Site.Lichess && it.username.equals(owner, ignoreCase = true) }
        return if (hasToken && synced) settings else withoutToken(settings)
    }
}
