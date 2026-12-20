package com.example.notifications

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.example.data.local.SegahPreferences
import com.example.data.model.ApiOutcome
import com.example.data.network.SegahApiClient
import com.example.data.repository.SegahRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class SegahPollJobService : JobService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null
    @Volatile
    private var stopped = false

    override fun onStartJob(params: JobParameters?): Boolean {
        val appContext = applicationContext
        val prefs = SegahPreferences(appContext)
        if (!prefs.notificationsEnabled || prefs.serverBaseUrl.isBlank()) {
            SegahNotificationScheduler.cancel(appContext)
            jobFinished(params, false)
            return false
        }

        stopped = false
        val jobId = params?.jobId ?: -1
        activeJob?.cancel()
        activeJob = serviceScope.launch {
            try {
                val apiClient = SegahApiClient(appContext, prefs)
                val repo = SegahRepository(apiClient, prefs)
                val lastVersion = prefs.lastSnapshotVersion
                val result = if (lastVersion > 0L) {
                    repo.poll(lastVersion)
                } else {
                    when (val stateRes = repo.fetchState()) {
                        is ApiOutcome.Success -> ApiOutcome.Success(stateRes.data)
                        is ApiOutcome.Failure -> stateRes
                    }
                }

                if (result is ApiOutcome.Success) {
                    val snap = result.data
                    if (snap != null) {
                        prefs.lastSnapshotVersion = snap.version
                        SegahNotificationHelper.dispatchNewNotifications(
                            context = appContext,
                            preferences = prefs,
                            notifications = snap.notifications,
                            myMemberId = snap.user.memberId,
                            postSystemNotification = true
                        )
                    }
                }
            } finally {
                if (!stopped && prefs.notificationsEnabled && prefs.serverBaseUrl.isNotBlank()) {
                    SegahNotificationScheduler.scheduleNextFiveMinuteCheck(
                        context = appContext,
                        currentJobId = jobId
                    )
                    SegahNotificationScheduler.ensurePeriodicSafetyNet(appContext)
                }
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        stopped = true
        activeJob?.cancel()
        return true
    }

    override fun onDestroy() {
        stopped = true
        serviceScope.cancel()
        super.onDestroy()
    }
}

object SegahNotificationScheduler {
    private const val PERIODIC_JOB_ID = 4107
    private const val QUICK_JOB_ID = 4108
    private const val FIVE_MIN_JOB_A = 4109
    private const val FIVE_MIN_JOB_B = 4110

    private const val PERIODIC_SAFETY_MS = 15L * 60L * 1000L // Android minimum for setPeriodic
    private const val FIVE_MIN_DELAY_MS = 5L * 60L * 1000L
    private const val FIVE_MIN_DEADLINE_MS = 7L * 60L * 1000L
    private const val QUICK_DELAY_MS = 60L * 1000L // Silent follow-up check ~1 min after leaving app

    fun schedule(context: Context) {
        val prefs = SegahPreferences(context)
        if (!prefs.notificationsEnabled || prefs.serverBaseUrl.isBlank()) {
            cancel(context)
            return
        }
        ensurePeriodicSafetyNet(context)
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
            ?: return
        val hasFiveMinJob = scheduler.allPendingJobs.any {
            it.id == FIVE_MIN_JOB_A || it.id == FIVE_MIN_JOB_B
        }
        if (!hasFiveMinJob) {
            scheduleOneShot(
                scheduler = scheduler,
                context = context,
                jobId = FIVE_MIN_JOB_A,
                minLatencyMs = FIVE_MIN_DELAY_MS,
                overrideDeadlineMs = FIVE_MIN_DEADLINE_MS
            )
        }
    }

    internal fun ensurePeriodicSafetyNet(context: Context) {
        val prefs = SegahPreferences(context)
        if (!prefs.notificationsEnabled || prefs.serverBaseUrl.isBlank()) return
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
            ?: return
        val existing = scheduler.allPendingJobs.any { it.id == PERIODIC_JOB_ID }
        if (existing) return

        val component = ComponentName(context, SegahPollJobService::class.java)
        val info = JobInfo.Builder(PERIODIC_JOB_ID, component)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(PERIODIC_SAFETY_MS)
            .setPersisted(true)
            .build()
        runCatching { scheduler.schedule(info) }
    }

    internal fun scheduleNextFiveMinuteCheck(context: Context, currentJobId: Int) {
        val prefs = SegahPreferences(context)
        if (!prefs.notificationsEnabled || prefs.serverBaseUrl.isBlank()) return
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
            ?: return

        // Alternate IDs so scheduling the next run never cancels the job currently finishing.
        val nextId = if (currentJobId == FIVE_MIN_JOB_A) FIVE_MIN_JOB_B else FIVE_MIN_JOB_A
        if (currentJobId == PERIODIC_JOB_ID) {
            val alreadyQueued = scheduler.allPendingJobs.any {
                it.id == FIVE_MIN_JOB_A || it.id == FIVE_MIN_JOB_B
            }
            if (alreadyQueued) return
        }
        scheduleOneShot(
            scheduler = scheduler,
            context = context,
            jobId = nextId,
            minLatencyMs = FIVE_MIN_DELAY_MS,
            overrideDeadlineMs = FIVE_MIN_DEADLINE_MS
        )
    }

    fun scheduleQuickCheck(context: Context) {
        val prefs = SegahPreferences(context)
        if (!prefs.notificationsEnabled || prefs.serverBaseUrl.isBlank()) return
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
            ?: return
        scheduleOneShot(
            scheduler = scheduler,
            context = context,
            jobId = QUICK_JOB_ID,
            minLatencyMs = QUICK_DELAY_MS,
            overrideDeadlineMs = QUICK_DELAY_MS * 2
        )
    }

    private fun scheduleOneShot(
        scheduler: JobScheduler,
        context: Context,
        jobId: Int,
        minLatencyMs: Long,
        overrideDeadlineMs: Long
    ) {
        val component = ComponentName(context, SegahPollJobService::class.java)
        val info = JobInfo.Builder(jobId, component)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setMinimumLatency(minLatencyMs)
            .setOverrideDeadline(overrideDeadlineMs)
            .build()
        runCatching { scheduler.schedule(info) }
    }

    fun cancel(context: Context) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
            ?: return
        runCatching {
            scheduler.cancel(PERIODIC_JOB_ID)
            scheduler.cancel(QUICK_JOB_ID)
            scheduler.cancel(FIVE_MIN_JOB_A)
            scheduler.cancel(FIVE_MIN_JOB_B)
        }
    }
}
