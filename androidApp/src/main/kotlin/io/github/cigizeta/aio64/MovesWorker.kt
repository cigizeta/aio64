package io.github.cigizeta.aio64

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import io.github.cigizeta.aio64.games.LocalGames
import io.github.cigizeta.aio64.lichess.Correspondence
import io.github.cigizeta.aio64.lichess.HttpLichessApi
import io.github.cigizeta.aio64.lichess.LichessException
import io.github.cigizeta.aio64.lichess.lichessAccount
import io.github.cigizeta.aio64.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import java.util.concurrent.TimeUnit

/**
 * The opponent's moves and endings while the app is closed: every 15
 * minutes (Android's shortest period), whenever a network is there, one
 * read of the ongoing games, as the app's own service does, notified
 * through [AndroidNotifier]. The read is saved whether or not
 * notifications are allowed, so moves made while they were off are never
 * notified later. In front, the app's service does it all: the job then
 * does nothing.
 */
class MovesWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        if (appInFront) return Result.success()
        val context = applicationContext
        val settings = SettingsStore(context.filesDir.toPath()).load()
        val owner = lichessAccount(settings.lichessTokenOwner) ?: return Result.success()
        val token = TokenStore(context.filesDir).load() ?: return Result.success()
        val scope = CoroutineScope(Dispatchers.IO)
        try {
            val service = Correspondence(
                api = HttpLichessApi(token = { token }),
                store = LocalGames({ settings.accounts }, gamesFile(context)),
                owner = { owner },
                scope = scope,
                io = Dispatchers.IO,
                notifier = AndroidNotifier(context),
            )
            runBlocking { service.readAll() }
        } catch (e: LichessException) {
            // The next run tries again.
            Log.w("Aio64", "Moves check: ${e.message}")
        } finally {
            scope.cancel()
        }
        return Result.success()
    }

    companion object {
        private const val NAME = "moves-check"

        /** Set while the app is in front, where its own service notifies. */
        @Volatile var appInFront = false

        /** Scheduled once while a token exists: later calls keep the
         * schedule, which Android keeps across restarts. */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<MovesWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        /** Without a token there is nothing to check. */
        fun unschedule(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(NAME)
        }
    }
}
