package me.strlnkv.mafia.app.updates

private const val PART = "(0|[1-9][0-9]*)"
private const val CORE = """$PART\.$PART\.$PART"""
private const val MAX_CODE = 2_100_000_000L
private val basePattern = Regex(CORE)
private val tagPattern = Regex("""v$CORE(?:(-alpha|-beta)\.([1-9][0-9]*))?""")

data class ReleaseTag(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val channel: Channel,
    val build: Long?,
) : Comparable<ReleaseTag> {
    val display: String get() = "$major.$minor.$patch" + (channel.badge?.let { " $it ($build)" } ?: "")

    override fun compareTo(other: ReleaseTag) = compareValuesBy(
        this, other, { it.major }, { it.minor }, { it.patch }, { it.channel },
        { if (it.channel == Channel.STABLE) 0L else it.build ?: 0L },
    )
}

internal fun installedTag(version: String, phase: Channel, code: Long): ReleaseTag? {
    if (code !in 1..MAX_CODE) return null
    val (major, minor, patch) = basePattern.matchEntire(version)?.destructured ?: return null
    return ReleaseTag(major.toIntOrNull() ?: return null, minor.toIntOrNull() ?: return null,
        patch.toIntOrNull() ?: return null, phase, code)
}

internal fun parseTag(name: String): ReleaseTag? {
    val (major, minor, patch, suffix, number) = tagPattern.matchEntire(name)?.destructured ?: return null
    val phase = when (suffix) {
        "-alpha" -> Channel.DEV
        "-beta" -> Channel.BETA
        else -> Channel.STABLE
    }
    val code = if (number.isEmpty()) null else number.toLongOrNull()?.takeIf { it <= MAX_CODE } ?: return null
    return ReleaseTag(major.toIntOrNull() ?: return null, minor.toIntOrNull() ?: return null,
        patch.toIntOrNull() ?: return null, phase, code)
}

internal fun Channel.sees(phase: Channel): Boolean = phase >= this
