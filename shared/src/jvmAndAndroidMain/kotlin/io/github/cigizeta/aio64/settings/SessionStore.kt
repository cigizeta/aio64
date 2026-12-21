package io.github.cigizeta.aio64.settings

import io.github.cigizeta.aio64.Session
import kotlinx.serialization.json.Json
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/**
 * session.json in [dir] (the desktop's data folder, or the Android app's
 * private files folder), written atomically. Bytes, not Files.readString and
 * writeString: those need Android 13, and the app supports Android 12.
 */
class SessionStore(private val dir: Path) {
    private val file = dir.resolve("session.json")

    /** The saved session, or null when there is none or it is unreadable
     * (then kept aside as session.json.bad). */
    fun load(): Session? {
        if (!Files.exists(file)) return null
        return try {
            json.decodeFromString(Session.serializer(), Files.readAllBytes(file).decodeToString())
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
        Files.write(tmp, json.encodeToString(Session.serializer(), session).encodeToByteArray())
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
