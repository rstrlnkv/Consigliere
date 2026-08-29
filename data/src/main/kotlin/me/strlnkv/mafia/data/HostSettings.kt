package me.strlnkv.mafia.data

import me.strlnkv.mafia.engine.DealMode
import me.strlnkv.mafia.engine.RoleId

/** То, что ведущий не должен вводить заново каждую партию. */
data class HostSettings(
    val lastPlayerCount: Int = 10,
    val dealMode: DealMode = DealMode.MANUAL,
    val firstNightIsIntro: Boolean = true,
    val firstDayNoVote: Boolean = false,
    val raiseAllOnTie: Boolean = true,
    val keepScreenOn: Boolean = true,
    /** Последний собранный состав стола — самое утомительное, что вбивают заново каждую партию. */
    val lastRoster: Map<RoleId, Int> = emptyMap(),
)
