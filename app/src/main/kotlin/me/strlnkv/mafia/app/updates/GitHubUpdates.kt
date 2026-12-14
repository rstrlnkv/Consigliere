package me.strlnkv.mafia.app.updates

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import io.github.rstrlnkv.updater.AndroidApkCache
import io.github.rstrlnkv.updater.CandidateDisplay
import io.github.rstrlnkv.updater.CandidateReceipt
import io.github.rstrlnkv.updater.MonitoredHistory
import io.github.rstrlnkv.updater.installedStatus
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import me.strlnkv.mafia.app.BuildConfig
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URL
import java.security.cert.CertificateFactory
import javax.net.ssl.HttpsURLConnection

private const val API = "https://api.github.com/repos/$REPOSITORY"
private const val MAX_BODY = 1_048_576
private const val TIMEOUT_MS = 10_000

/** Bound actual bytes read, including responses without Content-Length. */
internal fun readCapped(input: InputStream, max: Int): ByteArray? {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val n = input.read(buffer)
        if (n < 0) return out.toByteArray()
        if (n > max - out.size()) return null
        out.write(buffer, 0, n)
    }
}

@Suppress("DEPRECATION")
private fun installedVerifier(context: Context): ReleaseVerifier {
    val manager = context.packageManager
    val apk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        manager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            .signingInfo?.apkContentsSigners
    } else {
        manager.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
    }
    val der = apk?.singleOrNull()?.toByteArray() ?: throw IOException("No single installed APK signer")
    val cert = CertificateFactory.getInstance("X.509").generateCertificate(der.inputStream())
    return ReleaseVerifier(cert.publicKey, sha256(der))
}

/** Only the two GitHub endpoints below can be requested. Never follow URLs supplied by a release. */
private fun fetch(path: String, missingAllowed: Boolean = false): FeedPage? {
    val connection = URL("$API/$path").openConnection() as HttpsURLConnection
    try {
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        connection.instanceFollowRedirects = false
        connection.useCaches = false
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("Cache-Control", "no-cache")
        connection.setRequestProperty("User-Agent", "Consigliere")
        if (missingAllowed && connection.responseCode == 404) return null
        if (connection.responseCode != 200) throw IOException("GitHub release request failed")
        val payload = connection.inputStream.use { readCapped(it, MAX_BODY) } ?: throw IOException("Oversized response")
        return FeedPage(payload.toString(Charsets.UTF_8), connection.getHeaderField("Link")?.contains("rel=\"next\"") == true)
    } finally {
        connection.disconnect()
    }
}

private fun resolveTag(name: String): String? {
    val raw = fetch("git/ref/tags/$name", missingAllowed = true) ?: return null
    val ref = JSONObject(raw.json)
    if (ref.opt("ref") != "refs/tags/$name") return null
    val target = ref.optJSONObject("object") ?: return null
    return (target.opt("sha") as? String)?.takeIf { target.opt("type") == "commit" }
}

// AndroidX edit(commit = true) returns Unit. Discovery must see a failed disk write.
@SuppressLint("UseKtx")
private fun SharedPreferences.saveRevision(key: String, stamp: String): Boolean =
    edit().putString(key, stamp).commit()

private val checks = Mutex()

/** Serialize unattended and manual checks so the saved revision can only advance. Call on Dispatchers.IO. */
internal suspend fun githubUpdate(context: Context, phase: Channel, feed: Channel, started: Long): Release? = checks.withLock {
    val active = currentCoroutineContext()
    val installed = installedTag(BuildConfig.VERSION_NAME, phase, BuildConfig.VERSION_CODE.toLong())
        ?: throw IOException("Invalid installed version")
    val history = context.getSharedPreferences("verified_update_history", Context.MODE_PRIVATE)
    discover(
        installed, feed, installedVerifier(context), System.currentTimeMillis() / 1000,
        page = { number ->
            active.ensureActive()
            fetch("releases?per_page=30&page=$number") ?: throw IOException("No release page")
        },
        resolve = { name -> active.ensureActive(); resolveTag(name) },
        read = { history.getString(it, null) },
        write = history::saveRevision,
    ).also { AndroidApkCache.observed(it?.apk, started) }
}

/** Migration entry point only. Scheduled discovery never consumes status-only messages. */
internal suspend fun candidateStatus(
    context: Context, receipt: CandidateReceipt, monitor: MonitoredHistory?,
): CandidateDisplay? = receipt.installedStatus(context, REPOSITORY, BuildConfig.BUILD_IDENTIFIER, monitor)
