package io.github.cigizeta.mentes

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.cigizeta.mentes.lichess.PlayingGame
import io.github.cigizeta.mentes.settings.TokenStore
import io.github.cigizeta.mentes.ui.GamesScreen
import io.github.cigizeta.mentes.ui.SettingsScreen

private enum class Destination(val label: String, val glyph: String) {
    Games("Games", "♟"),
    Settings("Settings", "⚙"),
}

@Composable
fun App(tokenStore: TokenStore) {
    var token by remember { mutableStateOf(tokenStore.load()) }
    var destination by remember { mutableStateOf(if (token == null) Destination.Settings else Destination.Games) }
    // An open game takes the whole window, as in the official app; its own
    // back arrow returns to the list and brings the navigation back.
    var opened by remember { mutableStateOf<PlayingGame?>(null) }
    val inGame = opened != null

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            // Narrow windows (the phone) get a bottom bar, wide ones a side
            // rail; decided by width, not by platform.
            BoxWithConstraints {
                val content = @Composable { modifier: Modifier ->
                    when (destination) {
                        Destination.Games -> GamesScreen(
                            token = token,
                            onOpenSettings = { destination = Destination.Settings },
                            opened = opened,
                            onOpen = { opened = it },
                            modifier = modifier,
                        )
                        Destination.Settings -> SettingsScreen(
                            token = token,
                            onTokenSaved = {
                                tokenStore.save(it)
                                token = it
                            },
                            modifier = modifier,
                        )
                    }
                }
                if (inGame && destination == Destination.Games) {
                    content(Modifier.fillMaxSize())
                } else if (maxWidth < 600.dp) {
                    Column {
                        content(Modifier.weight(1f))
                        NavigationBar {
                            Destination.entries.forEach {
                                NavigationBarItem(
                                    selected = destination == it,
                                    onClick = { destination = it },
                                    icon = { Text(it.glyph) },
                                    label = { Text(it.label) },
                                )
                            }
                        }
                    }
                } else {
                    Row {
                        NavigationRail {
                            Destination.entries.forEach {
                                NavigationRailItem(
                                    selected = destination == it,
                                    onClick = { destination = it },
                                    icon = { Text(it.glyph) },
                                    label = { Text(it.label) },
                                )
                            }
                        }
                        content(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
