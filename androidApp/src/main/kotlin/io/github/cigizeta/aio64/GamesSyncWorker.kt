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
import io.github.cigizeta.aio64.games.GamesDb
import io.github.cigizeta.aio64.games.LocalGames
import io.github.cigizeta.aio64.settings.SettingsStore
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Path
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit

/** The games database, in the app's files: kept by updates, deleted on uninstall. */
fun gamesFile(context: Context): Path = File(context.filesDir, GamesDb.FILE_NAME).toPath()

/**
 * The daily sync of the followed accounts' finished games, in the
 * background, whether or not the app is running: it reads the accounts
 * from the saved settings itself. A failure waits for the next day (or a
 * manual sync from ☰).
 */
class GamesSyncWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val accounts = SettingsStore(applicationContext.filesDir.toPath()).load().accounts
        if (accounts.isEmpty()) return Result.success()
        val problems = runBlocking { LocalGames({ accounts }, gamesFile(applicationContext)).syncAll {} }
        if (problems.isNotEmpty()) Log.w("Aio64", "Daily games sync: $problems")
        return Result.success()
    }

    companion object {
        private const val NAME = "games-sync"

        /**
         * Every 24 hours from the next midnight UTC, whenever a network is
         * there (no battery condition). Scheduled once: later calls keep the
         * schedule, which Android keeps across restarts.
         */
        fun schedule(context: Context) {
            val now = java.time.Instant.now()
            val midnight = LocalDate.now(ZoneOffset.UTC).plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC)
            val request = PeriodicWorkRequestBuilder<GamesSyncWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(Duration.between(now, midnight).toMillis(), TimeUnit.MILLISECONDS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
