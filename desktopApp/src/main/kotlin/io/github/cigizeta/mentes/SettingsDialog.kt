package io.github.cigizeta.mentes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindow
import androidx.compose.ui.window.rememberDialogState
import io.github.cigizeta.mentes.engine.EngineException
import io.github.cigizeta.mentes.engine.EngineProcess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame

/**
 * Settings: for now the engine. Mentes lists the engines it finds on this
 * PC; the user picks one. "Other..." (the file picker) is the last resort
 * for an engine installed somewhere unusual. Save starts the chosen engine
 * and hands it over; a failure keeps the dialog open with a plain message.
 */
@Composable
fun SettingsDialog(
    enginePath: String?,
    onEngineStarted: (path: String, engine: EngineProcess) -> Unit,
    startEngine: (path: String) -> EngineProcess,
    onClose: () -> Unit,
) {
    DialogWindow(
        onCloseRequest = onClose,
        title = "Settings",
        state = rememberDialogState(size = DpSize(640.dp, 420.dp)),
    ) {
        var found by remember { mutableStateOf<List<FoundEngine>?>(null) }
        var chosen by remember { mutableStateOf(enginePath) }
        var message by remember { mutableStateOf<String?>(null) }
        var busy by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()

        LaunchedEffect(Unit) {
            val list = withContext(Dispatchers.IO) { EngineFinder.find() }.toMutableList()
            // The saved engine stays in the list even if found nowhere else.
            enginePath?.let { saved ->
                if (list.none { it.path.equals(saved, ignoreCase = true) }) {
                    withContext(Dispatchers.IO) { EngineFinder.check(saved) }?.let { list.add(0, it) }
                }
            }
            found = list
            if (chosen == null) chosen = list.firstOrNull()?.path
        }

        MaterialTheme {
            Surface(Modifier.fillMaxSize()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Engine", style = MaterialTheme.typography.titleMedium)

                    val list = found
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                        when {
                            list == null -> Text("Looking for engines on this PC...", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            list.isEmpty() -> Text(
                                "No engine found. Install Stockfish (in a terminal: winget install Stockfish.Stockfish), " +
                                    "then reopen Settings.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            else -> list.forEach { engine ->
                                Row(
                                    Modifier.fillMaxWidth().clickable { chosen = engine.path; message = null },
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    RadioButton(selected = chosen == engine.path, onClick = { chosen = engine.path; message = null })
                                    Column(Modifier.weight(1f)) {
                                        Text(engine.name)
                                        Text(
                                            engine.path,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            enabled = !busy,
                            onClick = {
                                val picked = chooseExe() ?: return@OutlinedButton
                                busy = true
                                scope.launch {
                                    val engine = withContext(Dispatchers.IO) { EngineFinder.check(picked) }
                                    busy = false
                                    if (engine == null) {
                                        message = "That program did not answer as a UCI chess engine."
                                    } else {
                                        found = listOf(engine) + found.orEmpty().filter { it.path != engine.path }
                                        chosen = engine.path
                                        message = null
                                    }
                                }
                            },
                        ) { Text("Other...") }
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = onClose) { Text("Cancel") }
                            Button(
                                enabled = chosen != null && !busy,
                                onClick = {
                                    val path = chosen ?: return@Button
                                    busy = true
                                    scope.launch {
                                        val result = withContext(Dispatchers.IO) {
                                            try {
                                                Result.success(startEngine(path))
                                            } catch (e: EngineException) {
                                                Result.failure(e)
                                            }
                                        }
                                        busy = false
                                        result.onSuccess {
                                            onEngineStarted(path, it)
                                            onClose()
                                        }.onFailure { message = it.message }
                                    }
                                },
                            ) { Text(if (busy) "Checking..." else "Save") }
                        }
                    }
                }
            }
        }
    }
}

/** The Windows file picker, for an engine Mentes did not find by itself.
 * Always starts in the user folder (Windows would otherwise reopen the
 * last folder used, e.g. a hidden winget folder). */
private fun chooseExe(): String? {
    val dialog = FileDialog(null as Frame?, "Choose the engine executable", FileDialog.LOAD)
    dialog.directory = System.getProperty("user.home")
    dialog.file = "*.exe"
    dialog.isVisible = true
    val file = dialog.file ?: return null
    return java.io.File(dialog.directory, file).absolutePath
}
