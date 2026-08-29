package me.strlnkv.mafia.engine

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class NightAction(
    val actorSeat: SeatNo,
    val roleId: RoleId,
    val abilityIndex: Int,
    val target: SeatNo,
)

@Serializable
sealed interface RevealedInfo {
    @Serializable
    @SerialName("OfFaction")
    data class OfFaction(val faction: Faction) : RevealedInfo
    @Serializable
    @SerialName("OfRole")
    data class OfRole(val roleId: RoleId) : RevealedInfo
}

@Serializable
data class CheckResult(val checkerSeat: SeatNo, val target: SeatNo, val revealed: RevealedInfo)

/**
 * Защита поглотила одну атаку. Не «спасение»: при двух атаках и одной защите
 * цель всё равно погибает, а поглощение всё равно было и должно быть видно ведущему.
 */
@Serializable
data class AttackAbsorbed(val target: SeatNo, val by: SeatNo)

@Serializable
data class NightOutcome(
    val deaths: List<Death>,
    val checks: List<CheckResult>,
    val blocked: Set<SeatNo>,
    val absorbed: List<AttackAbsorbed>,
    val immortalitySpent: Set<SeatNo>,
    val voteProtected: Set<SeatNo>,
)
