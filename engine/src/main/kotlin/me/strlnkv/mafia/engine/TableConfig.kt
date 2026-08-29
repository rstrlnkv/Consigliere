package me.strlnkv.mafia.engine

import kotlinx.serialization.Serializable

@Serializable
enum class DealMode { MANUAL, APP_DEALS }

@Serializable
data class TableConfig(
    val roster: Map<RoleId, Int>,
    val dealMode: DealMode = DealMode.MANUAL,
    val firstNightIsIntro: Boolean = false,
    val firstDayNoVote: Boolean = false,
    val raiseAllOnTie: Boolean = true,
) {
    val playerCount: Int get() = roster.values.sum()
}
