package me.strlnkv.mafia.engine

enum class DeathCause { NIGHT_ATTACK, VOTE, HOST_REMOVED }

enum class RemovalReason { HOST_DECISION, LEFT_TABLE }

data class Death(val seat: SeatNo, val cause: DeathCause)

sealed interface GameEvent {

    data class TableSet(val config: TableConfig, val seats: List<Seat>) : GameEvent

    data class RolesAssigned(val bySeat: Map<SeatNo, RoleId>) : GameEvent

    data class NightResolved(
        val night: Int,
        val actions: List<NightAction>,
        val outcome: NightOutcome,
    ) : GameEvent

    data class VoteResolved(
        val day: Int,
        val rounds: List<VoteRound>,
        val eliminated: List<SeatNo>,
    ) : GameEvent

    data class PlayerRemoved(val seat: SeatNo, val reason: RemovalReason) : GameEvent

    data class GameFinished(val winner: Faction?) : GameEvent
}
