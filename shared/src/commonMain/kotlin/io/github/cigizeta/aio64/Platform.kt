package io.github.cigizeta.aio64

/** Drag-and-drop move input: on desktop only; the phone is tap only. */
expect val supportsDrag: Boolean

/** Whether a window taller than wide gets the portrait layout: on Android
 * only. Every other window gets the landscape layout: the desktop is the
 * tablet held sideways (developer, 2026-12-22). */
expect val portraitLayouts: Boolean

/** Whether typing goes through an on-screen keyboard (Android), which the
 * screens make room for and whose closing ends the typing; the desktop's
 * keyboard is always there. */
expect val softKeyboard: Boolean

/** The CPU cores available, the upper bound of the engine's threads. */
expect val cpuCores: Int

/** The engine options used until the user changes them: per platform,
 * lower on the phone for heat and battery. */
expect fun defaultEngineOptions(): io.github.cigizeta.aio64.settings.EngineOptions

/** Today's date on this machine (its time zone), as that day's UTC
 * midnight, the way date pickers count days. */
expect fun todayUtcMillis(): Long

/** The date of the moment [epochMillis] in this machine's time zone, as
 * "2026-11-24": how game dates are shown. */
expect fun localDate(epochMillis: Long): String

/** The moment [epochMillis] in this machine's time zone, as
 * "2026-12-23 15:42:07", the zone left unsaid (developer). */
expect fun localDateTime(epochMillis: Long): String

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

/** Plays the sound of a move and returns at once; silent when the machine cannot play it,
 * and on a phone set to silent or vibrate. */
expect fun playMoveSound()

/** Whether a text can be handed to an AI app (Android) or website (the
 * desktop), rather than only copied. True on both since the desktop
 * became the tablet (developer, 2026-12-22). */
expect val sharesText: Boolean

/** An app, or on the desktop a website, that takes a text; [id] is the
 * system's name for it (the site's key on the desktop). */
class ShareApp(val id: String, val name: String, val icon: androidx.compose.ui.graphics.ImageBitmap)

/** The AI apps installed here that take a text, by name (Android); the
 * AI websites (the desktop). */
expect fun aiApps(): List<ShareApp>

/** Raised when an AI app's icon arrives after the list was read (the
 * desktop's favicons, downloaded in the background), so the list is read
 * again. */
val aiIconsArrived = androidx.compose.runtime.mutableIntStateOf(0)

/** How [shareText] went. */
enum class Shared {
    /** The app (or site) has the text. */
    Sent,

    /** The site is open, the text copied for the user to paste (the
     * desktop, when the text is too long for the site's address). */
    Pasted,

    /** The app is no longer there. */
    Gone,
}

/** Hands [text] to [app]: an app on Android, a website in the browser on
 * the desktop. Only where [sharesText]. */
expect fun shareText(text: String, app: ShareApp): Shared

/** Whether [VerticalScrollbarFor] draws anything, and needs its room. */
expect val hasScrollbars: Boolean

/** A vertical scroll bar for [state] (desktop only in Compose). */
@androidx.compose.runtime.Composable
expect fun VerticalScrollbarFor(state: androidx.compose.foundation.ScrollState, modifier: androidx.compose.ui.Modifier)

/** A vertical scroll bar for a lazy list. */
@androidx.compose.runtime.Composable
expect fun VerticalScrollbarFor(
    state: androidx.compose.foundation.lazy.LazyListState,
    modifier: androidx.compose.ui.Modifier,
)
