// CoreModules / Updater Android 0.1.0
package io.github.rstrlnkv.updater

import java.io.IOException
import java.security.PublicKey
import java.security.Signature

/** The RC phase never creates a fourth subscription. */
enum class Phase { DEV, BETA, RC, STABLE }

enum class Feed(val hours: Long) {
    DEV(2), BETA(6), STABLE(24);

    fun includes(phase: Phase): Boolean = when (this) {
        DEV -> true
        BETA -> phase != Phase.DEV
        STABLE -> phase == Phase.STABLE
    }

    /** Poll an installed candidate's status even when a narrower feed was selected. */
    fun intervalMillis(candidateInstalled: Boolean = false): Long =
        (if (candidateInstalled) minOf(6L, hours) else hours) * 3_600_000L
}

enum class TransferMode { NOTIFY, DOWNLOAD, INSTALL }

/** This permits only a package transfer. Installation always has its own consent and safety checks. */
fun canTransfer(mode: TransferMode, manual: Boolean, metered: Boolean?): Boolean =
    manual || (mode != TransferMode.NOTIFY && metered == false)

private const val MAX_CODE = 2_100_000_000L
private const val PART = "(0|[1-9][0-9]*)"
private val base = Regex("""$PART\.$PART\.$PART""")
private val githubTag = Regex("""v${base.pattern}(?:(-alpha|-beta|-rc|\.DEV|\.BETA)\.([1-9][0-9]*))?""")

/** SemVer precedence ignores an installed Stable build number. Android replacement order does not. */
data class Version(val major: Int, val minor: Int, val patch: Int, val phase: Phase, val code: Long?) : Comparable<Version> {
    private val ordinal: Long get() = if (phase == Phase.STABLE) 0 else code ?: 0

    override fun compareTo(other: Version): Int =
        compareValuesBy(this, other, Version::major, Version::minor, Version::patch, Version::phase, Version::ordinal)

    fun replaces(installed: Version, feed: Feed, verifiedCode: Long): Boolean =
        feed.includes(phase) && this > installed && verifiedCode in 1..MAX_CODE &&
            ((phase == Phase.STABLE && code == null) || verifiedCode == code) && installed.code != null &&
            installed.code in 1..MAX_CODE && verifiedCode > installed.code

    companion object {
        fun installed(name: String, phase: Phase, code: Long): Version? {
            if (code !in 1..MAX_CODE) return null
            return base.matchEntire(name)?.toVersion(phase, code)
        }

        /** Each reader opts into known transports explicitly. Neither flag authorizes installation. */
        fun parse(tag: String, dotted: Boolean = false, candidates: Boolean = false): Version? {
            val match = githubTag.matchEntire(tag) ?: return null
            val suffix = match.groupValues[4]
            if (suffix.startsWith('.') && !dotted) return null
            val phase = when (suffix) {
                "-alpha", ".DEV" -> Phase.DEV
                "-beta", ".BETA" -> Phase.BETA
                "-rc" -> if (candidates) Phase.RC else return null
                "" -> Phase.STABLE
                else -> return null
            }
            val code = if (phase == Phase.STABLE) null else
                match.groupValues[5].toLongOrNull()?.takeIf { it in 1..MAX_CODE } ?: return null
            return match.toVersion(phase, code)
        }

        private fun MatchResult.toVersion(phase: Phase, code: Long?): Version? {
            return Version(
                groupValues[1].toIntOrNull() ?: return null,
                groupValues[2].toIntOrNull() ?: return null,
                groupValues[3].toIntOrNull() ?: return null,
                phase, code,
            )
        }
    }
}

/** Authenticate the original bytes with the installed signer's key before interpreting any JSON. */
fun verifyEnvelope(key: PublicKey, payload: ByteArray, signature: ByteArray): Boolean {
    val algorithm = when (key.algorithm) {
        "RSA" -> "SHA256withRSA"
        "EC" -> "SHA256withECDSA"
        else -> return false
    }
    return Signature.getInstance(algorithm).run {
        initVerify(key)
        update(payload)
        verify(signature)
    }
}

private val digest = Regex("[a-f0-9]{64}")
private val source = Regex("[a-f0-9]{40}")

/** Persist a trusted v1 decision even after expiry or withdrawal. Keep the deployed stamp encoding. */
data class DistributionRevision(
    val number: Long,
    val payloadDigest: String,
    val commit: String,
    val assetDigest: String,
    val versionCode: Long,
    val active: Boolean,
) {
    fun accept(tag: String, read: (String) -> String?, write: (String, String) -> Boolean): Boolean {
        if (number <= 0 || !digest.matches(payloadDigest) || !digest.matches(assetDigest) ||
            !source.matches(commit) || versionCode !in 1..MAX_CODE) return false
        val key = "distribution.$tag"
        val binding = "$commit:$assetDigest:$versionCode"
        val value = "$number:$payloadDigest:$binding"
        val saved = read(key)
        if (saved == value) return active
        if (saved != null) {
            val fields = saved.split(':', limit = 3)
            val previous = fields.first().toLongOrNull() ?: return false
            if (previous <= 0 || previous.toString() != fields.first() || previous >= number ||
                fields.size != 3 || !digest.matches(fields[1]) || fields[2] != binding) return false
        }
        if (!write(key, value) || read(key) != value) throw IOException("Update history was not saved")
        return active
    }
}

/** Fixed support fields only. The subscription can differ from the installed phase. */
fun buildDiagnostics(
    product: String, version: String, build: String, installed: Phase, feed: Feed, osRelease: String, abi: String,
): String = listOf(
    product,
    "Version: $version",
    "Build: $build",
    "Installed channel: ${if (installed == Phase.RC) "Release Candidate" else installed.name}",
    "Update channel: ${feed.name}",
    "OS: Android $osRelease",
    "Architecture: $abi",
).joinToString("\n")
