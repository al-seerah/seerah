package app.seerah.update

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.text.NumberFormat
import java.util.Locale

internal const val UPDATE_NOTIFICATION_ID = 41008
private const val CHANNEL_ID = "seerah_package_updates"

internal class UpdateNotifications(private val context: Context) {
    private val notifications = requireNotNull(context.getSystemService(NotificationManager::class.java))

    fun create(token: TransferToken, percent: Int? = null): Notification {
        notifications.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.update_download_channel),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        val address = Uri.Builder().scheme("seerah-update").authority("cancel")
            .appendPath(token.channel.wireName).appendPath(token.id).appendPath(token.attempt).build()
        val cancel = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, UpdateCancelReceiver::class.java).setData(address),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(context.getString(R.string.update_download_title))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(
                Notification.Action.Builder(null, context.getText(R.string.update_download_cancel), cancel).build(),
            )
            .setProgress(100, percent ?: 0, percent == null)
        if (percent != null) {
            val format = NumberFormat.getIntegerInstance(Locale.forLanguageTag("ar-EG-u-nu-arab"))
            builder.setContentText(context.getString(R.string.update_download_progress, format.format(percent)))
        }
        return builder.build()
    }

    @android.annotation.SuppressLint("MissingPermission")
    fun progress(token: TransferToken, percent: Int) {
        // The system still tracks UIDT jobs if an Android 13+ user denies notifications.
        try {
            notifications.notify(UPDATE_NOTIFICATION_ID, create(token, percent))
        } catch (_: SecurityException) {
            // Optional updates to the already registered job notification.
        }
    }
}

internal fun TransferState.percent(): Int? = (this as? TransferState.Running)?.let {
    ((it.transferredBytes * 100L) / it.totalBytes).toInt().coerceIn(0, 100)
}
