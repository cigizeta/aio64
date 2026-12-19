package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.time.TimeMark

/**
 * Explain's answer for one move of one tree. Its fields are Compose state,
 * so a request streaming in the background (the board elsewhere) updates
 * it, and the pane shows it as it is whenever that move is on the board.
 */
class ExplainAnswer(
    /** What it is about, e.g. "12... Nf6". */
    val title: String,
) {
    /** Where the user is reading it. Here, not in the pane, which is thrown
     * away when another tab, Settings or another move is shown. */
    val scroll = ScrollState(0)

    /** The model asked, or null when none was set. */
    var model by mutableStateOf<String?>(null)

    /** The engine depth the question was asked with; null before sending,
     * or when the game was over (no engine lines). */
    var depth by mutableStateOf<Int?>(null)

    /** The answer so far. The model's reasoning is left out, and never
     * shown: only [progress] tells that it is going on. */
    var text by mutableStateOf("")

    /** How many tokens arrived so far, reasoning included: the pieces of the
     * stream, since servers send one for each token (the protocol gives the
     * exact count only at the end, if at all). */
    var tokens by mutableIntStateOf(0)

    /** When the question was sent, or null before. */
    var sentAt by mutableStateOf<TimeMark?>(null)

    /** What it waits for, or a failure; null while the model works, and when
     * done. */
    var status by mutableStateOf<String?>(null)

    /** True once the answer arrived in full (not stopped, failed or cut). */
    var complete by mutableStateOf(false)

    /** The running counter, as Claude Code shows it, [seconds] after the
     * question was sent: "Thinking... 1m 6s · 1.2k tokens". */
    fun progress(seconds: Long): String {
        val doing = if (text.isEmpty()) "Thinking" else "Answering"
        val time = if (seconds < 60) "${seconds}s" else "${seconds / 60}m ${seconds % 60}s"
        val count = when {
            tokens == 0 -> ""
            tokens == 1 -> " · 1 token"
            tokens < 1000 -> " · $tokens tokens"
            else -> " · ${tokens / 1000}.${tokens % 1000 / 100}k tokens"
        }
        return "$doing... $time$count"
    }
}
