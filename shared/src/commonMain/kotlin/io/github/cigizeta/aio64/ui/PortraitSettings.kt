package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.lichess.BotGames
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.EngineOptions

/** The sections of the portrait Settings: only those that work on the phone. */
enum class SettingsSection(val title: String) {
    Engine("Engine"),
    Accounts("Accounts"),
    LichessToken("Lichess Token"),
    WatchedBots("Watched bots"),
}

/**
 * Settings on a phone held upright: the list of sections, each with its
 * current value, or the open [section] in its place. Both fill the screen.
 * [onBack] goes one step back (section, list, board), as the system's Back
 * gesture does; the app owns [section] so that the two agree.
 */
@Composable
fun PortraitSettings(
    section: SettingsSection?,
    onSection: (SettingsSection) -> Unit,
    onBack: () -> Unit,
    engine: EngineOptions,
    onEngine: (EngineOptions) -> Unit,
    accounts: List<Account>,
    /** Null if the account exists on its site, else a message. */
    checkAccount: suspend (Account) -> String?,
    onAddAccount: (Account) -> Unit,
    onDeleteAccount: (Account) -> Unit,
    /** The Lichess account owning the Lichess token, or null. */
    tokenOwner: String?,
    tokenExpires: Long?,
    /** What is going on with the token or went wrong, or null. */
    tokenStatus: String?,
    tokenBusy: Boolean,
    onGetToken: () -> Unit,
    onRemoveToken: () -> Unit,
    /** Holds the watched bots, and saves them itself. */
    botGames: BotGames?,
    /** Notifications are not allowed while there is a token: a line at
     * the end of the list tells so, and opens Android's settings. */
    notificationsOff: Boolean = false,
    onNotifications: () -> Unit = {},
) {
    Column(Modifier.fillMaxSize()) {
        // Tinted and as tall as the board screen's top bar.
        Row(
            Modifier.fillMaxWidth().height(48.dp).background(MaterialTheme.colorScheme.surfaceVariant),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = "Back" }) { BackIcon() }
            Text(section?.title ?: "Settings", style = MaterialTheme.typography.titleMedium)
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            when (section) {
                null -> ScrollColumn(Modifier.fillMaxSize()) {
                    SettingsSection.entries.forEach {
                        val value = when (it) {
                            SettingsSection.Engine -> summary(engine)
                            SettingsSection.Accounts -> when (accounts.size) {
                                0 -> "No accounts yet"
                                1 -> "1 account"
                                else -> "${accounts.size} accounts"
                            }
                            SettingsSection.LichessToken -> when {
                                tokenOwner == null -> "No token"
                                isExpired(tokenExpires) -> "$tokenOwner, expired"
                                else -> tokenOwner
                            }
                            SettingsSection.WatchedBots -> when (val n = botGames?.bots?.size ?: 0) {
                                0 -> "No bots yet"
                                1 -> "1 bot"
                                else -> "$n bots"
                            }
                        }
                        Column(Modifier.fillMaxWidth().clickable { onSection(it) }.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Text(it.title, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                value,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    if (notificationsOff) {
                        Column(Modifier.fillMaxWidth().clickable(onClick = onNotifications).padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Text("Notifications are off", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "No moves or results are notified. Tap to allow them.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }

                SettingsSection.Engine -> ScrollColumn(Modifier.fillMaxSize(), Modifier.padding(16.dp)) {
                    EngineSettings(engine, onEngine, narrow = true)
                }

                SettingsSection.Accounts -> ScrollColumn(Modifier.fillMaxSize(), Modifier.padding(16.dp)) {
                    AccountSettings(accounts, tokenOwner, checkAccount, onAddAccount, onDeleteAccount)
                }

                SettingsSection.LichessToken -> ScrollColumn(Modifier.fillMaxSize(), Modifier.padding(16.dp)) {
                    TokenSettings(tokenOwner, tokenExpires, tokenStatus, tokenBusy, onGetToken, onRemoveToken)
                }

                SettingsSection.WatchedBots -> ScrollColumn(Modifier.fillMaxSize(), Modifier.padding(16.dp)) {
                    if (botGames != null) WatchedBotSettings(botGames)
                }
            }
        }
    }
}

/** "3 lines, depth 24, 2 threads, 64 MB". */
private fun summary(o: EngineOptions): String {
    fun count(n: Int, what: String) = if (n == 1) "1 $what" else "$n ${what}s"
    val depth = o.depth?.let { "depth $it" } ?: "infinite depth"
    return "${count(o.lines, "line")}, $depth, ${count(o.threads, "thread")}, ${o.hashMb} MB"
}

/** An arrow pointing left, drawn like the app's other icons. */
@Composable
internal fun BackIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val w = size.width
        val stroke = 2.5.dp.toPx()
        val tip = Offset(w * 0.16f, w / 2)
        drawLine(color, tip, Offset(w * 0.84f, w / 2), stroke, StrokeCap.Round)
        drawLine(color, tip, Offset(w * 0.44f, w * 0.22f), stroke, StrokeCap.Round)
        drawLine(color, tip, Offset(w * 0.44f, w * 0.78f), stroke, StrokeCap.Round)
    }
}
