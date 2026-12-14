package me.strlnkv.mafia.app.updates

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.edit
import androidx.core.net.toUri
import io.github.rstrlnkv.updater.AndroidApkCache
import io.github.rstrlnkv.updater.Stage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.strlnkv.mafia.app.R

internal sealed interface UpdateResult {
    data class Available(val release: Release) : UpdateResult
    data object Current : UpdateResult
    data object Failed : UpdateResult
}

private const val DAILY_JOB = 4201
private const val NOTICES = "app_updates"
private const val NOTICE_ID = 4201

internal fun canNotify(context: Context): Boolean =
    (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
        context.getSystemService(NotificationManager::class.java).run {
            areNotificationsEnabled() && getNotificationChannel(NOTICES)?.importance != NotificationManager.IMPORTANCE_NONE
        }

internal fun releaseIntent(release: Release): Intent =
    Intent(Intent.ACTION_VIEW, release.url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)

/** This store is separate from the host's game settings, archive and backup. */
internal class UpdateSettings(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("app_updates", Context.MODE_PRIVATE)

    var channel: Channel
        get() = Channel.stored(prefs.getString("channel", null), installedChannel)
        set(value) {
            prefs.edit { putString("channel", value.name) }
            AndroidApkCache.invalidate(app)
            cancelNotice()
            schedule()
        }
    var daily: Boolean
        get() = prefs.getBoolean("daily", true)
        set(value) {
            prefs.edit { putBoolean("daily", value) }
            if (!value) AndroidApkCache.invalidate(app)
            if (!value) cancelNotice()
            schedule()
        }
    var notifications: Boolean
        get() = prefs.getBoolean("notify", true)
        set(value) {
            prefs.edit { putBoolean("notify", value) }
            if (!value) cancelNotice()
        }

    val checked: Long get() = prefs.getLong("checked", 0L)

    fun schedule() {
        // Freeze the initial subscription once. Installing a more stable build
        // does not change the feed the owner originally chose.
        if (!prefs.contains("channel")) prefs.edit { putString("channel", installedChannel.name) }
        try {
            syncJob(app.getSystemService(JobScheduler::class.java))
        } catch (_: RuntimeException) {
            // A disabled system service must not prevent an offline game. Retry on next launch.
        }
    }

    private fun syncJob(jobs: JobScheduler) {
        if (!daily) {
            jobs.cancel(DAILY_JOB)
            jobs.cancel(AndroidApkCache.RESUME_JOB)
        } else {
            val interval = channel.feed().intervalMillis()
            if (jobs.getPendingJob(DAILY_JOB)?.intervalMillis == interval) return
            jobs.schedule(
                JobInfo.Builder(DAILY_JOB, ComponentName(app, UpdateJobService::class.java))
                    .setPeriodic(interval)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true)
                    .build(),
            )
        }
    }

    suspend fun check(): UpdateResult = withContext(Dispatchers.IO) {
        try {
            val started = AndroidApkCache.preferences
            val selected = channel
            val offer = githubUpdate(app, installedChannel, selected, started)
            if (selected != channel) return@withContext UpdateResult.Failed
            prefs.edit { putLong("checked", System.currentTimeMillis()) }
            if (offer == null) UpdateResult.Current else UpdateResult.Available(offer)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            UpdateResult.Failed
        }
    }

    private fun cancelNotice() = app.getSystemService(NotificationManager::class.java).cancel(NOTICE_ID)

    fun announce(release: Release) {
        if (!daily || !notifications || !canNotify(app) || !channel.sees(release.tag.channel)) return
        if (prefs.getString("notified", null) == release.name) return
        val manager = app.getSystemService(NotificationManager::class.java)
        val label = app.getString(R.string.settings_updates_heading)
        manager.createNotificationChannel(NotificationChannel(NOTICES, label, NotificationManager.IMPORTANCE_DEFAULT))
        if (!canNotify(app)) return
        val open = PendingIntent.getActivity(app, 0, releaseIntent(release),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notice = Notification.Builder(app, NOTICES)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(app.getString(R.string.settings_updates_available, release.tag.display))
            .setContentText(app.getString(R.string.settings_updates_open))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(NOTICE_ID, notice)
            prefs.edit { putString("notified", release.name) }
        } catch (_: SecurityException) {
            // Permission may have been withdrawn after the check. Retry next time.
        }
    }
}

/** Android chooses the execution time within the selected feed interval. */
class UpdateJobService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val running = mutableMapOf<Int, Job>()

    override fun onStartJob(params: JobParameters): Boolean {
        val settings = UpdateSettings(this)
        val resume = params.jobId == AndroidApkCache.RESUME_JOB
        if (!settings.daily || (resume && !AndroidApkCache.automatic(this))) return false
        running[params.jobId] = scope.launch {
            val started = AndroidApkCache.preferences
            val result = settings.check()
            if (result is UpdateResult.Available) {
                settings.announce(result.release)
                val apk = result.release.apk
                if (apk != null && settings.daily && AndroidApkCache.automatic(application)) {
                    AndroidApkCache.prefetch(application, apk, started)
                }
            }
            val paused = AndroidApkCache.state.value.stage == Stage.WAITING
            if (!resume && paused) AndroidApkCache.retry(application, UpdateJobService::class.java)
            running.remove(params.jobId)
            jobFinished(params, resume && (paused || result == UpdateResult.Failed))
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        val interrupted = AndroidApkCache.state.value.stage == Stage.COPYING
        running.remove(params.jobId)?.cancel()
        return UpdateSettings(this).daily && AndroidApkCache.automatic(this) &&
            (params.jobId == AndroidApkCache.RESUME_JOB || interrupted)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
