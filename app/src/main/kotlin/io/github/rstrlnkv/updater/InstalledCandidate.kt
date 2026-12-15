// CoreModules / Updater Android 0.3.1
package io.github.rstrlnkv.updater

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.security.PublicKey
import java.util.Base64

/** Immutable provenance supplied by a trusted installation verifier, never by release prose. */
internal data class CandidateReceipt(
    val repository: String,
    val family: String,
    val version: String,
    val number: Long,
    val buildIdentifier: String,
    val asset: String,
    val sha256: String,
    val signer: String,
    val commit: String,
    val candidate: String,
) {
    init {
        require(Version.installed(version, Phase.RC, number) != null)
        require(repository.matches(Regex("[A-Za-z0-9._-]+/[A-Za-z0-9._-]+")))
        require(family.matches(Regex("[A-Za-z0-9_.]+")))
        require(buildIdentifier.matches(Regex("[0-9]+(M[0-9]+)?[A-Z]+$number[a-z]*")))
        require(asset.matches(Regex("[A-Za-z0-9][A-Za-z0-9._+-]*[.]apk")))
        require(commit.matches(Regex("[0-9a-f]{40}")))
        require(listOf(candidate, sha256, signer).all { it.matches(Regex("[0-9a-f]{64}")) })
    }

    fun matches(
        repo: String, packageId: String, name: String?, code: Long, identifier: String, der: ByteArray, apk: File,
    ): Boolean = repository == repo && family == packageId && version == name && number == code &&
        buildIdentifier == identifier && signer == statusHash(der) && apk.verified(sha256) {}
}

/** The caller authenticates the monitor independently of the publisher before supplying this head. */
internal data class MonitoredHistory(val activeDigest: String, val readAt: Long, val envelopes: List<String>)

/** Rendering this value cannot return a package, change a feed or trigger installation. */
internal data class CandidateDisplay(val phase: Phase, val revision: Long, val revoked: Boolean) {
    val badge: String? get() = if (phase == Phase.RC) "Release Candidate" else null
}

private fun statusHash(data: ByteArray) =
    MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }

private fun unbase64(text: String): ByteArray = Base64.getDecoder().decode(text).also {
    require(Base64.getEncoder().encodeToString(it) == text) { "Noncanonical status encoding" }
}

private data class Decision(
    val phase: Phase, val action: String, val revision: Long, val previous: String,
    val digest: String, val issued: Long, val expires: Long,
)

/** Only the exact canonical ASCII record is accepted. Literal fields cannot carry JSON escapes. */
private fun CandidateReceipt.decode(line: String, key: PublicKey): Decision {
    require(line.length in 1..8192)
    val fields = line.split(' ')
    require(fields.size == 3 && fields.first() == "release-status-v1")
    val bytes = unbase64(fields[1])
    require(verifyEnvelope(key, bytes, unbase64(fields[2]))) { "Invalid status signature" }
    val raw = bytes.toString(Charsets.US_ASCII)
    val stable = raw.contains("\"phase\":\"STABLE\"")
    val phase = if (stable) Phase.STABLE else Phase.RC
    val audience = if (stable) """["DEV","BETA","STABLE"]""" else """["DEV","BETA"]"""
    val tag = if (stable) "v$version" else "v$version-rc.$number"
    val identity = ""","asset":"$asset","audience":$audience,"buildIdentifier":"$buildIdentifier","candidate":"$candidate","commit":"$commit","expires":"""
    val origin = ""","family":"$family","issued":"""
    val route = ""","number":$number,"phase":"$phase","platform":"android","previous":""""
    val stream = """","repository":"$repository","revision":"""
    val artifact = ""","schema":1,"sha256":"$sha256","signer":"$signer","tag":"$tag","version":"$version"}"""
    val integer = "([1-9][0-9]{0,18})"
    val pattern = Regex("""\{"action":"(offer|close|revoke)"""" +
        Regex.escape(identity) + integer + Regex.escape(origin) + integer +
        Regex.escape(route) + "([0-9a-f]{64})" + Regex.escape(stream) + integer + Regex.escape(artifact))
    val values = requireNotNull(pattern.matchEntire(raw)) { "Unexpected status or candidate identity" }.groupValues
    val expires = values[2].toLong()
    val issued = values[3].toLong()
    require(expires - issued in 1..90L * 86400)
    return Decision(phase, values[1], values[5].toLong(), values[4], statusHash(bytes), issued, expires)
}

