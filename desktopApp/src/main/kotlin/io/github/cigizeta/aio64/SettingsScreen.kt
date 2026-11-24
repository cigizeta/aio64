package io.github.cigizeta.aio64

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.explain.ExplainException
import io.github.cigizeta.aio64.games.label
import io.github.cigizeta.aio64.games.title
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.EngineOptions
import io.github.cigizeta.aio64.settings.Settings
import io.github.cigizeta.aio64.settings.Site
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class SettingsTab(val title: String) { Engine("Engine"), Explain("Explain"), Accounts("Accounts") }

/** Explain fields are applied this long after the last keystroke. */
private const val APPLY_DELAY_MS = 600L

/**
 * Settings, one tab per section. Every change applies at once; there is no
 * Save. Engine: the bundled Stockfish's four options, applied shortly after
 * the last click (the engine restarts with them). Explain: OpenAI-compatible
 * base URL, model, API key, applied shortly after typing stops (a typed key
 * replaces the saved one). Accounts: add checks the site; delete is in a
 * danger zone.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: Settings,
    hasKey: Boolean,
    onEngineOptions: (EngineOptions) -> Unit,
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
        var engine by remember { mutableStateOf(settings.engineOptions()) }
        var baseUrl by remember { mutableStateOf(settings.explainBaseUrl) }
        var model by remember { mutableStateOf(settings.explainModel) }
        var key by remember { mutableStateOf("") }
        var explainMessage by remember { mutableStateOf<String?>(null) }
        var explainError by remember { mutableStateOf(false) }
        var newSite by remember { mutableStateOf(Site.Lichess) }
        var newUser by remember { mutableStateOf("") }
        var accountMessage by remember { mutableStateOf<String?>(null) }
        var toDelete by remember { mutableStateOf<Account?>(null) }
        var busy by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()

        // Engine options: applied once clicking pauses, only when changed, so
        // several clicks restart the engine once.
        var appliedEngine by remember { mutableStateOf(engine) }
        LaunchedEffect(engine) {
            if (engine == appliedEngine) return@LaunchedEffect
            delay(APPLY_DELAY_MS)
            onEngineOptions(engine)
            appliedEngine = engine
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

        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        val error = MaterialTheme.colorScheme.error

        /** Back to the analysis; changes not yet applied (Explain fields,
         * engine options) are applied first. */
        fun back() {
            val now = Triple(baseUrl.trim(), model.trim(), key)
            if (now != applied) onExplainChanged(now.first, now.second, key.ifBlank { null })
            if (engine != appliedEngine) onEngineOptions(engine)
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
                            SettingsTab.Engine -> EngineTab(engine, onChange = { engine = it.normalized(cpuCores) })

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

/** The engine tab: which engine, its four options, "Restore defaults". */
@Composable
private fun ColumnScope.EngineTab(options: EngineOptions, onChange: (EngineOptions) -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val defaults = defaultEngineOptions().normalized(cpuCores)
    Text("Stockfish 19, embedded.", style = MaterialTheme.typography.bodySmall, color = muted)
    Stepper(
        label = "Lines",
        value = options.lines.toString(),
        canDown = options.lines > EngineOptions.LINES.first,
        canUp = options.lines < EngineOptions.LINES.last,
        onDown = { onChange(options.copy(lines = options.lines - 1)) },
        onUp = { onChange(options.copy(lines = options.lines + 1)) },
    )
    val depth = options.depth
    Row(verticalAlignment = Alignment.CenterVertically) {
        Stepper(
            label = "Depth",
            value = depth?.toString() ?: "∞",
            canDown = depth != null && depth > EngineOptions.DEPTHS.first,
            canUp = depth != null && depth < EngineOptions.DEPTHS.last,
            onDown = { if (depth != null) onChange(options.copy(depth = depth - 1)) },
            onUp = { if (depth != null) onChange(options.copy(depth = depth + 1)) },
        )
        Row(
            Modifier.padding(start = 16.dp).clickable {
                onChange(options.copy(depth = if (depth == null) defaults.depth ?: EngineOptions.DEPTHS.last else null))
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = depth == null, onCheckedChange = null)
            Text("Infinite")
        }
    }
    Stepper(
        label = "Threads",
        value = options.threads.toString(),
        canDown = options.threads > 1,
        canUp = options.threads < cpuCores,
        onDown = { onChange(options.copy(threads = options.threads - 1)) },
        onUp = { onChange(options.copy(threads = options.threads + 1)) },
    )
    val hashIndex = EngineOptions.HASH_MB.indexOf(options.hashMb)
    Stepper(
        label = "Hash",
        value = "${options.hashMb} MB",
        canDown = hashIndex > 0,
        canUp = hashIndex < EngineOptions.HASH_MB.lastIndex,
        onDown = { onChange(options.copy(hashMb = EngineOptions.HASH_MB[hashIndex - 1])) },
        onUp = { onChange(options.copy(hashMb = EngineOptions.HASH_MB[hashIndex + 1])) },
    )
    Button(onClick = { onChange(defaults) }) { Text("Restore defaults") }
}

/** One option: label, − value +. */
@Composable
private fun Stepper(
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
        Text(value, Modifier.width(72.dp), textAlign = TextAlign.Center)
        TextButton(onClick = onUp, enabled = canUp) { Text("+") }
    }
}
