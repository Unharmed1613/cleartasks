package eu.cleartasks.app.backup

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import eu.cleartasks.app.App
import eu.cleartasks.app.reminders.Notifier
import java.time.Duration
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val JOB_ID = 1
private const val RETRY_MILLIS = 10 * 60_000L

/** Backs up when Android says so, also when the app has long been closed. */
class BackupJob : JobService() {
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        // Android is making its own backup in this process, where the app does not run.
        val app = application as? App ?: return false.also { jobFinished(params, true) }
        work = app.scope.launch {
            var retry = true
            try {
                retry = app.backups.save() == SaveResult.RETRY
            } finally {
                // Without effect once Android has stopped the job itself.
                jobFinished(params, retry)
            }
        }
        return true
    }

    /** True: Android tries again later. A change that takes the place of this job brings its own. */
    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return true
    }
}

class SystemBackups(private val context: Context, private val notifier: Notifier) : BackupSystem {
    private val jobs = context.getSystemService(JobScheduler::class.java)

    override fun schedule(wait: Duration, atLatest: Duration?, needsNetwork: Boolean) {
        val job = JobInfo.Builder(JOB_ID, ComponentName(context, BackupJob::class.java))
            .setRequiredNetworkType(if (needsNetwork) JobInfo.NETWORK_TYPE_ANY else JobInfo.NETWORK_TYPE_NONE)
            .setMinimumLatency(wait.toMillis())
            .setBackoffCriteria(RETRY_MILLIS, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
            .setPersisted(true)
        if (atLatest != null) job.setOverrideDeadline(atLatest.toMillis())
        jobs.schedule(job.build())
    }

    override val isScheduled: Boolean get() = jobs.getPendingJob(JOB_ID) != null

    override fun cancelScheduled() = jobs.cancel(JOB_ID)

    override fun warn(): Boolean = notifier.showBackupLate()

    override fun cancelWarning() = notifier.cancelBackupLate()
}
