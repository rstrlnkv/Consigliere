package me.strlnkv.mafia.engine

enum class DeathCause { NIGHT_ATTACK, VOTE, HOST_REMOVED }

enum class RemovalReason { HOST_DECISION, LEFT_TABLE }

data class Death(val seat: SeatNo, val cause: DeathCause)

sealed interface GameEvent {

    /**
     * Роли кладутся в событие целиком, а не одними идентификаторами.
     * Иначе архивная партия перестаёт быть самодостаточной: ведущий поправил
     * самодельную роль — и пересчёт старой партии даёт другой исход или падает.
     */
    data class TableSet(
        val config: TableConfig,
        val seats: List<Seat>,
        val roles: List<Role>,
    ) : GameEvent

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

    /** День закончился без голосования — firstDayNoVote или ведущий так решил. */
    data class DayEnded(val day: Int) : GameEvent

    data class PlayerRemoved(val seat: SeatNo, val reason: RemovalReason) : GameEvent

    /** winner = null — ничья: живых не осталось. */
    data class GameFinished(val winner: Faction?) : GameEvent
}
