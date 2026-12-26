package io.github.cigizeta.aio64

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import io.github.cigizeta.aio64.games.GameRecord
import io.github.cigizeta.aio64.lichess.MoveNotifier
import io.github.cigizeta.aio64.lichess.OngoingGame
import io.github.cigizeta.aio64.lichess.abortedText
import io.github.cigizeta.aio64.lichess.endedText
import io.github.cigizeta.aio64.lichess.movedText

/**
 * The opponent's moves and endings as Android notifications, one per game
 * (its ID is the game's), opening that game when tapped. Whether they are
 * allowed is asked at every post, never remembered: allowed again in
 * Android's settings, they work from the next one.
 */
class AndroidNotifier(context: Context) : MoveNotifier {
    private val app = context.applicationContext
    private val manager = NotificationManagerCompat.from(app)

    init {
        // A channel's importance, sound and vibration are fixed once
        // created: a change needs a new channel ID, and the old ones deleted.
        manager.deleteNotificationChannel("moves")
        manager.deleteNotificationChannel("moves-sound")
        // High importance pops the notification up as a banner, then it stays
        // in the shade (developer, 2026-12-23); the default sound, never a
        // vibration (developer, 2026-12-22).
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Moves and results", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "The opponent's moves and the end of your Lichess correspondence games"
                enableVibration(false)
                vibrationPattern = null
            },
        )
    }

    override fun moved(game: OngoingGame, before: OngoingGame?) {
        val (title, text) = movedText(game, before)
        post(game.gameId, title, text, ended = false)
    }

    override fun ended(record: GameRecord, me: String) {
        val (title, text) = endedText(record, me)
        post(record.siteId, title, text, ended = true)
    }

    // Tapped, the app says that the game is no longer being played.
    override fun aborted(game: OngoingGame) {
        val (title, text) = abortedText(game)
        post(game.gameId, title, text, ended = false)
    }

    override fun cancel(gameId: String) {
        manager.cancel(gameId.hashCode())
    }

    // Checked by enabled(), which covers the permission.
    @SuppressLint("MissingPermission")
    private fun post(gameId: String, title: String, text: String, ended: Boolean) {
        if (!enabled(app)) return
        val open = Intent(app, MainActivity::class.java)
            .setAction(ACTION_OPEN)
            .putExtra(EXTRA_GAME, gameId)
            .putExtra(EXTRA_ENDED, ended)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val tap = PendingIntent.getActivity(
            app,
            gameId.hashCode(),
            open,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(tap)
            .setAutoCancel(true)
            // No category: as a message (CATEGORY_MESSAGE) from no known
            // person, Do Not Disturb silenced it and never popped it up;
            // alfiere, with none, pops up (developer, 2026-12-23).
            .setVibrate(null)
            .build()
        try {
            manager.notify(gameId.hashCode(), notification)
        } catch (e: SecurityException) {
            // Refused between the check and the post.
            Log.w("Aio64", "Notification not allowed")
        }
    }

    companion object {
        private const val CHANNEL = "moves-popup"
        const val ACTION_OPEN = "io.github.cigizeta.aio64.OPEN_GAME"
        const val EXTRA_GAME = "game"
        const val EXTRA_ENDED = "ended"

        /** Whether notifications may be posted now (on Android 13 and
         * later, also whether the permission is granted). */
        fun enabled(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
}
