// CoreModules / Updater Android 0.4.0
package io.github.rstrlnkv.updater

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.content.edit
import java.io.File
import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

internal enum class Stage { IDLE, WAITING, COPYING, READY, SAVED, FAILED, CHECK_DOWNLOADS }

internal data class Delivery(val stage: Stage = Stage.IDLE, val apk: VerifiedApk? = null, val bytes: Long = 0)

/** One writer across foreground and scheduled checks. No installer or permission requests. */
internal object AndroidApkCache {
    const val RESUME_JOB = 4202
    private val lock = Mutex()
    private val mutable = MutableStateFlow(Delivery())
    val state = mutable.asStateFlow()
    @Volatile private var generation = 0
    @Volatile var preferences = 0L
        private set
    private val latest get() = mutable.value.apk

    /** Called under the discovery lock, including withdrawal and no-update results. */
    @Synchronized fun observed(apk: VerifiedApk?, started: Long) {
        if (started != preferences) throw IOException("Update preferences changed")
        if (latest != apk) {
            generation++
            val stage = if (mutable.value.stage == Stage.COPYING) Stage.FAILED else Stage.IDLE
            mutable.value = Delivery(stage, apk)
        }
    }
    private class Deferred : IOException()
    private class UnconfirmedCleanup(val failure: Exception) : IOException(failure)

    private fun prefs(context: Context) = context.getSharedPreferences("verified_update_history", Context.MODE_PRIVATE)

    fun automatic(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && prefs(context).getBoolean("download", false)

    @Synchronized fun enable(context: Context, enabled: Boolean) {
        prefs(context).edit { putBoolean("download", enabled); remove("cancelled") }
        invalidate(context)
    }

    /** Cancel only this decision. A new release or explicit tap remains eligible. */
    @Synchronized fun invalidate(context: Context, cancel: Boolean = false) {
        if (cancel) mutable.value.apk?.let { prefs(context).edit { putString("cancelled", it.decision) } }
        preferences++
        generation++
        mutable.value = Delivery(apk = latest)
        runCatching { context.getSystemService(JobScheduler::class.java).cancel(RESUME_JOB) }
    }

    /** The normal periodic check can still run on any network. Only a deferred APK needs this job. */
    @Synchronized fun retry(context: Context, service: Class<out JobService>) {
        if (mutable.value.stage != Stage.WAITING || !automatic(context)) return
        runCatching {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            if (scheduler.getPendingJob(RESUME_JOB) == null) {
                scheduler.schedule(JobInfo.Builder(RESUME_JOB, ComponentName(context, service))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED).build())
            }
        }
    }

    /** Capture the settings revision before checking, never after returning from the feed. */
    suspend fun prefetch(context: Context, apk: VerifiedApk, started: Long) =
        transfer(context, apk, started, null)

    suspend fun save(context: Context, apk: VerifiedApk, refresh: suspend () -> VerifiedApk?) =
        transfer(context, apk, preferences, refresh)

