package io.github.cigizeta.mentes.settings

import io.github.cigizeta.mentes.Session
import kotlinx.serialization.json.Json
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/** session.json in the data folder, written atomically. */
class SessionStore(private val dir: Path = DataDir.path) {
    private val file = dir.resolve("session.json")

    /** The saved session, or null when there is none or it is unreadable
     * (then kept aside as session.json.bad). */
    fun load(): Session? {
        if (!Files.exists(file)) return null
        return try {
            json.decodeFromString(Session.serializer(), Files.readString(file))
        } catch (e: IllegalArgumentException) {
            Files.move(file, dir.resolve("session.json.bad"), REPLACE_EXISTING)
            null
        } catch (e: IOException) {
            null
        }
    }

    @Synchronized
    fun save(session: Session) {
        Files.createDirectories(dir)
        val tmp = dir.resolve("session.json.tmp")
        Files.writeString(tmp, json.encodeToString(Session.serializer(), session))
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
