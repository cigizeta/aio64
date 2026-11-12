package io.github.cigizeta.mentes.settings

import kotlinx.serialization.json.Json
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/** settings.json in the data folder, written atomically. */
class SettingsStore(private val dir: Path = DataDir.path) {
    private val file = dir.resolve("settings.json")

    fun load(): Settings {
        if (!Files.exists(file)) return Settings()
        return try {
            json.decodeFromString(Settings.serializer(), Files.readString(file))
        } catch (e: IllegalArgumentException) {
            // Unreadable: keep it aside for inspection and start from defaults.
            Files.move(file, dir.resolve("settings.json.bad"), REPLACE_EXISTING)
            Settings()
        } catch (e: IOException) {
            Settings()
        }
    }

    fun save(settings: Settings) {
        Files.createDirectories(dir)
        val tmp = dir.resolve("settings.json.tmp")
        Files.writeString(tmp, json.encodeToString(Settings.serializer(), settings))
        Files.move(tmp, file, ATOMIC_MOVE, REPLACE_EXISTING)
    }

    private companion object {
        val json = Json {
            prettyPrint = true
            encodeDefaults = true
            ignoreUnknownKeys = true
        }
    }
}
