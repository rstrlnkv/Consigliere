package me.strlnkv.mafia.app.updates

import org.json.JSONObject
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.PublicKey
import java.security.Signature
import java.util.Base64

internal const val REPOSITORY = "rstrlnkv/Consigliere"
internal const val RELEASE_PAGE = "https://github.com/$REPOSITORY/releases/tag/"
private const val MAX_LIFETIME = 90L * 24 * 60 * 60
private val digestPattern = Regex("[0-9a-f]{64}")
private val commitPattern = Regex("[0-9a-f]{40}")

internal fun sha256(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

private fun JSONObject.integer(key: String): Long? = when (val item = opt(key)) {
    is Long -> item
    is Int -> item.toLong()
    else -> null
}

internal data class Offer(
    val release: Release,
    val commit: String,
    val revision: Long,
    val digest: String,
    val assetHash: String,
    val active: Boolean,
) {
    // Keep an expired or withdrawn revision too. Otherwise an older page
    // could restore an offer the publisher already withdrew.
    fun current(read: (String) -> String?, write: (String, String) -> Boolean): Boolean {
        val key = "distribution." + release.name
        val immutable = "$commit:$assetHash:${release.versionCode}"
        val stamp = "$revision:$digest:$immutable"
        val prior = read(key)
        if (prior == stamp) return active
        if (prior != null) {
            val parts = prior.split(':', limit = 3)
            if (parts.size != 3 || parts[2] != immutable || !digestPattern.matches(parts[1])) return false
            if ((parts[0].toLongOrNull() ?: return false) >= revision) return false
        }
        if (!write(key, stamp) || read(key) != stamp) throw IOException("Update history was not saved")
        return active
    }
}

/** Only an envelope signed by the installed app's own signer may name an APK. */
internal class ReleaseVerifier(private val key: PublicKey, private val signer: String) {
    fun verify(row: JSONObject, release: Release, now: Long): Offer? = try {
        decode(row, release, now)
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: org.json.JSONException) {
        null
    } catch (_: StackOverflowError) {
        null
    }

    private fun decode(row: JSONObject, release: Release, now: Long): Offer? {
        val tag = release.tag
        if (row.opt("draft") != false || row.opt("prerelease") != (tag.channel != Channel.STABLE)) return null
        val lines = (row.opt("body") as? String)?.lineSequence() ?: return null
        val line = lines.filter { it.startsWith("android-update-") }.singleOrNull() ?: return null
        if (line.length > 8192) return null
        val fields = line.split(' ')
        if (fields.size != 3 || fields[0] != "android-update-v1") return null
        val data = Base64.getDecoder().decode(fields[1])
        val signature = Base64.getDecoder().decode(fields[2])
        val algorithm = when (key.algorithm) {
            "RSA" -> "SHA256withRSA"
            "EC" -> "SHA256withECDSA"
            else -> return null
        }
        val valid = Signature.getInstance(algorithm).run {
            initVerify(key)
            update(data)
            verify(signature)
        }
        if (!valid) return null
        val m = JSONObject(data.toString(Charsets.UTF_8))
        val code = m.integer("versionCode") ?: return null
        val commit = m.opt("commit") as? String ?: return null
        val hash = m.opt("sha256") as? String ?: return null
        val filename = "Consigliere-${release.name.drop(1)}.apk"
        if (m.integer("schema") != 1L || m.opt("platform") != "android" ||
            m.opt("repository") != REPOSITORY || m.opt("package") != "me.strlnkv.mafia" ||
            m.opt("tag") != release.name || m.opt("channel") != tag.channel.name ||
            m.opt("version") != "${tag.major}.${tag.minor}.${tag.patch}" ||
            m.opt("signer") != signer || !digestPattern.matches(signer) ||
            !commitPattern.matches(commit) || !digestPattern.matches(hash) ||
            m.opt("asset") != filename || code !in 1..2_100_000_000L ||
            (tag.build != null && tag.build != code)
        ) return null
        val audience = m.optJSONArray("audience") ?: return null
        val expected = Channel.entries.filter { it.sees(tag.channel) }
        if (audience.length() != expected.size || expected.indices.any { audience.opt(it) != expected[it].name }) return null
        val issued = m.integer("issued") ?: return null
        val expires = m.integer("expires") ?: return null
        val revision = m.integer("revision") ?: return null
        val withdrawn = m.opt("withdrawn") as? Boolean ?: return null
        if (revision <= 0 || issued !in 1..now || expires <= issued || expires - issued > MAX_LIFETIME) return null

        // A withdrawal or expiry remains authoritative after the file has been taken down.
        val offer = Offer(release.copy(versionCode = code), commit, revision, sha256(data), hash, !withdrawn && now < expires)
        if (!offer.active) return offer
        val assets = row.optJSONArray("assets") ?: return null
        val apk = (0 until assets.length()).mapNotNull { assets.optJSONObject(it) }
            .singleOrNull { (it.opt("name") as? String)?.endsWith(".apk", ignoreCase = true) == true } ?: return null
        val url = "https://github.com/$REPOSITORY/releases/download/${release.name}/$filename"
        if (apk.opt("state") != "uploaded" || apk.opt("name") != filename ||
            apk.opt("digest") != "sha256:$hash" || apk.opt("browser_download_url") != url
        ) return null
        return offer
    }
}

internal data class FeedPage(val json: String, val hasNext: Boolean)

/** A check cannot report success from a partial response. All requests use fixed GitHub endpoints. */
internal fun discover(
    installed: ReleaseTag,
    channel: Channel,
    verifier: ReleaseVerifier,
    now: Long,
    page: (Int) -> FeedPage,
    resolve: (String) -> String?,
    read: (String) -> String?,
    write: (String, String) -> Boolean,
): Release? {
    val candidates = mutableListOf<Offer>()
    var number = 1
    do {
        val response = page(number++)
        val releases = releaseRows(response.json) { release, row ->
            if (!channel.sees(release.tag.channel) || release.tag <= installed) null
            else verifier.verify(row, release, now)
        } ?: throw IOException("Invalid GitHub release list")
        candidates.addAll(releases)
        if (number > 30 && response.hasNext) throw IOException("Too many release pages")
    } while (response.hasNext)

    val approved = candidates.groupBy { it.release.name }.values.mapNotNull { group ->
        val newest = group.maxBy { it.revision }
        if (group.any { it.revision == newest.revision && it.digest != newest.digest }) return@mapNotNull null
        newest.takeIf { it.current(read, write) }
    }
    val commits = approved.associate { it.release.name to it.commit }
    return rankedUpdates(approved.map { it.release }, installed, channel)
        .firstOrNull { resolve(it.name) == commits.getValue(it.name) }
}
