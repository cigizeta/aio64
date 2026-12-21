package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.cpuCores
import io.github.cigizeta.aio64.defaultEngineOptions
import io.github.cigizeta.aio64.maxHashMb
import io.github.cigizeta.aio64.settings.EngineOptions

/**
 * The engine's settings, on every platform: which engine, its four options,
 * "Restore defaults". [onChange] gets options already within range. [narrow]
 * (a phone held upright) labels the infinite depth "∞", since the word does
 * not fit beside the depth, and draws a border around the values.
 */
@Composable
fun EngineSettings(options: EngineOptions, onChange: (EngineOptions) -> Unit, narrow: Boolean = false) {
    val defaults = defaultEngineOptions().normalized(cpuCores, maxHashMb)
    fun change(new: EngineOptions) = onChange(new.normalized(cpuCores, maxHashMb))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "Stockfish 19, embedded.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Stepper(
            boxed = narrow,
            label = "Lines",
            value = options.lines.toString(),
            canDown = options.lines > EngineOptions.LINES.first,
            canUp = options.lines < EngineOptions.LINES.last,
            onDown = { change(options.copy(lines = options.lines - 1)) },
            onUp = { change(options.copy(lines = options.lines + 1)) },
        )
        val depth = options.depth
        val toggleInfinite = { change(options.toggleInfinite(default = defaults.depth ?: EngineOptions.DEPTHS.last)) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Stepper(
                boxed = narrow,
                label = "Depth",
                value = depth?.toString() ?: "∞",
                canDown = depth != null && depth > EngineOptions.DEPTHS.first,
                canUp = depth != null && depth < EngineOptions.DEPTHS.last,
                onDown = { if (depth != null) change(options.copy(depth = depth - 1)) },
                onUp = { if (depth != null) change(options.copy(depth = depth + 1)) },
            )
            if (narrow) {
                // As tall as a finger needs; the name is for screen readers.
                InfiniteBox(
                    depth == null, toggleInfinite,
                    Modifier.padding(start = 8.dp).heightIn(min = 48.dp).semantics { contentDescription = "Infinite depth" },
                    label = "∞",
                )
            } else {
                InfiniteBox(depth == null, toggleInfinite, Modifier.padding(start = 16.dp))
            }
        }
        Stepper(
            boxed = narrow,
            label = "Threads",
            value = options.threads.toString(),
            canDown = options.threads > 1,
            canUp = options.threads < cpuCores,
            onDown = { change(options.copy(threads = options.threads - 1)) },
            onUp = { change(options.copy(threads = options.threads + 1)) },
        )
        val sizes = EngineOptions.HASH_MB.filter { it <= maxHashMb }
        val hashIndex = sizes.indexOf(options.hashMb)
        Stepper(
            boxed = narrow,
            label = "Hash",
            value = "${options.hashMb} MB",
            canDown = hashIndex > 0,
            canUp = hashIndex < sizes.lastIndex,
            onDown = { change(options.copy(hashMb = sizes[hashIndex - 1])) },
            onUp = { change(options.copy(hashMb = sizes[hashIndex + 1])) },
        )
        Button(onClick = { onChange(defaults) }) { Text("Restore defaults") }
    }
}

@Composable
private fun InfiniteBox(checked: Boolean, onToggle: () -> Unit, modifier: Modifier, label: String = "Infinite") {
    Row(modifier.clickable(onClick = onToggle), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(label, Modifier.padding(start = 4.dp))
    }
}

/** One option: label, − value +. [boxed] draws a border around the value,
 * like a text field's, though it is changed only by the buttons. */
@Composable
private fun Stepper(
    boxed: Boolean,
    label: String,
    value: String,
    canDown: Boolean,
    canUp: Boolean,
    onDown: () -> Unit,
    onUp: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(80.dp))
        TextButton(onClick = onDown, enabled = canDown) { Text("−") }
        val box = if (boxed) {
            Modifier.width(80.dp)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
                .padding(vertical = 8.dp)
        } else {
            Modifier.width(72.dp)
        }
        Text(value, box, textAlign = TextAlign.Center, maxLines = 1)
        TextButton(onClick = onUp, enabled = canUp) { Text("+") }
    }
}
