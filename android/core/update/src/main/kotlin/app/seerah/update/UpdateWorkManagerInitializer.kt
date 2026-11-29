package app.seerah.update

import android.content.Context
import androidx.startup.Initializer
import androidx.work.Configuration
import androidx.work.WorkManager

private const val WORK_JOB_ID_MIN = 42000
private const val WORK_JOB_ID_MAX = 43999

/** Initializes WorkManager at process startup using IDs separate from the native update job. */
class UpdateWorkManagerInitializer : Initializer<WorkManager> {
    override fun create(context: Context): WorkManager {
        val config = Configuration.Builder().setJobSchedulerJobIdRange(WORK_JOB_ID_MIN, WORK_JOB_ID_MAX).build()
        WorkManager.initialize(context, config)
        return WorkManager.getInstance(context)
    }

    override fun dependencies(): List<Class<out Initializer<*>>> = emptyList()
}
