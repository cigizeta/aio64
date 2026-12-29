package io.github.cigizeta.aio64

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

// Tap only on the phone, as Platform.kt says.
actual val supportsDrag: Boolean = false

actual val portraitLayouts: Boolean = true

actual val softKeyboard: Boolean = true

actual val cpuCores: Int = Runtime.getRuntime().availableProcessors()

actual fun defaultEngineOptions(): io.github.cigizeta.aio64.settings.EngineOptions =
    io.github.cigizeta.aio64.settings.EngineOptions.phoneDefaults()

// The same java.time code as on the desktop (available on every supported API level).
actual fun todayUtcMillis(): Long = java.time.LocalDate.now().toEpochDay() * 86_400_000L

actual fun localDate(epochMillis: Long): String =
    java.time.Instant.ofEpochMilli(epochMillis).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()

actual fun localDateTime(epochMillis: Long): String =
    java.time.Instant.ofEpochMilli(epochMillis).atZone(java.time.ZoneId.systemDefault())
        .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", java.util.Locale.ENGLISH))

actual fun localDayOf(epochMillis: Long): Long =
    java.time.Instant.ofEpochMilli(epochMillis).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay() * 86_400_000L

actual fun localDayStart(utcDay: Long): Long =
    java.time.LocalDate.ofEpochDay(Math.floorDiv(utcDay, 86_400_000L))
        .atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

// British English: the week starts on Monday, as on the desktop.
actual fun pickerLocale(): androidx.compose.material3.CalendarLocale = java.util.Locale.UK

actual val appVersion: String
    get() = AndroidPlatform.versionName

actual fun copyToClipboard(text: String) {
    val clipboard = AndroidPlatform.context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Aio64", text))
}

actual val sharesText: Boolean = true

private fun sendIntent() = Intent(Intent.ACTION_SEND).setType("text/plain")

/** ChatGPT, Claude, Gemini, Perplexity, DeepSeek, Mistral, Grok. Android has
 * no category for AI apps, so they are listed. */
private val AI_PACKAGES = setOf(
    "com.openai.chatgpt",
    "com.anthropic.claude",
    "com.google.android.apps.bard",
    "ai.perplexity.app.android",
    "com.deepseek.chat",
    "ai.mistral.chat",
    "ai.x.grok",
)

// Other apps are visible only through the manifest's <queries>.
actual fun aiApps(): List<ShareApp> {
    val packages = AndroidPlatform.context.packageManager
    return packages.queryIntentActivities(sendIntent(), 0)
        .filter { it.activityInfo.exported && it.activityInfo.packageName in AI_PACKAGES }
        .map { it.activityInfo.applicationInfo }
        .distinctBy { it.packageName }
        .map { ShareApp(it.packageName, it.loadLabel(packages).toString(), it.loadIcon(packages).toImage()) }
        .sortedBy { it.name.lowercase() }
}

private fun Drawable.toImage(): ImageBitmap {
    val size = 96
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    setBounds(0, 0, size, size)
    draw(Canvas(bitmap))
    return bitmap.asImageBitmap()
}

actual fun shareText(text: String, app: ShareApp): Shared = try {
    // The context is the application's, not an activity's: Android then
    // requires a new task.
    AndroidPlatform.context.startActivity(
        sendIntent().putExtra(Intent.EXTRA_TEXT, text).setPackage(app.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
    Shared.Sent
} catch (_: ActivityNotFoundException) {
    Shared.Gone
}

actual val hasScrollbars: Boolean = false

// Android shows no scroll bars.
@Composable
actual fun VerticalScrollbarFor(state: ScrollState, modifier: Modifier) {
}

@Composable
actual fun VerticalScrollbarFor(state: LazyListState, modifier: Modifier) {
}
