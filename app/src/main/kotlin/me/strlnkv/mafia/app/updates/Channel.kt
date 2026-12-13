package me.strlnkv.mafia.app.updates

import me.strlnkv.mafia.app.BuildConfig

enum class Channel {
    DEV, BETA, STABLE;

    val badge: String? get() = if (this == STABLE) null else name

    companion object {
        fun stored(raw: String?, fallback: Channel): Channel =
            entries.firstOrNull { it.name == raw } ?: fallback
    }
}

val installedChannel: Channel get() = Channel.valueOf(BuildConfig.CHANNEL)
