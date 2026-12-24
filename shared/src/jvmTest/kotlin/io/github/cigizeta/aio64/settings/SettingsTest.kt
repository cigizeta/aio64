package io.github.cigizeta.aio64.settings

import io.github.cigizeta.aio64.lichess.SeekChoices
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SettingsTest {
    private fun tempDir() = Files.createTempDirectory("aio64-settings-test")

    @Test
    fun missingFileGivesDefaults() {
        assertEquals(Settings(), SettingsStore(tempDir()).load())
    }

    @Test
    fun roundTrip() {
        val dir = tempDir()
        val settings = Settings(
            engine = EngineOptions(lines = 5, depth = null, threads = 2, hashMb = 512),
            aiApp = "some.app",
            accounts = listOf(Account(Site.Lichess, "alice"), Account(Site.ChessCom, "bob")),
            seek = SeekChoices(days = 7, rated = false, below = 100, above = 200),
            watchedBots = listOf("BotA", "BotB"),
        )
        SettingsStore(dir).save(settings)
        assertEquals(settings, SettingsStore(dir).load())
        assertTrue(Files.notExists(dir.resolve("settings.json.tmp")))
    }

    @Test
    fun corruptFileIsKeptAsideAndDefaultsReturned() {
        val dir = tempDir()
        Files.writeString(dir.resolve("settings.json"), "{ not json")
        assertEquals(Settings(), SettingsStore(dir).load())
        assertTrue(Files.exists(dir.resolve("settings.json.bad")))
        assertTrue(Files.notExists(dir.resolve("settings.json")))
    }

    @Test
    fun unknownFieldsAreIgnored() {
        val dir = tempDir()
        Files.writeString(dir.resolve("settings.json"), """{"explainModel": "m", "aiApp": "a", "future": 1}""")
        assertEquals(Settings(aiApp = "a"), SettingsStore(dir).load())
    }

    /** A v1 file named an engine path; the engine is now bundled, so the
     * path is dropped and the engine options are the defaults. */
    @Test
    fun oldEnginePathIsIgnored() {
        val dir = tempDir()
        Files.writeString(dir.resolve("settings.json"), """{"enginePath": "C:\\engines\\stockfish.exe"}""")
        val settings = SettingsStore(dir).load()
        assertNull(settings.engine)
        assertEquals(EngineOptions.desktopDefaults(Runtime.getRuntime().availableProcessors()), settings.engineOptions())
    }

    @Test
    fun engineOptionsAreBroughtIntoRange() {
        val wild = EngineOptions(lines = 9, depth = 99, threads = 64, hashMb = 300)
        assertEquals(EngineOptions(lines = 3, depth = 40, threads = 8, hashMb = 256), wild.normalized(cores = 8))
        // At most three lines now: a saved 4 or 5 reads as 3.
        assertEquals(3, EngineOptions(5, 24, 1, 64).normalized(cores = 8).lines)
        assertEquals(3, EngineOptions(4, 24, 1, 64).normalized(cores = 8).lines)
        assertEquals(2, EngineOptions(2, 24, 1, 64).normalized(cores = 8).lines)
        val low = EngineOptions(lines = 0, depth = 5, threads = 0, hashMb = 1)
        assertEquals(EngineOptions(lines = 1, depth = 20, threads = 1, hashMb = 16), low.normalized(cores = 8))
        // The phone's lower memory limit.
        assertEquals(256, EngineOptions(3, 24, 2, 1024).normalized(cores = 8, maxHashMb = 256).hashMb)
        assertEquals(64, EngineOptions(3, 24, 2, 64).normalized(cores = 8, maxHashMb = 256).hashMb)
        // Infinite stays infinite.
        assertNull(EngineOptions(3, null, 2, 64).normalized(cores = 8).depth)
    }

    @Test
    fun infiniteOffReturnsToThePreviousDepth() {
        val before = EngineOptions(lines = 3, depth = 30, threads = 1, hashMb = 64)
        val infinite = before.toggleInfinite(default = 24)
        assertNull(infinite.depth)
        // The previous depth survives the file and the range check.
        val dir = tempDir()
        SettingsStore(dir).save(Settings(engine = infinite))
        val loaded = SettingsStore(dir).load().engine!!.normalized(cores = 8)
        assertEquals(before, loaded.toggleInfinite(default = 24))
        // Unknown (a file from before it was remembered): the default.
        assertEquals(24, EngineOptions(3, null, 1, 64).toggleInfinite(default = 24).depth)
    }

    @Test
    fun desktopDefaults() {
        assertEquals(EngineOptions(lines = 3, depth = 30, threads = 4, hashMb = 256), EngineOptions.desktopDefaults(8))
        assertEquals(1, EngineOptions.desktopDefaults(1).threads)
    }

    /** Runs against the real Credential Manager (Windows only), under a
     * target used by nothing else, and removes it at the end. */
    @Test
    fun credentialStoreRoundTrip() {
        if (!System.getProperty("os.name").startsWith("Windows")) return
        val store = CredentialStore("Aio64/Test")
        store.delete()
        assertNull(store.load())
        store.save("not-a-real-key-é")
        assertEquals("not-a-real-key-é", store.load())
        store.delete()
        assertNull(store.load())
    }
}
