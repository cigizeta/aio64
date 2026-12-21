package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import io.github.cigizeta.aio64.ShareApp
import io.github.cigizeta.aio64.aiApps
import io.github.cigizeta.aio64.copyToClipboard
import io.github.cigizeta.aio64.prompt.Prompt
import io.github.cigizeta.aio64.shareText
import io.github.cigizeta.aio64.sharesText

/** The menu opens without taking the focus from the text: the keyboard would
 * close at every tap on it. */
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
 * its button inside. Empty, it asks the default question, shown in gray: the
 * usual one is one tap. The text takes all the height that [modifier] gives,
 * and scrolls when longer. [cursor]: whether to draw it; on the phone, only
 * with the keyboard in view.
 */
@Composable
internal fun AskField(state: AnalysisState, modifier: Modifier, cursor: Boolean = true) {
    state.revision
    val apps = rememberAiApps(state)
    if (state.isLive || (sharesText && apps.isEmpty())) return

    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    // The question with its cursor. Until something is typed, the field holds
    // the default question in gray, as real text: the cursor can go inside it
    // or at its end, to edit or extend it, and typing at its start replaces it.
    // The cursor starts at the start of the default, or at the end of a typed
    // question; after that it is where the tap put it (moving it when the
    // keyboard opened would undo the tap that opened it).
    fun shown(question: String) =
        if (question.isEmpty()) TextFieldValue(Prompt.DEFAULT, TextRange(0))
        else TextFieldValue(question, TextRange(question.length))
    var value by remember { mutableStateOf(shown(state.question)) }
    fun edit(new: TextFieldValue) {
        val untouched = state.question.isEmpty()
        when {
            new.text.isEmpty() -> {
                state.question = ""
                value = shown("")
            }
            untouched && new.text == Prompt.DEFAULT -> value = new
            // Typed at the start of the default: an alternative, not an edit.
            untouched && value.selection == TextRange(0) && new.text.endsWith(Prompt.DEFAULT) -> {
                val typed = new.text.removeSuffix(Prompt.DEFAULT)
                state.question = typed
                value = TextFieldValue(typed, TextRange(typed.length))
            }
            else -> {
                state.question = new.text
                value = new
            }
        }
    }
    var message by remember { mutableStateOf<String?>(null) }
    // Never disabled for lack of depth: a tap says what to wait for.
    fun ask(send: (String) -> Unit) {
        message = state.askRefusal()
        if (message == null) state.questionHere()?.let(send)
    }

    DisposableEffect(Unit) { onDispose { state.typing = false } }
    // A move on the board ends the typing: no cursor left blinking.
    LaunchedEffect(state.tree.current) { if (state.typing) focus.clearFocus() }
    // Opaque to its edges: on the phone it slides over the screen.
    Box(modifier.background(colors.surface).padding(8.dp)) {
        Column(Modifier.fillMaxSize().border(1.dp, colors.outline, RoundedCornerShape(20.dp)).padding(6.dp)) {
            BasicTextField(
                value = value,
                onValueChange = ::edit,
                modifier = Modifier.fillMaxWidth().weight(1f).onFocusChanged { state.typing = it.isFocused },
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = if (state.question.isEmpty()) colors.onSurfaceVariant else colors.onSurface,
                ),
                cursorBrush = SolidColor(if (cursor) colors.primary else Color.Transparent),
                decorationBox = { text ->
                    Box(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) { text() }
                },
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (sharesText) {
                    val app = apps.firstOrNull { it.id == state.aiApp } ?: apps.first()
                    AskButton(
                        app,
                        apps,
                        onAsk = {
                            ask {
                                if (shareText(it, app)) {
                                    // The question stays: back from the AI
                                    // app, one often asks it again elsewhere
                                    // or edits it, as with Copy.
                                    focus.clearFocus()
                                } else {
                                    message = "${app.name} is no longer on this phone."
                                }
                            }
                        },
                        onChoose = { state.chooseAiApp(it.id) },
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

/** "Ask Claude", and joined to it the list of the other apps, if any. */
@Composable
private fun AskButton(app: ShareApp, apps: List<ShareApp>, onAsk: () -> Unit, onChoose: (ShareApp) -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val content = colors.onPrimary
    Row(
        Modifier.height(40.dp).clip(CircleShape).background(colors.primary),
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
