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
    /**
     * Город может отказаться голосовать (спека §6). Значение по умолчанию обязательно:
     * без него старые архивы, записанные до появления поля, перестанут разбираться.
     */
    val skipVoteOnMajority: Boolean = false,
)
