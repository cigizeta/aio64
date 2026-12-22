package io.github.cigizeta.aio64

import io.github.cigizeta.aio64.games.GamesDb
import io.github.cigizeta.aio64.games.LocalGames
import io.github.cigizeta.aio64.lichess.Correspondence
import io.github.cigizeta.aio64.lichess.HttpLichessApi
import io.github.cigizeta.aio64.lichess.LichessException
import io.github.cigizeta.aio64.lichess.lichessAccount
import io.github.cigizeta.aio64.settings.CredentialStore
import io.github.cigizeta.aio64.settings.DataDir
import io.github.cigizeta.aio64.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import java.io.File
import java.time.LocalDateTime

/**
 * `Aio64.exe --check`, which the scheduled task runs every 15 minutes: the opponent's moves and
 * endings while Aio64 is closed, as the phone's MovesWorker. One read of the ongoing games, as
 * the window's own service does, notified as toasts. With a window open, nothing: its service
 * notifies already, as the phone's job does nothing while the app is in front.
 *
 * Nothing may escape: an exception reaching the exe's launcher would show "Failed to launch JVM"
 * to someone who never started Aio64 (as Alfiere found). Failures go to check-error.log in the
 * data folder.
 */
fun check() {
    val dir = DataDir.path.toFile()
    try {
        // An open window answers; it does the work.
        if (Instance.send(dir, Instance.UPDATE)) return
        registerToasts()
        val settings = SettingsStore(DataDir.path).load()
        val owner = lichessAccount(settings.lichessTokenOwner) ?: return
        val token = CredentialStore(DataDir.credential("LichessToken")).load() ?: return
        val notifier = DesktopNotifier { gameId, ended -> ClickedGame(gameId, ended).link }
        val scope = CoroutineScope(Dispatchers.IO)
        try {
            val service = Correspondence(
                api = HttpLichessApi(token = { token }),
                store = LocalGames({ settings.accounts }, DataDir.path.resolve(GamesDb.FILE_NAME)),
                owner = { owner },
                scope = scope,
                io = Dispatchers.IO,
                notifier = notifier,
            )
            runBlocking { service.readAll() }
        } catch (e: LichessException) {
            // The next run tries again.
            log(dir, "Moves check: ${e.message}")
        } finally {
            scope.cancel()
            notifier.flush()
        }
    } catch (e: Throwable) {
        log(dir, e.stackTraceToString())
    }
}

private fun log(dir: File, text: String) {
    runCatching { File(dir, "check-error.log").appendText("${LocalDateTime.now()} $text\n") }
}
