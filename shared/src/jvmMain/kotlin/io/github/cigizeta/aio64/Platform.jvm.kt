package io.github.cigizeta.aio64

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

actual val supportsDrag: Boolean = true

actual val portraitLayouts: Boolean = false

actual val softKeyboard: Boolean = false

actual val cpuCores: Int = Runtime.getRuntime().availableProcessors()

actual fun defaultEngineOptions(): io.github.cigizeta.aio64.settings.EngineOptions =
    io.github.cigizeta.aio64.settings.EngineOptions.desktopDefaults(cpuCores)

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

// British English: the week starts on Monday (Material's picker takes the
// first weekday from the locale).
actual fun pickerLocale(): androidx.compose.material3.CalendarLocale = java.util.Locale.UK

// Passed by the desktop app's build (jvmArgs); "dev" when run otherwise,
// e.g. from tests.
actual val appVersion: String = System.getProperty("aio64.version")?.takeIf { it.isNotBlank() } ?: "dev"

actual fun copyToClipboard(text: String) {
    // AWT's clipboard: Compose's own clipboard API needs a platform-specific
    // clip entry anyway, and this one is not deprecated.
    java.awt.Toolkit.getDefaultToolkit().systemClipboard
        .setContents(java.awt.datatransfer.StringSelection(text), null)
}

// The AI websites, as the tablet's apps (AiSites).
actual val sharesText: Boolean = true

actual fun aiApps(): List<ShareApp> = AiSites.all.map { ShareApp(it.id, it.name, AiSites.icon(it)) }

/** Copies the question, then opens the site, with the question in its
 * address when it fits (AiSites.address). */
actual fun shareText(text: String, app: ShareApp): Shared {
    val site = AiSites.all.firstOrNull { it.id == app.id } ?: return Shared.Gone
    copyToClipboard(text)
    val (address, shared) = AiSites.address(site, text)
    return try {
        java.awt.Desktop.getDesktop().browse(java.net.URI(address))
        shared
    } catch (e: Exception) {
        // No browser: the question is copied all the same.
        Shared.Gone
    }
}

actual val hasScrollbars: Boolean = true

@Composable
actual fun VerticalScrollbarFor(state: ScrollState,modifier: Modifier) {
    VerticalScrollbar(rememberScrollbarAdapter(state), modifier)
}

@Composable
actual fun VerticalScrollbarFor(state: LazyListState, modifier: Modifier) {
    VerticalScrollbar(rememberScrollbarAdapter(state), modifier)
}
