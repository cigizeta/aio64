package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.games.title
import io.github.cigizeta.aio64.players.PlayerProfile
import io.github.cigizeta.aio64.players.ProfileException
import io.github.cigizeta.aio64.players.ProfileParsers
import io.github.cigizeta.aio64.settings.Site
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the profile popup shows. */
sealed interface ProfileView {
    data object Loading : ProfileView
    data class Found(val profile: PlayerProfile) : ProfileView
    data object NotFound : ProfileView
    data class Failed(val message: String) : ProfileView
}

/**
 * The profile popup, opened from a player's name in a game row, and the
 * challenge dialog it can lead to. Hosted once, by the analysis screen.
 */
@Composable
fun ProfileHost(state: AnalysisState) {
    state.profileShown?.let { (site, username) -> ProfileDialog(state, site, username) }
    val to = state.challengeTo
    val service = state.correspondence
    if (to != null && service != null) {
        val scope = rememberCoroutineScope()
        GameRequestDialog(
            title = "Challenge $to",
            send = "Send challenge",
            initial = state.lastRequest,
            onSend = { request ->
                state.lastRequest = request
                state.challengeTo = null
                scope.launch { service.challenge(to, request)?.let { state.notice = it } }
            },
            onClose = { state.challengeTo = null },
        )
    }
}

@Composable
private fun ProfileDialog(state: AnalysisState, site: Site, username: String) {
    var view by remember(site, username) { mutableStateOf<ProfileView>(ProfileView.Loading) }
    LaunchedEffect(site, username) {
        val profiles = state.profiles
        view = if (profiles == null) {
            ProfileView.Failed("Profiles are not available.")
        } else {
            try {
                // Off the UI thread: one short blocking read, now and then.
                withContext(Dispatchers.Default) { profiles.profile(site, username) }
                    ?.let { ProfileView.Found(it) } ?: ProfileView.NotFound
            } catch (e: ProfileException) {
                ProfileView.Failed(e.message ?: "The profile could not be read.")
            }
        }
    }
    val close = { state.profileShown = null }
    val found = (view as? ProfileView.Found)?.profile
    val owner = if (state.correspondence != null) state.lichessOwner() else null
    val uri = LocalUriHandler.current
    AlertDialog(
        onDismissRequest = close,
        title = { Text(found?.let { listOfNotNull(it.title, it.username).joinToString(" ") } ?: username) },
        text = {
            when (val v = view) {
                ProfileView.Loading -> Text("Reading the profile...")
                ProfileView.NotFound -> Text("No ${site.title} player \"$username\".")
                is ProfileView.Failed -> Text(v.message)
                is ProfileView.Found -> ProfileCard(v.profile)
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (found != null) {
                    TextButton(onClick = { uri.openUri(found.url) }) { Text("Open on ${site.title}") }
                }
                if (found != null && ProfileParsers.canChallenge(found, owner)) {
                    TextButton(onClick = {
                        state.profileShown = null
                        state.challengeTo = found.username
                    }) { Text("Challenge") }
                }
                TextButton(onClick = close) { Text("Close") }
            }
        },
    )
}

@Composable
private fun ProfileCard(p: PlayerProfile) {
    val small = MaterialTheme.typography.bodySmall
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val facts = listOfNotNull(
            p.site.title,
            p.country,
            p.memberSince?.let { "member since ${io.github.cigizeta.aio64.localDate(it)}" },
            "account closed".takeIf { p.closed },
        )
        Text(facts.joinToString(" · "), style = small, color = muted)
        if (p.ratings.isEmpty()) {
            Text("No rated games.", style = small, color = muted)
        }
        for (r in p.ratings) {
            Row {
                Text(r.name, Modifier.width(120.dp))
                Text(r.rating.toString() + if (r.provisional) "?" else "", Modifier.width(56.dp), fontWeight = FontWeight.SemiBold)
                r.games?.let { Text(if (it == 1) "1 game" else "$it games", style = small, color = muted) }
            }
        }
    }
}
