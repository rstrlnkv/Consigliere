// CoreModules / Updater Android 0.4.1
package io.github.rstrlnkv.updater

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.AtomicFile
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.io.FileNotFoundException
import java.security.cert.CertificateFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private val statusLock = Mutex()

/**
 * Isolated migration reader. Only a signed package carrying the per-build manifest marker can
 * participate. The marker is independent of the channel preference and the ordinary APK feed.
 * The caller must supply verified provenance and an independently authenticated monitor view.
 */
@Suppress("DEPRECATION")
internal suspend fun CandidateReceipt.installedStatus(
    context: Context, repository: String, buildId: String, update: MonitoredHistory?,
): CandidateDisplay? = withContext(Dispatchers.IO) {
    statusLock.withLock {
        val manager = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val info = manager.getPackageInfo(context.packageName, flags or PackageManager.GET_META_DATA)
        val app = info.applicationInfo ?: return@withLock null
        if (app.metaData?.getString("io.github.rstrlnkv.updater.status.v1") != "RC:$buildId" ||
            !app.splitSourceDirs.isNullOrEmpty() || info.packageName != context.packageName
        ) return@withLock null
        val signers = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners
        } else {
            info.signatures
        }
        val der = signers?.singleOrNull()?.toByteArray() ?: return@withLock null
        if (!matches(repository, info.packageName, info.versionName, PackageInfoCompat.getLongVersionCode(info),
                buildId, der, File(app.sourceDir))) return@withLock null
        val key = CertificateFactory.getInstance("X.509").generateCertificate(der.inputStream()).publicKey
        val file = AtomicFile(File(context.noBackupFilesDir, "candidate-$candidate"))
        status(
            key, update, System.currentTimeMillis() / 1000,
            read = {
                try {
                    file.readFully().toString(Charsets.US_ASCII)
                } catch (failure: FileNotFoundException) {
                    if (file.baseFile.exists()) throw failure
                    null
                }
            },
            write = { value ->
                val out = file.startWrite()
                try {
                    out.write(value.toByteArray(Charsets.US_ASCII))
                    file.finishWrite(out)
                } catch (failure: Exception) {
                    file.failWrite(out)
                    throw failure
                }
            },
        )
    }
}
