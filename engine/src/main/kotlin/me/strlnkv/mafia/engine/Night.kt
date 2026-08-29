package me.strlnkv.mafia.engine

data class NightAction(
    val actorSeat: SeatNo,
    val roleId: RoleId,
    val abilityIndex: Int,
    val target: SeatNo,
)

sealed interface RevealedInfo {
    data class OfFaction(val faction: Faction) : RevealedInfo
    data class OfRole(val roleId: RoleId) : RevealedInfo
}

data class CheckResult(val checkerSeat: SeatNo, val target: SeatNo, val revealed: RevealedInfo)

/**
 * Защита поглотила одну атаку. Не «спасение»: при двух атаках и одной защите
 * цель всё равно погибает, а поглощение всё равно было и должно быть видно ведущему.
 */
data class AttackAbsorbed(val target: SeatNo, val by: SeatNo)

data class NightOutcome(
    val deaths: List<Death>,
    val checks: List<CheckResult>,
    val blocked: Set<SeatNo>,
    val absorbed: List<AttackAbsorbed>,
    val immortalitySpent: Set<SeatNo>,
    val voteProtected: Set<SeatNo>,
)
