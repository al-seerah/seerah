package app.seerah.update

import android.app.job.JobParameters
import android.app.job.JobService
import androidx.annotation.RequiresApi
import app.seerah.update.di.updateTransferPlatform
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

/** Android 14+ user-initiated transfer entry point. */
@RequiresApi(34)
class UpdateDownloadJobService : JobService() {
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val running = RunningUpdateJobs()

    override fun onStartJob(params: JobParameters): Boolean {
        val token = params.extras.transferToken() ?: return false
        val notifications = UpdateNotifications(this)
        setNotification(params, UPDATE_NOTIFICATION_ID, notifications.create(token), JOB_END_NOTIFICATION_POLICY_REMOVE)
        val task = mainScope.launch(start = CoroutineStart.LAZY) {
            try {
                val platform = updateTransferPlatform(applicationContext)
                val network = params.network
                if (network == null) {
                    platform.transfers.interrupt(token, TransferFailure.NETWORK)
                } else {
                    val progress = launch {
                        platform.state.mapNotNull { it.transfer.percent() }.distinctUntilChanged().collect { percent ->
                            if (platform.transfers.mayRetry(token)) notifications.progress(token, percent)
                        }
                    }
                    try {
                        platform.run(token, network)
                    } finally {
                        progress.cancel()
                    }
                }
            } catch (_: IOException) {
                // Persisted authorization still fences any later callback.
            } finally {
                if (running.removeIfOwner(token, coroutineContext.job)) {
                    jobFinished(params, false)
                }
            }
        }
        running.start(token, task)
        task.start()
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        val token = params.extras.transferToken() ?: return false
        running.stop(token)
        val transfers = updateTransferPlatform(applicationContext).transfers
        val retry = params.stopReason == JobParameters.STOP_REASON_CONSTRAINT_CONNECTIVITY && transfers.mayRetry(token)
        if (!retry) transfers.stopped(token, TransferFailure.INTERRUPTED)
        return retry
    }

    override fun onDestroy() {
        running.clear()
        mainScope.cancel()
        super.onDestroy()
    }
}

/** Tracks callbacks on the service's main thread using the attempt token carried across Binder. */
internal class RunningUpdateJobs {
    private val jobs = mutableMapOf<TransferToken, Job>()

    fun start(token: TransferToken, job: Job) {
        jobs.put(token, job)?.cancel()
    }

    fun stop(token: TransferToken) {
        jobs.remove(token)?.cancel()
    }

    fun removeIfOwner(token: TransferToken, job: Job): Boolean {
        if (jobs[token] !== job) return false
        jobs.remove(token)
        return true
    }

    fun clear() = jobs.clear()
}
