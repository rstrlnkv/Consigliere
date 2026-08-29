package me.strlnkv.mafia.data

import me.strlnkv.mafia.engine.DealMode

/** То, что ведущий не должен вводить заново каждую партию. */
data class HostSettings(
    val lastPlayerCount: Int = 10,
    val dealMode: DealMode = DealMode.MANUAL,
    val firstNightIsIntro: Boolean = true,
    val firstDayNoVote: Boolean = false,
    val raiseAllOnTie: Boolean = true,
    val keepScreenOn: Boolean = true,
)
