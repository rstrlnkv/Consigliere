package me.strlnkv.mafia.app.updates

import io.github.rstrlnkv.updater.Feed
import io.github.rstrlnkv.updater.Phase
import io.github.rstrlnkv.updater.Version

data class ReleaseTag(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val channel: Channel,
    val build: Long?,
) : Comparable<ReleaseTag> {
    val display: String get() = "$major.$minor.$patch" + (channel.badge?.let { " $it ($build)" } ?: "")

    internal fun version() = Version(major, minor, patch, Phase.valueOf(channel.name), build)

    override fun compareTo(other: ReleaseTag): Int = version().compareTo(other.version())
}

// Keep RC disabled until the signed status protocol and the deployed bridge are proven.
private fun Version.asTag(): ReleaseTag? =
    if (phase == Phase.RC) null else ReleaseTag(major, minor, patch, Channel.valueOf(phase.name), code)

internal fun parseTag(name: String): ReleaseTag? =
    Version.parse(name, dotted = false)?.asTag()

internal fun installedTag(version: String, phase: Channel, code: Long): ReleaseTag? =
    Version.installed(version, Phase.valueOf(phase.name), code)?.asTag()

internal fun Channel.feed() = Feed.valueOf(name)

internal fun Channel.sees(phase: Channel): Boolean =
    feed().includes(Phase.valueOf(phase.name))
