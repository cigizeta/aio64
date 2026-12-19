package io.github.cigizeta.aio64.lichess

import io.github.cigizeta.aio64.games.MAX_ACCOUNTS
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.Settings
import io.github.cigizeta.aio64.settings.Site
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LichessTokenTest {
    // A placeholder key, not shaped like a real token.
    private val token = "TOKEN"

    @Test
    fun checkNeedsAKnownTokenWithExactlyTheScopes() {
        val api = FakeLichessApi().apply { account = "Alice" }
        assertIs<LichessToken.Check.Refused>(LichessToken.check(api, token))

        api.scopes = mapOf(token to setOf("board:play"))
        val missing = assertIs<LichessToken.Check.Refused>(LichessToken.check(api, token))
        assertTrue("challenge:read" in missing.message && "challenge:write" in missing.message)

        api.scopes = mapOf(token to REQUIRED_SCOPES + "email:read")
        val extra = assertIs<LichessToken.Check.Refused>(LichessToken.check(api, token))
        assertTrue("email:read" in extra.message)

        api.scopes = mapOf(token to REQUIRED_SCOPES)
        assertEquals(LichessToken.Check.Ok("Alice"), LichessToken.check(api, token))
    }

    @Test
    fun ownerIsASyncedAccountAddedIfNeeded() {
        val alice = Account(Site.Lichess, "Alice")
        val known = Settings(accounts = listOf(alice))
        // Case does not matter; the synced spelling is kept.
        assertEquals("Alice", LichessToken.withOwner(known, "alice")!!.lichessTokenOwner)
        assertEquals(1, LichessToken.withOwner(known, "alice")!!.accounts.size)

        val added = LichessToken.withOwner(known, "Bob")!!
        assertEquals("Bob", added.lichessTokenOwner)
        assertEquals(listOf(alice, Account(Site.Lichess, "Bob")), added.accounts)

        // A Chess.com account with the same name is not the owner.
        val chessCom = Settings(accounts = listOf(Account(Site.ChessCom, "Bob")))
        assertEquals(2, LichessToken.withOwner(chessCom, "Bob")!!.accounts.size)
    }

    @Test
    fun refusedAtTheAccountCap() {
        val full = Settings(accounts = (1..MAX_ACCOUNTS).map { Account(Site.ChessCom, "p$it") })
        assertNull(LichessToken.withOwner(full, "Bob"))
        // An account already synced needs no room.
        val withBob = Settings(accounts = full.accounts.dropLast(1) + Account(Site.Lichess, "Bob"))
        assertEquals("Bob", LichessToken.withOwner(withBob, "Bob")!!.lichessTokenOwner)
    }

    @Test
    fun deletingTheOwnerDeletesTheToken() {
        val alice = Account(Site.Lichess, "Alice")
        val carol = Account(Site.ChessCom, "Carol")
        val settings = Settings(accounts = listOf(alice, carol), lichessTokenOwner = "Alice", lichessTokenExpires = 1)
        assertTrue(LichessToken.ownedBy(settings, alice))
        assertEquals(Settings(accounts = listOf(carol)), LichessToken.withoutAccount(settings, alice))
        assertEquals("Alice", LichessToken.withoutAccount(settings, carol).lichessTokenOwner)
    }

    @Test
    fun startupKeepsOwnerAndTokenInStep() {
        val alice = Account(Site.Lichess, "Alice")
        val settings = Settings(accounts = listOf(alice), lichessTokenOwner = "Alice")
        assertEquals("Alice", LichessToken.consistent(settings, hasToken = true).lichessTokenOwner)
        assertNull(LichessToken.consistent(settings, hasToken = false).lichessTokenOwner)
        assertNull(LichessToken.consistent(settings.copy(accounts = emptyList()), hasToken = true).lichessTokenOwner)
    }
}
