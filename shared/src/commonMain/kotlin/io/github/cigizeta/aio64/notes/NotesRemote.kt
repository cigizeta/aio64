package io.github.cigizeta.aio64.notes

/** GitHub could not be reached, or refused. The message is for the user, and
 * never has a token in it. */
class GitHubException(message: String) : Exception(message)

/** A write refused because the file is no longer the one it was to replace. */
class RemoteChangedException : Exception("The file changed on GitHub.")

/** A note's file on GitHub: its [content], and its blob's [sha]. */
data class RemoteFile(val content: String, val sha: String)

/**
 * The notes' files in one GitHub [repository]. Every call blocks, and fails
 * with a [GitHubException]. One at a time: GitHub refuses parallel writes.
 */
interface NotesRemote {
    /** As "owner/name". */
    val repository: String

    /** Every note's key and SHA. The complete list or an exception, never a
     * part: what is not in it was deleted. */
    fun list(): Map<String, String>

    /** The content of the blob [sha]. */
    fun read(sha: String): String

    /** [key]'s file as it is now; null without one. */
    fun find(key: String): RemoteFile?

    /** Writes [key]'s file in place of [sha] (null: a new file), and returns
     * its new SHA; a [RemoteChangedException] when GitHub has another one. */
    fun write(key: String, content: String, sha: String?): String

    /** Deletes [key]'s file, [sha]; one already gone is fine. A
     * [RemoteChangedException] when GitHub has another one. */
    fun delete(key: String, sha: String)
}

/** The user's connection to GitHub, by a token. */
interface GitHubAccount {
    /** The account's name; null when not connected. */
    val login: String?

    /** Checks [token] with GitHub and stores it on this device. Blocks, and
     * fails with a [GitHubException]. */
    fun connect(token: String)

    /** Forgets the token on this device. */
    fun disconnect()

    /** The notes in [repository]; its calls fail while not connected. */
    fun notes(repository: String): NotesRemote
}

private val REPOSITORY = Regex("""[A-Za-z0-9-]+/[A-Za-z0-9._-]+""")

/** The repository [typed], as "owner/name": its address, copied from the
 * browser, is fine too. Null when it is neither. */
fun repositoryName(typed: String): String? = typed.trim()
    .removePrefix("https://").removePrefix("github.com/")
    .trimEnd('/').removeSuffix(".git")
    .takeIf { REPOSITORY.matches(it) }
