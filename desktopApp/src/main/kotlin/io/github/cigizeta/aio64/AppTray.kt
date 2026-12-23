package io.github.cigizeta.aio64

import java.awt.Image
import java.awt.MenuItem
import java.awt.PopupMenu
import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent

/**
 * Aio64's icon in the Windows tray, as Google Drive's (developer, 2026-12-23): a left click opens
 * the window ([onOpen]), a right click shows one item, Quit ([onQuit]); the tooltip says how many
 * games wait for a review. AWT's own tray icon, not Compose's `Tray`, whose action on Windows
 * comes only with a double click. Calls arrive on AWT's event thread, Compose desktop's UI thread.
 */
class AppTray private constructor(private val icon: TrayIcon) {
    /** The tooltip for [waiting] games in the review queue. */
    fun waiting(waiting: Int) {
        icon.toolTip = when (waiting) {
            0 -> Channel.name
            1 -> "${Channel.name}: 1 game to review"
            else -> "${Channel.name}: $waiting games to review"
        }
    }

    fun remove() = SystemTray.getSystemTray().remove(icon)

    companion object {
        /** The icon, added to the tray; null where there is no tray (closing the window then
         * quits, as before). */
        fun add(image: Image, onOpen: () -> Unit, onQuit: () -> Unit): AppTray? {
            if (!SystemTray.isSupported()) return null
            val tray = SystemTray.getSystemTray()
            val size = tray.trayIconSize
            val menu = PopupMenu().apply {
                add(MenuItem("Quit ${Channel.name}").apply { addActionListener { onQuit() } })
            }
            val icon = TrayIcon(image.getScaledInstance(size.width, size.height, Image.SCALE_SMOOTH), Channel.name, menu)
            icon.addMouseListener(object : MouseAdapter() {
                override fun mouseClicked(e: MouseEvent) {
                    if (e.button == MouseEvent.BUTTON1) onOpen()
                }
            })
            return runCatching { tray.add(icon) }.map { AppTray(icon) }.getOrNull()
        }
    }
}
