package io.github.cigizeta.aio64.games

import io.github.cigizeta.aio64.localDateTime
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.Site
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LastSyncTest {
    private val alice = Account(Site.Lichess, "Alice")
    private val bob = Account(Site.Lichess, "Bob")
    private val file = Files.createTempDirectory("aio64-last-sync-test").resolve(GamesDb.FILE_NAME)

    @Test
    fun aSiteIsAsOldAsItsOldestAccount() = runBlocking {
        val games = LocalGames({ listOf(alice, bob) }, file)
        // Every site is listed, in alphabetical order, also without accounts.
        val noChessCom = SiteSync(Site.ChessCom, hasAccounts = false, at = null)

        GamesDb(file).use { it.setSyncedAt(alice, 2_000_000) }
        assertEquals(listOf(noChessCom, SiteSync(Site.Lichess, true, null)), games.lastSyncs())

        GamesDb(file).use { it.setSyncedAt(bob, 1_000_000) }
        assertEquals(listOf(noChessCom, SiteSync(Site.Lichess, true, localDateTime(1_000_000))), games.lastSyncs())
    }

    @Test
    fun aDeletedAccountStartsUnsynced() {
        GamesDb(file).use { db ->
            db.of(alice)
            db.setSyncedAt(alice, 1_000_000)
            assertEquals(1_000_000L, db.syncedAt(alice))
            db.deleteAccount(alice)
            assertNull(db.syncedAt(alice))
        }
    }

    @Test
    fun theLines() {
        assertEquals("Chess.com last synced at 2026-12-23 17:43:50", SiteSync(Site.ChessCom, true, "2026-12-23 17:43:50").line)
        assertEquals("Lichess: not fully synced yet", SiteSync(Site.Lichess, true, null).line)
        assertEquals("Lichess: no monitored account", SiteSync(Site.Lichess, false, null).line)
    }

    @Test
    fun dueAfterADay() {
        val day = 86_400_000L
        assertTrue(isSyncDue(null, now = day))
        assertFalse(isSyncDue(day, now = day))
        assertFalse(isSyncDue(day, now = 2 * day - 1))
        assertTrue(isSyncDue(day, now = 2 * day))
        assertTrue(isSyncDue(2 * day, now = day), "the clock was set back")
    }
}
