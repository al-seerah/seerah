package app.seerah.update

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.PersistableBundle
import androidx.annotation.RequiresApi
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.io.IOException
import java.util.concurrent.ExecutionException

private const val JOB_ID = 41008
private const val WORK_NAME = "seerah-package-update"
internal const val CHANNEL_EXTRA = "channel"
internal const val PLAN_EXTRA = "plan"
internal const val ATTEMPT_EXTRA = "attempt"

internal class UpdateDownloadScheduler(private val context: Context) : TransferScheduler {
    private val jobs = requireNotNull(context.getSystemService(JobScheduler::class.java))
    private val workers get() = WorkManager.getInstance(context)

    override suspend fun pending(token: TransferToken): Boolean {
        if (Build.VERSION.SDK_INT >= 34 && jobs.getPendingJob(JOB_ID)?.extras?.transferToken() == token) return true
        // Also recognize scheduled legacy work after an OS update.
        return workManagerCall { workers.getWorkInfosByTag(token.attempt).get().any { !it.state.isFinished } }
    }

    override suspend fun schedule(token: TransferToken, bytes: Long): Boolean = try {
        if (Build.VERSION.SDK_INT >= 34) scheduleJob(token, bytes) else scheduleWorker(token)
    } catch (_: SecurityException) {
        false
    } catch (_: IllegalStateException) {
        false
    } catch (_: IOException) {
        false
    }

    @RequiresApi(34)
    private fun scheduleJob(token: TransferToken, bytes: Long): Boolean {
        val network = NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build()
        val extras = PersistableBundle().apply {
            putString(CHANNEL_EXTRA, token.channel.wireName)
            putString(PLAN_EXTRA, token.id)
            putString(ATTEMPT_EXTRA, token.attempt)
        }
        val job = JobInfo.Builder(JOB_ID, ComponentName(context, UpdateDownloadJobService::class.java))
            .setUserInitiated(true)
            .setRequiredNetwork(network)
            .setEstimatedNetworkBytes(bytes, 0)
            .setExtras(extras)
            .build()
        return jobs.schedule(job) == JobScheduler.RESULT_SUCCESS
    }

    private suspend fun scheduleWorker(token: TransferToken): Boolean = workManagerCall {
        val data = Data.Builder()
            .putString(CHANNEL_EXTRA, token.channel.wireName)
            .putString(PLAN_EXTRA, token.id)
            .putString(ATTEMPT_EXTRA, token.attempt)
            .build()
        val work = OneTimeWorkRequestBuilder<UpdateDownloadWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInputData(data)
            .addTag(token.attempt)
            .build()
        workers.enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, work).result.get()
        pending(token)
    }

    override suspend fun cancel(token: TransferToken) {
        if (Build.VERSION.SDK_INT >= 34 && jobs.getPendingJob(JOB_ID)?.extras?.transferToken() == token) {
            jobs.cancel(JOB_ID)
        }
        workManagerCall { workers.cancelAllWorkByTag(token.attempt).result.get() }
    }

    private suspend fun <T> workManagerCall(block: suspend () -> T): T = try {
        block()
    } catch (failed: ExecutionException) {
        throw IOException("WorkManager could not access the update job.", failed)
    } catch (failed: IllegalStateException) {
        throw IOException("WorkManager is unavailable for the update job.", failed)
    }
}

internal fun transferToken(channel: String?, id: String?, attempt: String?): TransferToken? {
    val matchingChannel = UpdateChannel.entries.firstOrNull { it.wireName == channel } ?: return null
    if (id == null || attempt == null || !TRANSFER_ID.matches(id) || !TRANSFER_ID.matches(attempt)) return null
    return TransferToken(matchingChannel, id, attempt)
}

internal fun PersistableBundle.transferToken(): TransferToken? =
    transferToken(getString(CHANNEL_EXTRA), getString(PLAN_EXTRA), getString(ATTEMPT_EXTRA))