/** Recheck the signed history after restart. A closed offer does not undo an earlier promotion. */
private class History(private val receipt: CandidateReceipt, private val key: PublicKey) {
    private data class Entry(val line: String, val digest: String)
    private val entries = mutableListOf<Entry>()
    private var last: Decision? = null
    private var confirmed: String? = null
    private var observed = 0L
    val display get() = CandidateDisplay(
        if (confirmed != null) Phase.STABLE else Phase.RC, last?.revision ?: 0, last?.action == "revoke",
    )

    fun restore(saved: String) {
        val lines = saved.split('\n')
        require(lines.size >= 4)
        observed = lines[0].toLong()
        for (line in lines.drop(3)) {
            append(line)
            val item = requireNotNull(last)
            if (item.digest == lines[2]) {
                require(item.phase == Phase.STABLE && item.action == "offer")
                confirmed = item.digest
            }
        }
        val head = requireNotNull(last)
        require(lines[1] == head.digest && lines[2] == confirmed.orEmpty() &&
            observed >= head.issued && observed < head.expires) { "Invalid saved candidate history" }
    }

    private fun append(line: String, next: Decision = receipt.decode(line, key)) {
        val prior = last
        if (prior == null) {
            require(next.phase == Phase.RC && next.action == "offer" && next.revision == 1L &&
                next.previous == "0".repeat(64)) { "Missing candidate origin" }
        } else {
            if (next.digest == prior.digest) return
            require(prior.action != "revoke") { "Revoked candidate" }
            require(next.revision == prior.revision + 1 && next.previous == prior.digest &&
                next.issued >= prior.issued) { "Stale or disconnected decision" }
            require(prior.phase != Phase.STABLE || next.phase == Phase.STABLE)
            if (prior.action == "close" && next.action == "offer") {
                require(prior.phase == Phase.RC && next.phase == Phase.STABLE)
            }
        }
        last = next
        entries += Entry(line, next.digest)
    }

    fun refresh(update: MonitoredHistory, now: Long) {
        require(update.envelopes.isNotEmpty())
        // A full replay must match every stored statement. EC signatures over identical
        // bytes may differ, so authenticate the new signatures and compare payload digests.
        val known = entries.size
        var full = false
        for ((index, line) in update.envelopes.withIndex()) {
            val item = receipt.decode(line, key)
            if (index == 0 && item.revision == 1L) {
                require(update.envelopes.size >= known) { "Truncated history" }
                full = true
            }
            if (full && index < known) {
                require(entries[index].digest == item.digest) { "Conflicting history" }
            } else {
                append(line, item)
            }
        }
        val head = requireNotNull(last)
        require(head.digest == update.activeDigest && update.readAt in head.issued..now &&
            update.readAt >= observed && now - update.readAt <= 300 && now < head.expires
        ) { "Missing current monitor proof" }
        // Historical offers in a recovery batch are not active authorizations.
        if (head.phase == Phase.STABLE && head.action == "offer") confirmed = head.digest
        observed = update.readAt
    }

    fun serialize() = listOf(observed.toString(), requireNotNull(last).digest, confirmed.orEmpty())
        .plus(entries.map { it.line }).joinToString("\n")
}

/** Storage must be private, atomic and serialized across the read, verify and write steps. */
internal fun CandidateReceipt.status(
    key: PublicKey, update: MonitoredHistory?, now: Long,
    read: () -> String?, write: (String) -> Unit,
): CandidateDisplay {
    val history = History(this, key)
    val saved = read()
    if (saved != null) history.restore(saved)
    if (update != null) {
        history.refresh(update, now)
        val encoded = history.serialize()
        if (encoded != saved) {
            write(encoded)
            if (read() != encoded) throw IOException("Status was not persisted")
        }
    }
    return history.display
}
