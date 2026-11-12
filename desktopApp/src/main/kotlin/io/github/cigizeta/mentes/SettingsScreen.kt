package io.github.cigizeta.mentes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import androidx.compose.ui.unit.dp
import io.github.cigizeta.mentes.engine.EngineException
import io.github.cigizeta.mentes.engine.EngineProcess
import io.github.cigizeta.mentes.explain.ExplainException
import io.github.cigizeta.mentes.games.label
import io.github.cigizeta.mentes.games.title
import io.github.cigizeta.mentes.settings.Account
import io.github.cigizeta.mentes.settings.Settings
import io.github.cigizeta.mentes.settings.Site
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame

private enum class SettingsTab(val title: String) { Engine("Engine"), Explain("Explain"), Accounts("Accounts") }

/** Explain fields are applied this long after the last keystroke. */
private const val APPLY_DELAY_MS = 600L

/**
 * Settings, one tab per section. Every change applies at once; there is no
 * Save. Engine: picked from the engines found on this PC ("Other..." is the
 * last resort); clicking one starts it, and a failure keeps the previous
 * one. Explain: OpenAI-compatible base URL, model, API key, applied shortly
 * after typing stops (a typed key replaces the saved one). Accounts: add
 * checks the site; delete is in a danger zone.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: Settings,
    hasKey: Boolean,
    startEngine: (path: String) -> EngineProcess,
    onEngineChosen: (path: String, engine: EngineProcess) -> Unit,
    testExplain: suspend (baseUrl: String, model: String, typedKey: String?) -> String,
    onExplainChanged: (baseUrl: String, model: String, newKey: String?) -> Unit,
    accounts: List<Account>,
    /** Null if the account exists on its site, else a message. Blocking. */
    checkAccount: (Account) -> String?,
    onAddAccount: (Account) -> Unit,
    onDeleteAccount: (Account) -> Unit,
    onBack: () -> Unit,
) {
    // Shown in the main window in place of the analysis screen.
    Box(Modifier.fillMaxSize()) {
        var tab by remember { mutableStateOf(SettingsTab.Engine) }
        var found by remember { mutableStateOf<List<FoundEngine>?>(null) }
        var chosen by remember { mutableStateOf(settings.enginePath) }
        var baseUrl by remember { mutableStateOf(settings.explainBaseUrl) }
        var model by remember { mutableStateOf(settings.explainModel) }
        var key by remember { mutableStateOf("") }
        var engineMessage by remember { mutableStateOf<String?>(null) }
        var explainMessage by remember { mutableStateOf<String?>(null) }
        var explainError by remember { mutableStateOf(false) }
        var newSite by remember { mutableStateOf(Site.Lichess) }
        var newUser by remember { mutableStateOf("") }
        var accountMessage by remember { mutableStateOf<String?>(null) }
        var toDelete by remember { mutableStateOf<Account?>(null) }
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
        }

        // Explain fields: applied once typing pauses, only when changed.
        var applied by remember { mutableStateOf(Triple(settings.explainBaseUrl, settings.explainModel, "")) }
        LaunchedEffect(baseUrl, model, key) {
            val now = Triple(baseUrl.trim(), model.trim(), key)
            if (now == applied) return@LaunchedEffect
            delay(APPLY_DELAY_MS)
            onExplainChanged(now.first, now.second, key.ifBlank { null })
            applied = now
        }

        /** Starts the clicked engine; on failure the previous one stays. */
        fun choose(path: String) {
            if (path == chosen || busy) return
            busy = true
            engineMessage = "Starting..."
            scope.launch {
                try {
                    val engine = withContext(Dispatchers.IO) { startEngine(path) }
                    onEngineChosen(path, engine)
                    chosen = path
                    engineMessage = null
                } catch (e: EngineException) {
                    engineMessage = e.message
                } finally {
                    busy = false
                }
            }
        }

        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        val error = MaterialTheme.colorScheme.error

        /** Back to the analysis; typed but not yet applied Explain fields
         * are applied first. */
        fun back() {
            val now = Triple(baseUrl.trim(), model.trim(), key)
            if (now != applied) onExplainChanged(now.first, now.second, key.ifBlank { null })
            onBack()
        }

        MaterialTheme {
            Surface(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Settings",
                            Modifier.weight(1f).padding(start = 8.dp),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        TextButton(onClick = ::back) { Text("← Back") }
                    }
                    PrimaryTabRow(selectedTabIndex = tab.ordinal) {
                        SettingsTab.entries.forEach {
                            Tab(selected = tab == it, onClick = { tab = it }, text = { Text(it.title) })
                        }
                    }

                    Column(
                        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        when (tab) {
                            SettingsTab.Engine -> EngineTab(
                                found = found,
                                chosen = chosen,
                                message = engineMessage,
                                busy = busy,
                                onChoose = ::choose,
                                onOther = {
                                    val picked = chooseExe() ?: return@EngineTab
                                    busy = true
                                    scope.launch {
                                        val engine = withContext(Dispatchers.IO) { EngineFinder.check(picked) }
                                        busy = false
                                        if (engine == null) {
                                            engineMessage = "That program did not answer as a UCI chess engine."
                                        } else {
                                            found = listOf(engine) + found.orEmpty().filter { it.path != engine.path }
                                            choose(engine.path)
                                        }
                                    }
                                },
                            )

                            SettingsTab.Explain -> {
                                Text(
                                    "Any OpenAI-compatible endpoint: OpenAI, OpenRouter, Ollama, LM Studio, " +
                                        "Google AI Studio's compatible endpoint...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = muted,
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
                                        Text(it, style = MaterialTheme.typography.bodySmall, color = if (explainError) error else muted)
                                    }
                                }
                            }

                            SettingsTab.Accounts -> {
                                Text(
                                    "Finished games of these Lichess and Chess.com accounts are kept on this PC, " +
                                        "downloaded when you press Sync in All Games. Public data: no password needed.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = muted,
                                )
                                if (accounts.isEmpty()) Text("No accounts yet.", color = muted)
                                // Each account once, with a red Delete (confirmed: it deletes
                                // the account's games from this PC).
                                accounts.forEach { account ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(account.label, Modifier.weight(1f))
                                        OutlinedButton(onClick = { toDelete = account }) { Text("Delete", color = error) }
                                    }
                                }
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
                                accountMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = error) }
                            }
                        }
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
                        }) { Text("Delete", color = error) }
                    },
                    dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } },
                )
            }
        }
    }
}

/** The engine tab: the engines found on this PC, and "Other..." as the
 * last resort. */
@Composable
private fun ColumnScope.EngineTab(
    found: List<FoundEngine>?,
    chosen: String?,
    message: String?,
    busy: Boolean,
    onChoose: (String) -> Unit,
    onOther: () -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    when {
        found == null -> Text("Looking for engines on this PC...", color = muted)
        found.isEmpty() -> Text(
            "No engine found. Install Stockfish (in a terminal: winget install Stockfish.Stockfish), then reopen Settings.",
            color = muted,
        )
        else -> found.forEach { engine ->
            Row(
                Modifier.fillMaxWidth().clickable { onChoose(engine.path) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = chosen == engine.path, onClick = { onChoose(engine.path) })
                Column(Modifier.weight(1f)) {
                    Text(engine.name)
                    Text(
                        engine.path,
                        style = MaterialTheme.typography.bodySmall,
                        color = muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
    OutlinedButton(enabled = !busy, onClick = onOther) { Text("Other...") }
    message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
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
