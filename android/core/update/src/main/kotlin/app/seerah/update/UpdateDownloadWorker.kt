package app.seerah.update

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import app.seerah.update.di.updateTransferPlatform
import java.io.IOException

/** Foreground transfer entry point for Android 8–13. */
class UpdateDownloadWorker(context: Context, workerParameters: WorkerParameters) :
    CoroutineWorker(context, workerParameters) {
    override suspend fun doWork(): Result {
        val token = transferToken(
            inputData.getString(CHANNEL_EXTRA),
            inputData.getString(PLAN_EXTRA),
            inputData.getString(ATTEMPT_EXTRA),
        ) ?: return Result.failure()
        val platform = updateTransferPlatform(applicationContext)
        return try {
            if (!platform.transfers.isAuthorized(token)) return Result.success()
            if (Build.VERSION.SDK_INT >= 34) {
                platform.transfers.interrupt(token, TransferFailure.INTERRUPTED)
                return Result.success()
            }
            val notifications = UpdateNotifications(applicationContext, token)
            val notification = notifications.initial
            val foreground = if (Build.VERSION.SDK_INT >= 29) {
                ForegroundInfo(UPDATE_NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            } else {
                ForegroundInfo(UPDATE_NOTIFICATION_ID, notification)
            }
            try {
                setForeground(foreground)
            } catch (_: IllegalStateException) {
                platform.transfers.interrupt(token, TransferFailure.SCHEDULER)
                return Result.failure()
            } catch (_: SecurityException) {
                platform.transfers.interrupt(token, TransferFailure.SCHEDULER)
                return Result.failure()
            }
            val network = if (Build.VERSION.SDK_INT >= 28) this.network else null
            platform.run(token, network, notifications)
            Result.success()
        } catch (_: IOException) {
            Result.failure()
        }
    }
}