    private suspend fun transfer(
        context: Context, apk: VerifiedApk, started: Long,
        refresh: (suspend () -> VerifiedApk?)?,
    ) = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || started != preferences || !lock.tryLock()) return@withContext
        val manual = refresh != null
        val ticket = generation
        val scope = currentCoroutineContext()
        fun show(stage: Stage, count: Long = 0) = synchronized(this@AndroidApkCache) {
            if (generation == ticket && started == preferences && latest == apk) mutable.value = Delivery(stage, apk, count)
        }
        fun checkCurrent() {
            scope.ensureActive()
            if (started != preferences || generation != ticket || !apk.current(latest, System.currentTimeMillis() / 1000) ||
                (!manual && !automatic(context))) throw IOException("Update is no longer current")
        }
        try {
            if (!manual && (!automatic(context) || prefs(context).getString("cancelled", null) == apk.decision)) return@withContext
            checkCurrent()
            show(Stage.COPYING)
            if (refresh != null && refresh() != apk) throw IOException("Update changed")
            checkCurrent()
            val dir = File(context.cacheDir, "verified-apk")
            if (!dir.isDirectory && !dir.mkdirs()) throw IOException("APK cache unavailable")
            val file = File(dir, apk.hash + ".apk")
            dir.listFiles()?.filter { it != file }?.forEach { it.delete() }
            if (!file.verified(apk.hash, ::checkCurrent)) {
                download(context, apk, file, manual, ::checkCurrent) { show(Stage.COPYING, it) }
            }
            checkCurrent()
            verifyPackage(context, file, apk)
            checkCurrent()
            if (refresh != null) {
                if (refresh() != apk) throw IOException("Update changed")
                checkCurrent()
                export(context, file, apk, ::checkCurrent)
                show(Stage.SAVED)
            } else {
                show(Stage.READY)
            }
        } catch (e: UnconfirmedCleanup) {
            // The refresh that interrupted this export may have replaced the offer.
            // Report the uncertain file without bringing the old offer back.
            synchronized(this@AndroidApkCache) {
                mutable.value = Delivery(Stage.CHECK_DOWNLOADS, latest)
            }
            if (e.failure is CancellationException) throw e.failure
        } catch (_: Deferred) {
            show(Stage.WAITING)
        } catch (e: CancellationException) {
            show(Stage.IDLE)
            throw e
        } catch (_: Exception) {
            show(Stage.FAILED)
        } finally {
            lock.unlock()
        }
    }

    /** Bind the socket to the inspected network and recheck OS policy while reading. */
    private fun download(
        context: Context, apk: VerifiedApk, file: File, manual: Boolean, current: () -> Unit, progress: (Long) -> Unit,
    ) {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val network = manager.activeNetwork ?: if (manual) throw IOException("Offline") else throw Deferred()
        fun guard() {
            current()
            if (network != manager.activeNetwork) {
                if (manual) throw IOException("Network changed") else throw Deferred()
            }
            if (!manual) {
                val caps = manager.getNetworkCapabilities(network)
                if (caps == null || !canPrefetch(
                        validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
                        generalUse = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED),
                        unmetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
                        metered = manager.isActiveNetworkMetered,
                    )) throw Deferred()
            }
        }
        var url = apk.url
        val prefix = file.length().takeIf { it in 1 until PACKAGE_LIMIT } ?: 0L
        repeat(3) {
            guard()
            val connection = network.openConnection(URL(url)) as HttpsURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.useCaches = false
                connection.connectTimeout = 10_000
                connection.readTimeout = 10_000
                connection.setRequestProperty("Accept-Encoding", "identity")
                if (prefix > 0) connection.setRequestProperty("Range", "bytes=$prefix-")
                val status = connection.responseCode
                guard()
                if (status in setOf(301, 302, 303, 307, 308)) {
                    url = connection.getHeaderField("Location")?.takeIf(::assetRedirect)
                        ?: throw IOException("Unexpected asset host")
                    return@repeat
                }
                if (status == 416) file.delete()
                val start = responseOffset(status, connection.getHeaderField("Content-Range"), connection.contentLengthLong, prefix)
                connection.inputStream.use { receiveApk(file, it, start, apk.hash, ::guard, progress) }
                return
            } catch (failure: IOException) {
                guard() // A lost network can interrupt a read before the next chunk check.
                throw failure
            } finally {
                connection.disconnect()
            }
        }
        throw IOException("Too many redirects")
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun verifyPackage(context: Context, file: File, apk: VerifiedApk) {
        val manager = context.packageManager
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val installed = manager.getPackageInfo(context.packageName, flags)
        val archive = manager.getPackageArchiveInfo(file.path, flags) ?: throw IOException("Invalid APK")
        val key = installed.signingInfo?.apkContentsSigners?.singleOrNull() ?: throw IOException("Missing signer")
        if (archive.packageName != installed.packageName || archive.versionName != apk.version ||
            archive.longVersionCode != apk.code || installed.longVersionCode >= apk.code ||
            archive.signingInfo?.apkContentsSigners?.singleOrNull() != key) throw IOException("Unexpected APK identity")
    }

    /** Publish only after explicit consent, with an atomic pending -> visible transition. */
    @RequiresApi(Build.VERSION_CODES.Q)
    private fun export(context: Context, file: File, apk: VerifiedApk, guard: () -> Unit) {
        val store = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, apk.filename)
            put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = store.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: throw IOException("No Downloads folder")
        var publicationStarted = false
        try {
            val output = store.openOutputStream(uri) ?: throw IOException("Cannot save APK")
            output.use { exportApk(file, it, apk.hash, guard) }
            guard()
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            publicationStarted = true
            if (store.update(uri, values, null, null) != 1) throw IOException("Cannot publish APK")
            guard()
        } catch (e: Exception) {
            // The provider may have made this row visible before returning an error.
            // Only compensate the URI created by this invocation.
            val safe = discardExport(
                publicationStarted,
                hide = {
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 1)
                    store.update(uri, values, null, null)
                },
                remove = { store.delete(uri, null, null) },
            )
            if (!safe) throw UnconfirmedCleanup(e)
            throw e
        }
    }
}
