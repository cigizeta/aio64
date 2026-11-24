package io.github.cigizeta.aio64.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Explain's answer for one move of one tree. Its fields are Compose state,
 * so a request streaming in the background (the board elsewhere) updates
 * it, and the pane shows it as it is whenever that move is on the board.
 */
class ExplainAnswer(
    /** What it is about, e.g. "Analysis 1, after 12... Nf6". */
    val title: String,
) {
    /** The engine depth the question was asked with; null before sending,
     * or when the game was over (no engine lines). */
    var depth by mutableStateOf<Int?>(null)

    /** The answer so far (reasoning blocks hidden). */
    var text by mutableStateOf("")

    /** The model's reasoning, shown above the answer. */
    var thinking by mutableStateOf("")

    /** How long the model thought, once its answer started; null while
     * still thinking or when it did not think. */
    var thinkingSeconds by mutableStateOf<Int?>(null)

    /** Progress or a failure, shown above the answer; null when done. */
    var status by mutableStateOf<String?>(null)

    /** True once the answer arrived in full (not stopped, failed or cut). */
    var complete by mutableStateOf(false)
}
