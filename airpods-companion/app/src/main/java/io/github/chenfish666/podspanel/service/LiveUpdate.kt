package io.github.chenfish666.podspanel.service

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat

/**
 * Android 16's Live Updates: an ongoing notification the system may promote to a small chip in
 * the status bar, with a few characters of text. The closest thing to an island that stock
 * Android offers, used on phones without Xiaomi's island.
 *
 * Whether the chip appears is the system's call; phones that do not support it show the
 * notification as an ordinary one.
 */
object LiveUpdate {

    fun supported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA

    fun state(context: Context): String = when {
        !supported() -> "需要 Android 16"
        context.getSystemService(NotificationManager::class.java)?.canPostPromotedNotifications() == true -> "可用"
        else -> "系統未允許"
    }

    /** Asks for the notification being built to be shown as a Live Update with [chip] in the status bar. */
    fun request(builder: NotificationCompat.Builder, chip: String): NotificationCompat.Builder =
        builder.setRequestPromotedOngoing(true).setShortCriticalText(chip)
}
