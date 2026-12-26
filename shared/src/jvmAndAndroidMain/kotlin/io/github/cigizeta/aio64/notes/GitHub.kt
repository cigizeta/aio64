package io.github.cigizeta.aio64.notes

import io.github.cigizeta.aio64.settings.SecretStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.util.Base64

/** An answer, whatever its status: the caller knows what each one means. */
internal class GitHubAnswer(val status: Int, private val body: String) {
    val ok: Boolean get() = status in 200..299

    val json: JsonObject
        get() {
            val parsed = try {
                Json.parseToJsonElement(body) as? JsonObject
            } catch (_: IllegalArgumentException) {
                null
            }
            return parsed ?: throw GitHubException("GitHub sent an unreadable answer (HTTP $status).")
        }
}

/** One request to GitHub's API. The User-Agent, which GitHub demands, names
 * the app only. */
private fun githubRequest(method: String, url: String, token: String, body: JsonObject? = null): GitHubAnswer {
    val connection = URI.create(url).toURL().openConnection() as HttpURLConnection
    try {
        connection.requestMethod = method
        connection.connectTimeout = 15_000
        connection.readTimeout = 15_000
        connection.setRequestProperty("User-Agent", "Aio64 (chess analysis app)")
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("Authorization", "Bearer $token")
        if (body != null) {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(body.toString().toByteArray()) }
        }
        val status = connection.responseCode
        val stream = if (status < 400) connection.inputStream else connection.errorStream
        return GitHubAnswer(status, stream?.use { it.readBytes().decodeToString() }.orEmpty())
    } catch (e: IOException) {
        throw GitHubException("Could not reach GitHub: check the connection.")
    } finally {
        connection.disconnect()
    }
}

private fun JsonObject.text(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull

private fun JsonObject.child(name: String): JsonObject? = this[name] as? JsonObject

/** What [HttpGitHub]'s secret store holds, as JSON. */
@Serializable
private data class Connection(val login: String, val token: String)

/** The connection to GitHub by a token the user pasted (developer,
 * 2026-12-26). It stays in [secrets], and is never logged nor shown. */
class HttpGitHub(
    private val secrets: SecretStore,
    private val api: String = "https://api.github.com",
) : GitHubAccount {
    // The Credential Manager's and the Keystore's failures come as several
    // types: a token that cannot be read is as good as none.
    @Volatile private var held: Connection? =
        runCatching { secrets.load()?.let { Json.decodeFromString(Connection.serializer(), it) } }.getOrNull()

    override val login: String? get() = held?.login

    override fun connect(token: String) {
        // A token has no other characters, and a header takes no line break.
        if (token.isEmpty() || !token.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '_' }) {
            throw GitHubException("This is not a GitHub token.")
        }
        val answer = githubRequest("GET", "$api/user", token)
        if (answer.status == 401) throw GitHubException("GitHub does not know this token: copy it again, whole.")
        if (!answer.ok) throw GitHubException("GitHub could not check the token (HTTP ${answer.status}).")
        val login = answer.json.text("login") ?: throw GitHubException("GitHub did not say whose token this is.")
        val new = Connection(login, token)
        try {
            secrets.save(Json.encodeToString(Connection.serializer(), new))
        } catch (e: Exception) {
            throw GitHubException("The token could not be stored on this device.")
        }
        held = new
    }

    override fun disconnect() {
        held = null
        runCatching { secrets.delete() }
    }

    override fun notes(repository: String): NotesRemote = GitHubNotes(repository, ::request)

    private fun request(method: String, path: String, body: JsonObject?): GitHubAnswer {
        val token = held?.token ?: throw GitHubException("Not connected to GitHub: paste a token in Settings.")
        val answer = githubRequest(method, "$api$path", token, body)
        if (answer.status == 401) {
            // Of no use any more: Settings asks for another one.
            disconnect()
            throw GitHubException("The GitHub token has expired or was revoked: paste a new one in Settings.")
        }
        return answer
    }
}

/**
 * The notes on the branch "notes" of [repository], the only one Aio64 writes
 * to. It comes and goes: a merged pull request deletes it, and the next write
 * makes it again from the default branch, which is read in its absence.
 */
