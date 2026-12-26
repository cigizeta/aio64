package io.github.cigizeta.aio64

import io.github.cigizeta.aio64.games.GameRecord
import io.github.cigizeta.aio64.lichess.MoveNotifier
import io.github.cigizeta.aio64.lichess.OngoingGame
import io.github.cigizeta.aio64.lichess.abortedText
import io.github.cigizeta.aio64.lichess.endedText
import io.github.cigizeta.aio64.lichess.movedText
import io.github.cigizeta.aio64.settings.DataDir
import io.github.cigizeta.aio64.toast.registerIdentity
import io.github.cigizeta.aio64.toast.removeToast
import io.github.cigizeta.aio64.toast.showToast
import java.io.File
import java.util.concurrent.Executors

/**
 * The opponent's moves and endings as Windows toasts, one per game (its tag is the game's id),
 * with the phone's texts. A click opens [launch]'s address for the game. The calls go to one
 * background thread of their own: WinRT wants its own apartment, which the UI thread is not, and
 * a slow call must not hold up the window. A failure is only printed: a missing toast must never
 * stop Aio64.
 */
class DesktopNotifier(private val launch: (gameId: String, ended: Boolean) -> String) : MoveNotifier {
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "toasts").apply { isDaemon = true } }

    override fun moved(game: OngoingGame, before: OngoingGame?) {
        val (title, text) = movedText(game, before)
        post(game.gameId, title, text, ended = false)
    }

    override fun ended(record: GameRecord, me: String) {
        val (title, text) = endedText(record, me)
        post(record.siteId, title, text, ended = true)
    }

    // Clicked, the app says that the game is no longer being played.
    override fun aborted(game: OngoingGame) {
        val (title, text) = abortedText(game)
        post(game.gameId, title, text, ended = false)
    }

    /** Removes the toast tagged [gameId] (or any other tag given to [show]). */
    override fun cancel(gameId: String) {
        worker.execute { runCatching { removeToast(gameId) }.onFailure { it.printStackTrace() } }
    }

    /** Waits for the toasts asked so far: the background check ends its
     * process right after, which would drop them. */
    fun flush() {
        worker.shutdown()
        worker.awaitTermination(30, java.util.concurrent.TimeUnit.SECONDS)
    }

    /** Any other toast, tagged [tag] (so [cancel] with it removes it), opening [link]: a finished
     * review's. */
    fun show(tag: String, title: String, text: String, link: String) {
        worker.execute { runCatching { showToast(tag, title, text, link) }.onFailure { it.printStackTrace() } }
    }

    private fun post(gameId: String, title: String, text: String, ended: Boolean) = show(gameId, title, text, launch(gameId, ended))
}

/**
 * The toasts' header and icon: Aio64's identity, written at every start (it repairs removed keys
 * and follows a moved folder). Windows reads the icon from a file on disk, so the .ico on the
 * classpath (rendered at build time from aio64-icon.svg) is copied to the data folder first.
 */
fun registerToasts() {
    val icon = runCatching {
        val file = File(DataDir.path.toFile(), "aio64.ico")
        Thread.currentThread().contextClassLoader.getResourceAsStream("aio64.ico")!!
            .use { input -> file.outputStream().use { input.copyTo(it) } }
        file.absolutePath
    }.getOrNull()
    runCatching { registerIdentity(icon) }.onFailure { it.printStackTrace() }
}
