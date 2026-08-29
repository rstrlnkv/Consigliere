package me.strlnkv.mafia.engine

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class DeathCause { NIGHT_ATTACK, VOTE, HOST_REMOVED }

@Serializable
enum class RemovalReason { HOST_DECISION, LEFT_TABLE }

/**
 * `by` — кто убил, при `cause = NIGHT_ATTACK`. Спека §5 подписывает и жертву, и руку;
 * при голосовании и удалении ведущим руки не существует, поле остаётся `null`.
 */
@Serializable
data class Death(val seat: SeatNo, val cause: DeathCause, val by: SeatNo? = null)

@Serializable
sealed interface GameEvent {

    /**
     * Роли кладутся в событие целиком, а не одними идентификаторами.
     * Иначе архивная партия перестаёт быть самодостаточной: ведущий поправил
     * самодельную роль — и пересчёт старой партии даёт другой исход или падает.
     */
    @Serializable
    @SerialName("TableSet")
    data class TableSet(
        val config: TableConfig,
        val seats: List<Seat>,
        val roles: List<Role>,
    ) : GameEvent

    @Serializable
    @SerialName("RolesAssigned")
    data class RolesAssigned(val bySeat: Map<SeatNo, RoleId>) : GameEvent

    @Serializable
    @SerialName("NightResolved")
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
    @SerialName("VoteResolved")
    data class VoteResolved(
        val day: Int,
        val rounds: List<VoteRound>,
        val eliminated: List<SeatNo>,
        val raiseAllAnswer: Boolean? = null,
    ) : GameEvent

    /**
     * Город отказался голосовать. Отдельное событие, а не пустой `VoteResolved` и не
     * `DayEnded`: «город отказался» — не то же, что «голосовали и никого не увели»,
     * и не то же, что «ведущий закрыл день». Круги, сыгранные до отказа, сохраняются:
     * они были.
     */
    @Serializable
    @SerialName("VoteSkipped")
    data class VoteSkipped(
        val day: Int,
        val rounds: List<VoteRound> = emptyList(),
        val votesFor: Int,
    ) : GameEvent

    /** День закончился без голосования — firstDayNoVote или ведущий так решил. */
    @Serializable
    @SerialName("DayEnded")
    data class DayEnded(val day: Int) : GameEvent

    @Serializable
    @SerialName("PlayerRemoved")
    data class PlayerRemoved(val seat: SeatNo, val reason: RemovalReason) : GameEvent

    /** winner = null — ничья: живых не осталось. */
    @Serializable
    @SerialName("GameFinished")
    data class GameFinished(val winner: Faction?) : GameEvent
}