internal class GitHubNotes(
    override val repository: String,
    private val request: (method: String, path: String, body: JsonObject?) -> GitHubAnswer,
) : NotesRemote {
    private val repo = "/repos/$repository"

    private fun get(path: String) = request("GET", "$repo$path", null)

    override fun list(): Map<String, String> {
        var answer = tree(BRANCH)
        if (answer.status == 404) answer = tree(defaultBranch())
        if (answer.status == 409) throw empty()
        val json = answer.orFail().json
        if (json.text("truncated") != "false") throw GitHubException("GitHub did not give the complete list of notes.")
        val files = json["tree"] as? JsonArray ?: throw GitHubException("GitHub sent an unreadable list of notes.")
        return files.filterIsInstance<JsonObject>().filter { it.text("type") == "blob" }.mapNotNull { file ->
            val key = noteKeyAt(file.text("path").orEmpty())
            val sha = file.text("sha")
            if (key != null && sha != null) key to sha else null
        }.toMap()
    }

    private fun tree(branch: String) = get("/git/trees/${encoded(branch)}?recursive=1")

    override fun read(sha: String): String = decoded(get("/git/blobs/$sha").orFail().json)

    override fun find(key: String): RemoteFile? {
        val answer = get("/contents/${notePath(key)}?ref=$BRANCH")
        if (answer.status == 404) return null
        val json = answer.orFail().json
        return RemoteFile(decoded(json), json.text("sha") ?: throw GitHubException("GitHub sent an unreadable note."))
    }

    override fun write(key: String, content: String, sha: String?): String {
        ensureBranch()
        val answer = request("PUT", "$repo/contents/${notePath(key)}", buildJsonObject {
            put("message", "Note: $key")
            put("content", Base64.getEncoder().encodeToString(content.toByteArray()))
            put("branch", BRANCH)
            if (sha != null) put("sha", sha)
        })
        // Its documentation does not say which of the two an old SHA gets;
        // the caller reads the file again, so either will do.
        if (answer.status == 409 || answer.status == 422) throw RemoteChangedException()
        return answer.orFail().json.child("content")?.text("sha") ?: throw GitHubException("GitHub sent an unreadable answer.")
    }

    override fun delete(key: String, sha: String) {
        ensureBranch()
        val answer = request("DELETE", "$repo/contents/${notePath(key)}", buildJsonObject {
            put("message", "Note deleted: $key")
            put("branch", BRANCH)
            put("sha", sha)
        })
        if (answer.status == 409 || answer.status == 422) throw RemoteChangedException()
        // The branch is there, so this is about the file: already gone.
        if (answer.status != 404) answer.orFail()
    }

    /** Makes the branch, from the default one's latest commit, unless there. */
    private fun ensureBranch() {
        val there = get("/git/ref/heads/$BRANCH")
        if (there.status != 404) {
            if (there.status == 409) throw empty()
            there.orFail()
            return
        }
        val from = get("/git/ref/heads/${encoded(defaultBranch())}")
        if (from.status == 404 || from.status == 409) throw empty()
        val commit = from.orFail().json.child("object")?.text("sha") ?: throw GitHubException("GitHub sent an unreadable branch.")
        val made = request("POST", "$repo/git/refs", buildJsonObject {
            put("ref", "refs/heads/$BRANCH")
            put("sha", commit)
        })
        // 422: another device has just made it.
        if (made.status != 422) made.orFail()
    }

    private fun defaultBranch(): String =
        get("").orFail().json.text("default_branch") ?: throw GitHubException("GitHub did not name the default branch.")

    private fun empty() = GitHubException("The repository $repository is empty: add a README to it on GitHub.")

    private fun GitHubAnswer.orFail(): GitHubAnswer = when {
        ok -> this
        // The same answer for a repository that does not exist and for one
        // the token gives no access to.
        status == 404 -> throw GitHubException(
            "GitHub shows Aio64 no repository $repository: check its name, and that the token gives access to it.",
        )
        status == 403 || status == 429 -> throw GitHubException(
            "GitHub refused (HTTP $status): too many requests, or the token has no \"Contents: Read and write\" permission.",
        )
        status >= 500 -> throw GitHubException("GitHub has a problem (HTTP $status): try again later.")
        else -> throw GitHubException("GitHub answered HTTP $status.")
    }

    /** Base64, which GitHub breaks into lines. */
    private fun decoded(json: JsonObject): String = try {
        Base64.getMimeDecoder().decode(json.text("content").orEmpty()).decodeToString()
    } catch (_: IllegalArgumentException) {
        throw GitHubException("GitHub sent an unreadable note.")
    }

    private fun encoded(branch: String) = URLEncoder.encode(branch, "UTF-8")

    private companion object {
        const val BRANCH = "notes"
    }
}
