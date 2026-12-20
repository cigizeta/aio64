package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import io.github.cigizeta.aio64.ShareApp
import io.github.cigizeta.aio64.aiApps
import io.github.cigizeta.aio64.copyToClipboard
import io.github.cigizeta.aio64.prompt.Edited
import io.github.cigizeta.aio64.prompt.Placeholder
import io.github.cigizeta.aio64.prompt.Prompt
import io.github.cigizeta.aio64.shareText
import io.github.cigizeta.aio64.sharesText
import kotlinx.coroutines.delay

/** The menus open without taking the focus from the text: the keyboard would
 * close at every tap on them. */
private val KEEP_KEYBOARD = PopupProperties(focusable = false)

/** The AI apps here; read again when the app comes back to the screen, since
 * one may have been installed or removed. */
@Composable
private fun rememberAiApps(state: AnalysisState): List<ShareApp> =
    remember(state.timesShown) { if (sharesText) aiApps() else emptyList() }

/** The tab where nothing floats over the screen (the desktop). */
@Composable
internal fun AskTab(state: AnalysisState, modifier: Modifier) {
    Box(modifier) {
        AskMessage(state, Modifier.fillMaxWidth())
        AskField(state, Modifier.fillMaxSize())
    }
}

/** Why there is no [AskField], when there is none. */
@Composable
internal fun AskMessage(state: AnalysisState, modifier: Modifier) {
    val text = when {
        state.isLive -> "Live game on Lichess: no AI help."
        sharesText && rememberAiApps(state).isEmpty() ->
            "No AI app found on this phone. Install one to ask it about this position."
        else -> return
    }
    Text(text, modifier.padding(horizontal = 12.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/**
 * A question about the board's position, handed to one of the AI apps on the
 * phone (copied, on the desktop): the answer stays there. As a chat's field,
 * its buttons inside. Empty, it shows in gray the default prompt and sends
 * it, so the usual question is one tap. The text takes all the height that
 * [modifier] gives, and scrolls when longer.
 */
@Composable
internal fun AskField(state: AnalysisState, modifier: Modifier) {
    state.revision
    val apps = rememberAiApps(state)
    if (state.isLive || (sharesText && apps.isEmpty())) return

    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val field = remember { PromptField(state.question) }
    var message by remember { mutableStateOf<String?>(null) }
    // Never disabled for lack of depth: a tap says what to wait for.
    fun ask(send: (String) -> Unit) {
        message = state.askRefusal()
        if (message == null) state.questionHere()?.let(send)
    }

    KeepPrompts(state)
    DisposableEffect(Unit) { onDispose { state.typing = false } }
    // Opaque to its edges: on the phone it slides over the screen.
    Box(modifier.background(colors.surface).padding(8.dp)) {
        Column(Modifier.fillMaxSize().border(1.dp, colors.outline, RoundedCornerShape(20.dp)).padding(6.dp)) {
            BasicTextField(
                value = field.value,
                onValueChange = { state.question = field.edit(it) },
                modifier = Modifier.fillMaxWidth().weight(1f).onFocusChanged { state.typing = it.isFocused },
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                visualTransformation = rememberColored(),
                decorationBox = { text ->
                    Box(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        if (field.value.text.isEmpty()) {
                            Text(
                                state.defaultPrompt.ifBlank { "Type a question..." },
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        text()
                    }
                },
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                InsertButton(onInsert = { state.question = field.insert(it) })
                if (sharesText) {
                    val app = apps.firstOrNull { it.id == state.aiApp } ?: apps.first()
                    AskButton(
                        app,
                        apps,
                        onAsk = {
                            ask {
                                if (shareText(it, app)) {
                                    // Sent, as in a chat: ready for the next.
                                    field.replace("")
                                    state.question = ""
                                    focus.clearFocus()
                                } else {
                                    message = "${app.name} is no longer on this phone."
                                }
                            }
                        },
                        onChoose = { state.chooseAiApp(it.id) },
                        Modifier.weight(1f, fill = false),
                    )
                } else {
                    // Until the question or the position changes.
                    var copied by remember(state.question, state.tree.current) { mutableStateOf(false) }
                    Button(
                        onClick = {
                            ask {
                                copyToClipboard(it)
                                copied = true
                            }
                        },
                    ) { Text(if (copied) "Copied" else "Copy") }
                }
            }
        }
    }

    message?.let {
        AlertDialog(
            onDismissRequest = { message = null },
            confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } },
            text = { Text(it) },
        )
    }
}

/** Settings > Ask AI, on the desktop and on the phone: the prompt sent when
 * the tab's field is empty. */
@Composable
fun PromptSettings(state: AnalysisState) {
    val field = remember { PromptField(state.defaultPrompt) }
    var confirmRestore by remember { mutableStateOf(false) }
    KeepPrompts(state)
    Column {
        Text(
            "The default prompt, sent when you ask without typing a question.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        InsertButton(
            onInsert = { state.editDefaultPrompt(field.insert(it)) },
            last = "Restore the original",
            lastEnabled = state.defaultPrompt != Prompt.ORIGINAL,
            onLast = { confirmRestore = true },
        )
        PromptEditor(state, field, state::editDefaultPrompt, Modifier.fillMaxWidth().heightIn(min = 240.dp))
    }
    if (confirmRestore) {
        ConfirmDialog(
            "Restore the original prompt?",
            "Your default prompt is replaced by the one Aio64 comes with.",
            "Restore",
            onClose = { confirmRestore = false },
        ) {
            state.editDefaultPrompt(Prompt.ORIGINAL)
            field.replace(Prompt.ORIGINAL)
        }
    }
}

/** Saves the prompts shortly after the last key, and on leaving. */
@Composable
private fun KeepPrompts(state: AnalysisState) {
    LaunchedEffect(state.defaultPrompt, state.aiApp) {
        delay(1000)
        state.savePrompts()
    }
    DisposableEffect(Unit) { onDispose { state.savePrompts() } }
}

/** A prompt being edited, with its cursor. */
private class PromptField(text: String) {
    var value by mutableStateOf(TextFieldValue(text, TextRange(text.length)))
        private set

    /** Each of these returns the new text. */
    fun edit(new: TextFieldValue): String {
        val whole = if (value.selection.collapsed) Prompt.backspace(value.text, value.selection.end, new.text) else null
        if (whole != null) set(whole) else value = new
        return value.text
    }

    fun insert(placeholder: Placeholder): String {
        set(Prompt.insert(value.text, value.selection.min, value.selection.max, placeholder))
        return value.text
    }

    fun replace(text: String) = set(Edited(text, text.length))

    private fun set(edited: Edited) {
        value = TextFieldValue(edited.text, TextRange(edited.cursor))
    }
}

/** A placeholder is drawn in the app's color, so that it reads as one thing,
 * not as code to be written. */
@Composable
private fun rememberColored(): VisualTransformation {
    val color = MaterialTheme.colorScheme.primary
    return remember(color) {
        VisualTransformation { text ->
            val shown = buildAnnotatedString {
                append(text.text)
                Prompt.placeholders(text.text).forEach {
                    addStyle(SpanStyle(color = color, fontWeight = FontWeight.Medium), it.first, it.last + 1)
                }
            }
            TransformedText(shown, OffsetMapping.Identity)
        }
    }
}

/** The default prompt's editor, in Settings. */
@Composable
private fun PromptEditor(state: AnalysisState, field: PromptField, onText: (String) -> Unit, modifier: Modifier) {
    DisposableEffect(Unit) { onDispose { state.typing = false } }
    OutlinedTextField(
        value = field.value,
        onValueChange = { onText(field.edit(it)) },
        modifier = modifier.onFocusChanged { state.typing = it.isFocused },
        textStyle = MaterialTheme.typography.bodyMedium,
        visualTransformation = rememberColored(),
    )
}

/** "Ask Claude", and joined to it the list of the other apps, if any. */
@Composable
private fun AskButton(
    app: ShareApp,
    apps: List<ShareApp>,
    onAsk: () -> Unit,
    onChoose: (ShareApp) -> Unit,
    modifier: Modifier,
) {
    var choosing by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val content = colors.onPrimary
    Row(
        modifier
            .height(40.dp)
            .clip(CircleShape)
            .background(colors.primary),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides content) {
            Box(
                Modifier
                    .weight(1f, fill = false)
                    .fillMaxHeight()
                    .clickable(role = Role.Button, onClick = onAsk)
                    .padding(start = 18.dp, end = if (apps.size > 1) 12.dp else 18.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "Ask ${app.name}",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (apps.size > 1) {
                Box(Modifier.width(1.dp).height(24.dp).background(content.copy(alpha = 0.4f)))
                Box(
                    Modifier
                        .width(44.dp)
                        .fillMaxHeight()
                        .clickable(role = Role.Button) { choosing = !choosing }
                        .semantics { contentDescription = "Choose the AI app" },
                    contentAlignment = Alignment.Center,
                ) {
                    DropTriangle()
                    DropdownMenu(choosing, onDismissRequest = { choosing = false }, properties = KEEP_KEYBOARD) {
                        apps.forEach {
                            DropdownMenuItem(
                                text = { Text(it.name) },
                                leadingIcon = { Image(it.icon, contentDescription = null, modifier = Modifier.size(24.dp)) },
                                onClick = {
                                    choosing = false
                                    onChoose(it)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The placeholders by name, so that none is remembered or typed; under a
 * rule, [last], if any: there it needs no room of its own. */
@Composable
private fun InsertButton(
    onInsert: (Placeholder) -> Unit,
    last: String? = null,
    lastEnabled: Boolean = true,
    onLast: () -> Unit = {},
) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = !open }) {
            Text("Insert")
            Spacer(Modifier.width(6.dp))
            DropTriangle()
        }
        DropdownMenu(open, onDismissRequest = { open = false }, properties = KEEP_KEYBOARD) {
            Placeholder.entries.forEach {
                DropdownMenuItem(
                    text = { Text(it.label) },
                    onClick = {
                        open = false
                        onInsert(it)
                    },
                )
            }
            if (last != null) {
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text(last) },
                    enabled = lastEnabled,
                    onClick = {
                        open = false
                        onLast()
                    },
                )
            }
        }
    }
}

@Composable
private fun ConfirmDialog(title: String, text: String, action: String, onClose: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = {
                onClose()
                onConfirm()
            }) { Text(action) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}
