package io.github.cigizeta.aio64

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.compose.runtime.snapshotFlow
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import io.github.cigizeta.aio64.games.key
import io.github.cigizeta.aio64.ui.AnalysisState
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch

/**
 * Keeps the app running while games wait for a review (developer,
 * 2026-12-25): hidden without it, Android soon stopped the app to free its
 * memory, Stockfish with it. It reviews nothing itself: the queue's loop
 * runs in the app's own state. Started only with the app in front, or by
 * [ResumeReceiver], as Android wants; it ends by itself when no review is
 * pending. Its
 * notification, which Android requires, is silent and shows how far the
 * review is; a completed review is not notified.
 */
class ReviewService : Service() {
    private val scope = MainScope()
    private val manager by lazy { NotificationManagerCompat.from(this) }

    /** Keeps the processor awake with the screen off, which a service
     * alone does not. */
    private val wakeLock by lazy {
        getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "aio64:review")
            .apply { setReferenceCounted(false) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Game reviews", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shown while your games are being reviewed"
                setShowBadge(false)
            },
        )
    }

    /** The latest start: stopping by it, never without it, lets a start
     * asked meanwhile (another game queued) go on. */
    private var lastStart = 0
    private var following = false

    /** Follows the queue until it empties. Only once in the foreground:
     * Android stops an app whose service ends before getting there. */
    private fun follow(state: AnalysisState) {
        if (following) return
        following = true
        scope.launch {
            snapshotFlow { state.reviewsPending }.collect { if (!it) stopSelf(lastStart) }
        }
        scope.launch {
            // Conflated, a second apart: only the latest progress is shown.
            snapshotFlow { state.reviewRun to state.reviewsWaiting }.conflate().collect {
                if (!state.reviewsPending) return@collect
                // Renewed at every step, so that a stuck engine cannot keep
                // the processor awake for long.
                wakeLock.acquire(WAKE_MS)
                // Between two games, the one just reviewed may still be
                // counted: what is shown stays until the next one starts.
                if (state.reviewRun != null) show(state)
                delay(1000)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStart = startId
        val state = AppState.current
        try {
            ServiceCompat.startForeground(this, NOTIFICATION, notification(state), type())
        } catch (e: IllegalStateException) {
            Log.w("Aio64", "The review service was not allowed", e)
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (state == null || !state.reviewsPending) stopSelf(startId) else follow(state)
        // Killed all the same: the reviews resume when the app is opened.
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        if (wakeLock.isHeld) wakeLock.release()
        super.onDestroy()
    }

    // The constant is newer than the oldest Android supported, where
    // ServiceCompat leaves it out.
    @SuppressLint("InlinedApi")
    private fun type() = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE

    // Checked by areNotificationsEnabled(), which covers the permission.
    @SuppressLint("MissingPermission")
    private fun show(state: AnalysisState) {
        if (!manager.areNotificationsEnabled()) return
        try {
            manager.notify(NOTIFICATION, notification(state))
        } catch (e: SecurityException) {
            // Refused between the check and the post.
            Log.w("Aio64", "Notification not allowed")
        }
    }

    private fun notification(state: AnalysisState?): Notification {
        val run = state?.reviewRun
        // The whole queue, the game under review included: it goes up and
        // down as games are queued and done.
        val title = when (val games = state?.reviewsWaiting?.size ?: 0) {
            0 -> "Reviewing games"
            1 -> "Reviewing 1 game"
            else -> "Reviewing $games games"
        }
        // Of the one game named, so that it is not taken for the queue's
        // (developer, 2026-12-25). No progress bar, for the same reason. The
        // number first: a long line is cut at its end.
        val text = if (run == null) "Starting..." else "${run.progress?.percent ?: 0}% of ${run.players}"
        val open = Intent(this, MainActivity::class.java)
            .setAction(ACTION_REVIEW)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        // The game under review, or the one about to be.
        (run?.game ?: state?.reviewsWaiting?.firstOrNull())?.let { (site, siteId) ->
            open.putExtra(EXTRA_SITE, site.key).putExtra(EXTRA_GAME, siteId)
        }
        val tap = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, CHANNEL)
            // The bulb tells it from the moves and results in the status bar
            // (developer, 2026-12-25).
            .setSmallIcon(R.drawable.ic_notification_review)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(tap)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .build()
    }

    companion object {
        private const val CHANNEL = "reviews"

        /** Its notification's ID, apart from the games' ones (hashes of
         * their IDs) for all practical purposes. */
        private const val NOTIFICATION = 64

        /** Far longer than any one search. */
        private const val WAKE_MS = 10 * 60_000L

        const val ACTION_REVIEW = "io.github.cigizeta.aio64.OPEN_REVIEW"
        const val EXTRA_SITE = "site"
        const val EXTRA_GAME = "game"

        /** Starts the service, or nothing where Android refuses (the app
         * just left the screen): the next time it is in front tries again. */
        fun start(context: Context) {
            try {
                context.startForegroundService(Intent(context, ReviewService::class.java))
            } catch (e: IllegalStateException) {
                Log.w("Aio64", "The review service was not started", e)
            }
        }
    }
}
