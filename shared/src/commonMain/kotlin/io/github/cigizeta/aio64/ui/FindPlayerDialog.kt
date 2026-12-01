package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.window.PopupProperties
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.games.title
import io.github.cigizeta.aio64.lichess.PlayerHit
import io.github.cigizeta.aio64.players.sortSuggestions
import io.github.cigizeta.aio64.players.suggestTerm
import io.github.cigizeta.aio64.settings.Site
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val MAX_SUGGESTIONS = 6

/** The site last searched, kept while the app runs. */
private var lastSite: Site = Site.Lichess

/**
 * Find player (the app menu): a site, a username, and on Lichess
 * suggestions as you type. Open hands over to the profile popup, which
 * handles "not found", the official link and Challenge.
 */
@Composable
fun FindPlayerDialog(state: AnalysisState, onClose: () -> Unit) {
    var site by remember { mutableStateOf(lastSite) }
    var text by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<PlayerHit>>(emptyList()) }
    // Closed by a click elsewhere; opens again on the next keystroke.
    var dropDown by remember { mutableStateOf(true) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    // Suggestions after a short pause in typing, not per keystroke; a
    // failure just leaves none.
    LaunchedEffect(site, text) {
        val term = suggestTerm(site, text)
        if (term == null) {
            hits = emptyList()
            return@LaunchedEffect
        }
        delay(300)
        val profiles = state.profiles ?: return@LaunchedEffect
        hits = try {
            sortSuggestions(withContext(Dispatchers.Default) { profiles.suggest(term) }).take(MAX_SUGGESTIONS)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            emptyList()
        }
    }

    fun open(name: String) {
        val username = name.trim()
        if (username.isEmpty()) return
        lastSite = site
        onClose()
        state.showProfile(site, username)
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Find player") },
        text = {
            Column(Modifier.width(360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    for (s in listOf(Site.Lichess, Site.ChessCom)) {
                        Row(Modifier.clickable { site = s }.padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = site == s, onClick = { site = s })
                            Text(s.title)
                        }
                    }
                }
                // The suggestions drop down under the field, over the dialog,
                // which so keeps its size. The drop-down never takes the
                // focus: typing goes on in the field.
                Box {
                    OutlinedTextField(
                        value = text,
                        onValueChange = {
                            text = it
                            dropDown = true
                        },
                        label = { Text("Username") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { open(text) }, onDone = { open(text) }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    )
                    DropdownMenu(
                        expanded = dropDown && hits.isNotEmpty(),
                        onDismissRequest = { dropDown = false },
                        properties = PopupProperties(focusable = false),
                        modifier = Modifier.width(360.dp),
                    ) {
                        // Compact rows, few of them: the list must fit below the
                        // field, or the popup moves up and covers it.
                        for (hit in hits) {
                            DropdownMenuItem(
                                text = { Text(titledName(hit.title, hit.name), maxLines = 1) },
                                onClick = { open(hit.name) },
                                modifier = Modifier.height(32.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp),
                            )
                        }
                    }
                }
                val small = MaterialTheme.typography.bodySmall
                val muted = MaterialTheme.colorScheme.onSurfaceVariant
                Text(
                    if (site == Site.ChessCom) "The exact username: Chess.com offers no search." else "Suggestions from 4 letters.",
                    style = small,
                    color = muted,
                )
            }
        },
        confirmButton = { TextButton(onClick = { open(text) }, enabled = text.isNotBlank()) { Text("Open") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}
