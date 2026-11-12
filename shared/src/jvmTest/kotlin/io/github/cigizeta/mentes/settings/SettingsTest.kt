package io.github.cigizeta.mentes.settings

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SettingsTest {
    private fun tempDir() = Files.createTempDirectory("mentes-settings-test")

    @Test
    fun missingFileGivesDefaults() {
        assertEquals(Settings(), SettingsStore(tempDir()).load())
    }

    @Test
    fun roundTrip() {
        val dir = tempDir()
        val settings = Settings(
            enginePath = "C:\\engines\\stockfish.exe",
            explainBaseUrl = "https://example.invalid/v1",
            explainModel = "some-model",
            accounts = listOf(Account(Site.Lichess, "alice"), Account(Site.ChessCom, "bob")),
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
        Files.writeString(dir.resolve("settings.json"), """{"explainModel": "m", "future": 1}""")
        assertEquals(Settings(explainModel = "m"), SettingsStore(dir).load())
    }

    /** Runs against the real Credential Manager (Windows only), under a
     * target used by nothing else, and removes it at the end. */
    @Test
    fun credentialStoreRoundTrip() {
        if (!System.getProperty("os.name").startsWith("Windows")) return
        val store = CredentialStore("Mentes/Test")
        store.delete()
        assertNull(store.load())
        store.save("not-a-real-key-é")
        assertEquals("not-a-real-key-é", store.load())
        store.delete()
        assertNull(store.load())
    }
}
