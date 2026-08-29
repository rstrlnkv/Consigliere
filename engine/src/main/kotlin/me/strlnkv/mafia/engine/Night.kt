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

data class Save(val seat: SeatNo, val savedBy: SeatNo)

data class NightOutcome(
    val deaths: List<Death>,
    val checks: List<CheckResult>,
    val blocked: List<SeatNo>,
    val saves: List<Save>,
    val immortalitySpent: Set<SeatNo>,
    val voteProtected: Set<SeatNo>,
)
