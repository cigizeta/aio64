package io.github.cigizeta.aio64

/** Drag-and-drop move input: on desktop only; the phone is tap only. */
expect val supportsDrag: Boolean

/** Whether a window taller than wide gets the portrait layout: on Android
 * only; the desktop always keeps its own layout. */
expect val portraitLayouts: Boolean

/** The CPU cores available, the upper bound of the engine's threads. */
expect val cpuCores: Int

/** The most memory the engine's hash may take, in MB: lower on the phone,
 * where Android kills apps that use too much. */
expect val maxHashMb: Int

/** The engine options used until the user changes them: per platform,
 * lower on the phone for heat and battery. */
expect fun defaultEngineOptions(): io.github.cigizeta.aio64.settings.EngineOptions

/** Today's date on this machine (its time zone), as that day's UTC
 * midnight, the way date pickers count days. */
expect fun todayUtcMillis(): Long

/** The date of the moment [epochMillis] in this machine's time zone, as
 * "2026-11-24": how game dates are shown. */
expect fun localDate(epochMillis: Long): String

/** The local date of the moment [epochMillis], as that date's UTC midnight
 * (a date picker's day). */
expect fun localDayOf(epochMillis: Long): Long

/** The moment the date [utcDay] (a date picker's day, UTC midnight) begins
 * in this machine's time zone: the bound the games filter uses. */
expect fun localDayStart(utcDay: Long): Long

/** The date pickers' locale: English names, weeks starting on Monday
 * whatever the machine's region. */
expect fun pickerLocale(): androidx.compose.material3.CalendarLocale

/** The app's version ("3.1.4"), from the build. */
expect val appVersion: String

/** Puts [text] on the system clipboard. */
expect fun copyToClipboard(text: String)

/** Whether a text is handed to other apps through a Share menu (Android),
 * rather than copied (the desktop). */
expect val sharesText: Boolean

/** An installed app that takes a text; [id] is the system's name for it. */
class ShareApp(val id: String, val name: String, val icon: androidx.compose.ui.graphics.ImageBitmap)

/** The AI apps installed here that take a text, by name. */
expect fun aiApps(): List<ShareApp>

/** Hands [text] to [app], or to the one the user picks in the system's Share
 * menu when null; only where [sharesText]. */
expect fun shareText(text: String, app: ShareApp?)

/** A vertical scroll bar for [state] (desktop only in Compose). */
@androidx.compose.runtime.Composable
expect fun VerticalScrollbarFor(state: androidx.compose.foundation.ScrollState, modifier: androidx.compose.ui.Modifier)

/** A vertical scroll bar for a lazy list. */
@androidx.compose.runtime.Composable
expect fun VerticalScrollbarFor(
    state: androidx.compose.foundation.lazy.LazyListState,
    modifier: androidx.compose.ui.Modifier,
)
