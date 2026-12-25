package io.github.cigizeta.aio64

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * The phone was started (and unlocked once), or Aio64 updated: the games
 * still waiting for a review go on, without the app being opened (developer,
 * 2026-12-25). With none waiting, nothing starts. These are among the few
 * moments when Android lets a hidden app start a foreground service.
 */
class ResumeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        // The queue is read off this thread: Android waits for finish().
        val pending = goAsync()
        AppState.resumeReviews(context.applicationContext) { pending.finish() }
    }
}
