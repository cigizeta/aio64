package io.github.cigizeta.mentes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindow
import androidx.compose.ui.window.rememberDialogState
import io.github.cigizeta.mentes.engine.EngineException
import io.github.cigizeta.mentes.engine.EngineProcess
import io.github.cigizeta.mentes.explain.ExplainException
import io.github.cigizeta.mentes.games.label
import io.github.cigizeta.mentes.games.title
import io.github.cigizeta.mentes.settings.Account
import io.github.cigizeta.mentes.settings.Settings
import io.github.cigizeta.mentes.settings.Site
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame

/**
 * Settings: the engine (picked from the engines found on this PC;
 * "Other..." is the last resort) and Explain (OpenAI-compatible base URL,
 * model, API key). Save restarts the engine only if a different one was
 * picked, and replaces the key only if a new one was typed.
 */
@Composable
fun SettingsDialog(
    settings: Settings,
    hasKey: Boolean,
    startEngine: (path: String) -> EngineProcess,
    testExplain: suspend (baseUrl: String, model: String, typedKey: String?) -> String,
    onSave: (settings: Settings, newKey: String?, newEngine: EngineProcess?) -> Unit,
    accounts: List<Account>,
    /** Null if the account exists on its site, else a message. Blocking. */
    checkAccount: (Account) -> String?,
    onAddAccount: (Account) -> Unit,
    onDeleteAccount: (Account) -> Unit,
    onClose: () -> Unit,
) {
    DialogWindow(
        onCloseRequest = onClose,
        title = "Settings",
        state = rememberDialogState(size = DpSize(700.dp, 860.dp)),
    ) {
        var newSite by remember { mutableStateOf(Site.Lichess) }
        var newUser by remember { mutableStateOf("") }
        var accountMessage by remember { mutableStateOf<String?>(null) }
        var toDelete by remember { mutableStateOf<Account?>(null) }
        var found by remember { mutableStateOf<List<FoundEngine>?>(null) }
        var chosen by remember { mutableStateOf(settings.enginePath) }
        var baseUrl by remember { mutableStateOf(settings.explainBaseUrl) }
        var model by remember { mutableStateOf(settings.explainModel) }
        var key by remember { mutableStateOf("") }
        var engineMessage by remember { mutableStateOf<String?>(null) }
        var explainMessage by remember { mutableStateOf<String?>(null) }
        var explainError by remember { mutableStateOf(false) }
        var busy by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()

        LaunchedEffect(Unit) {
            val list = withContext(Dispatchers.IO) { EngineFinder.find() }.toMutableList()
            // The saved engine stays in the list even if found nowhere else.
            settings.enginePath?.let { saved ->
                if (list.none { it.path.equals(saved, ignoreCase = true) }) {
                    withContext(Dispatchers.IO) { EngineFinder.check(saved) }?.let { list.add(0, it) }
                }
            }
            found = list
            if (chosen == null) chosen = list.firstOrNull()?.path
        }

        MaterialTheme {
            Surface(Modifier.fillMaxSize()) {
                Column(
                    Modifier.padding(16.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // --- Engine ---
                    Text("Engine", style = MaterialTheme.typography.titleMedium)
                    val list = found
                    Column(Modifier.heightIn(max = 180.dp).fillMaxWidth().verticalScroll(rememberScrollState())) {
                        when {
                            list == null -> Text("Looking for engines on this PC...", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            list.isEmpty() -> Text(
                                "No engine found. Install Stockfish (in a terminal: winget install Stockfish.Stockfish), " +
                                    "then reopen Settings.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            else -> list.forEach { engine ->
                                Row(
                                    Modifier.fillMaxWidth().clickable { chosen = engine.path; engineMessage = null },
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    RadioButton(selected = chosen == engine.path, onClick = { chosen = engine.path; engineMessage = null })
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
                    OutlinedButton(
                        enabled = !busy,
                        onClick = {
                            val picked = chooseExe() ?: return@OutlinedButton
                            busy = true
                            scope.launch {
                                val engine = withContext(Dispatchers.IO) { EngineFinder.check(picked) }
                                busy = false
                                if (engine == null) {
                                    engineMessage = "That program did not answer as a UCI chess engine."
                                } else {
                                    found = listOf(engine) + found.orEmpty().filter { it.path != engine.path }
                                    chosen = engine.path
                                    engineMessage = null
                                }
                            }
                        },
                    ) { Text("Other...") }
                    engineMessage?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

                    HorizontalDivider()

                    // --- Explain ---
                    Text("Explain", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Any OpenAI-compatible endpoint: OpenAI, OpenRouter, Ollama, LM Studio, " +
                            "Google AI Studio's compatible endpoint...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it; explainMessage = null },
                        label = { Text("Base URL (e.g. https://api.openai.com/v1)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = model,
                        onValueChange = { model = it; explainMessage = null },
                        label = { Text("Model") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = key,
                        onValueChange = { key = it; explainMessage = null },
                        label = { Text(if (hasKey) "API key (saved; type to replace)" else "API key (none needed for local servers)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            enabled = baseUrl.isNotBlank() && !busy,
                            onClick = {
                                busy = true
                                explainMessage = "Testing..."
                                explainError = false
                                scope.launch {
                                    try {
                                        explainMessage = testExplain(baseUrl.trim(), model.trim(), key.ifBlank { null })
                                    } catch (e: ExplainException) {
                                        explainMessage = e.message
                                        explainError = true
                                    } finally {
                                        busy = false
                                    }
                                }
                            },
                        ) { Text("Test") }
                        explainMessage?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (explainError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    HorizontalDivider()

                    // --- Accounts ---
                    Text("Your accounts", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Finished games of these Lichess and Chess.com accounts are kept on this PC, " +
                            "downloaded when you press Sync in All Games. Public data: no password needed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    accounts.forEach { Text(it.label) }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Site.entries.forEach { site ->
                            Row(Modifier.clickable { newSite = site }, verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(selected = newSite == site, onClick = { newSite = site })
                                Text(site.title)
                            }
                        }
                        OutlinedTextField(
                            value = newUser,
                            onValueChange = { newUser = it; accountMessage = null },
                            label = { Text("Username") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(
                            enabled = newUser.isNotBlank() && !busy,
                            onClick = {
                                val account = Account(newSite, newUser.trim())
                                if (accounts.any { it.site == account.site && it.username.equals(account.username, ignoreCase = true) }) {
                                    accountMessage = "Already in the list."
                                    return@OutlinedButton
                                }
                                busy = true
                                accountMessage = "Checking..."
                                scope.launch {
                                    val problem = withContext(Dispatchers.IO) { checkAccount(account) }
                                    busy = false
                                    if (problem == null) {
                                        onAddAccount(account)
                                        newUser = ""
                                        accountMessage = null
                                    } else {
                                        accountMessage = problem
                                    }
                                }
                            },
                        ) { Text("Add") }
                    }
                    accountMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }

                    // Danger zone: deleting an account deletes its games from this PC.
                    if (accounts.isNotEmpty()) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.error, RoundedCornerShape(6.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("Danger zone", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
                            accounts.forEach { account ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(account.label, Modifier.weight(1f))
                                    OutlinedButton(onClick = { toDelete = account }) {
                                        Text("Delete", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }

                    // --- Buttons ---
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.Bottom) {
                        TextButton(onClick = onClose) { Text("Cancel") }
                        Button(
                            enabled = !busy,
                            onClick = {
                                busy = true
                                scope.launch {
                                    val path = chosen
                                    var engine: EngineProcess? = null
                                    if (path != null && path != settings.enginePath) {
                                        try {
                                            engine = withContext(Dispatchers.IO) { startEngine(path) }
                                        } catch (e: EngineException) {
                                            engineMessage = e.message
                                            busy = false
                                            return@launch
                                        }
                                    }
                                    busy = false
                                    onSave(
                                        settings.copy(enginePath = path, explainBaseUrl = baseUrl.trim(), explainModel = model.trim()),
                                        key.ifBlank { null },
                                        engine,
                                    )
                                    onClose()
                                }
                            },
                        ) { Text(if (busy) "Checking..." else "Save") }
                    }
                }
            }

            toDelete?.let { account ->
                AlertDialog(
                    onDismissRequest = { toDelete = null },
                    title = { Text("Delete ${account.label}?") },
                    text = {
                        Text(
                            "Its games will be deleted from this PC. They stay on ${account.site.title}, " +
                                "and a later Sync can download them again.",
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            toDelete = null
                            onDeleteAccount(account)
                        }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    },
                    dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } },
                )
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
