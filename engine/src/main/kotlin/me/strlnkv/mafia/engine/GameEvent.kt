package me.strlnkv.mafia.engine

import kotlinx.serialization.Serializable

@Serializable
enum class DeathCause { NIGHT_ATTACK, VOTE, HOST_REMOVED }

@Serializable
enum class RemovalReason { HOST_DECISION, LEFT_TABLE }

@Serializable
data class Death(val seat: SeatNo, val cause: DeathCause)

@Serializable
sealed interface GameEvent {

    /**
     * Роли кладутся в событие целиком, а не одними идентификаторами.
     * Иначе архивная партия перестаёт быть самодостаточной: ведущий поправил
     * самодельную роль — и пересчёт старой партии даёт другой исход или падает.
     */
    @Serializable
    data class TableSet(
        val config: TableConfig,
        val seats: List<Seat>,
        val roles: List<Role>,
    ) : GameEvent

    @Serializable
    data class RolesAssigned(val bySeat: Map<SeatNo, RoleId>) : GameEvent

    @Serializable
    data class NightResolved(
        val night: Int,
        val actions: List<NightAction>,
        val outcome: NightOutcome,
    ) : GameEvent

    /**
     * `raiseAllAnswer` — ответ города на «поднимать всех», null если до вопроса не дошло.
     * Без него архив не отличает «город не поднял» от «вопроса не задавали», и день
     * перестаёт выводиться из собственной записи.
     */
    @Serializable
    data class VoteResolved(
        val day: Int,
        val rounds: List<VoteRound>,
        val eliminated: List<SeatNo>,
        val raiseAllAnswer: Boolean? = null,
    ) : GameEvent

    /** День закончился без голосования — firstDayNoVote или ведущий так решил. */
    @Serializable
    data class DayEnded(val day: Int) : GameEvent

    @Serializable
    data class PlayerRemoved(val seat: SeatNo, val reason: RemovalReason) : GameEvent

    /** winner = null — ничья: живых не осталось. */
    @Serializable
    data class GameFinished(val winner: Faction?) : GameEvent
}
