package io.github.cigizeta.aio64.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.cigizeta.aio64.explain.EndpointUrl
import io.github.cigizeta.aio64.explain.ExplainException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The models of Explain's server, read by connecting to it. One attempt at a
 * time: a new address, or [forget], drops the one under way, so a late answer
 * never shows up under another address. Used on the UI thread only.
 */
class ExplainModels {
    sealed interface Status {
        /** Not connected: no address, or one just edited. */
        data object Idle : Status
        data object Connecting : Status
        data class Connected(val models: List<String>) : Status

        /** The server answers, but lists no models: names are typed. */
        data object NoList : Status
        data class Failed(val message: String) : Status
    }

    var status by mutableStateOf<Status>(Status.Idle)
        private set

    private var url = ""
    private var job: Job? = null

    fun forget() {
        job?.cancel()
        url = ""
        status = Status.Idle
    }

    /**
     * Reads the models of [newUrl] with [load] (null: no list; fails with
     * [ExplainException]), then calls [onModels]. An address already tried is
     * left as it is, unless [again].
     */
    fun connect(
        newUrl: String,
        scope: CoroutineScope,
        again: Boolean,
        load: suspend (String) -> List<String>?,
        onModels: (List<String>) -> Unit,
    ) {
        if (EndpointUrl.refusal(newUrl) != null) return forget()
        if (newUrl == url && (status == Status.Connecting || (!again && status != Status.Idle))) return
        job?.cancel()
        url = newUrl
        status = Status.Connecting
        job = scope.launch {
            status = try {
                load(newUrl)?.let { Status.Connected(it) } ?: Status.NoList
            } catch (e: ExplainException) {
                Status.Failed(e.message.orEmpty())
            }
            (status as? Status.Connected)?.let { onModels(it.models) }
        }
    }

    /** True when the server's list is known and [model] is not in it. A
     * name may be written without its vendor ("big" for "vendor/big"). */
    fun lacks(model: String): Boolean {
        val models = (status as? Status.Connected)?.models ?: return false
        return model.isNotBlank() && models.none { it == model || it.endsWith("/$model") }
    }
}
