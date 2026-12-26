package io.github.cigizeta.aio64.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.cigizeta.aio64.notes.GitHubAccount
import io.github.cigizeta.aio64.notes.GitHubException
import io.github.cigizeta.aio64.notes.repositoryName
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Settings' "Notes on GitHub": the token and the repository the [notes] are
 * saved in. [onRepository] saves the choice.
 */
class GitHubState(
    private val account: GitHubAccount,
    repository: String?,
    val notes: NotesState,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher,
    private val onRepository: (String) -> Unit,
) {
    var repository by mutableStateOf(repository)
        private set

    /** The token is being checked. */
    var connecting by mutableStateOf(false)
        private set

    /** Why the token was not taken, or null. */
    var problem by mutableStateOf<String?>(null)
        private set

    /** Grows when the token is removed, for [login]. */
    private var removals by mutableStateOf(0)

    /** The account connected, or null. The token can also end by itself,
     * which only a sync or a save finds out: reading those makes the screen
     * look here again after each. */
    val login: String?
        get() {
            notes.busy
            connecting
            removals
            return account.login
        }

    init {
        if (repository != null) notes.connect(account.notes(repository))
    }

    /** Takes the repository [typed]; false when it is no repository's name. */
    fun choose(typed: String): Boolean {
        val name = repositoryName(typed) ?: return false
        if (notes.busy) return true
        if (name != repository) {
            repository = name
            onRepository(name)
            notes.connect(account.notes(name))
        }
        if (account.login != null) notes.sync()
        return true
    }

    /** Checks and keeps the pasted [token], then syncs. */
    fun connect(token: String) {
        if (connecting) return
        connecting = true
        problem = null
        scope.launch {
            try {
                withContext(io) { account.connect(token.trim()) }
                notes.sync()
            } catch (e: GitHubException) {
                problem = e.message
            } finally {
                connecting = false
            }
        }
    }

    fun disconnect() {
        account.disconnect()
        problem = null
        removals++
    }

    /** At the start and at each return to the app; nothing when not
     * connected, which is no news. */
    fun appShown() {
        if (account.login != null) notes.syncIfDue()
    }
}
