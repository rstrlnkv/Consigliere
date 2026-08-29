package me.strlnkv.mafia.engine

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class DeathCause { NIGHT_ATTACK, VOTE, HOST_REMOVED }

@Serializable
enum class RemovalReason { HOST_DECISION, LEFT_TABLE }

/**
 * `by` — рука, при `cause = NIGHT_ATTACK` и только когда она у смерти одна: единственная
 * атака одиночной роли. У коллективного выстрела руки нет — стреляет фракция, а не место,
 * сколько бы её членов ни подало заявку, — и при нескольких атаках на одну цель тоже:
 * чья долетела, неизвестно. Спека §5 подписывает и жертву, и руку, но подписать можно
 * только настоящую. При голосовании и удалении ведущим руки не существует по той же
 * причине, поле остаётся `null`.
 *
 * Поле информационное: на то, кто умирает, оно не влияет — `NightResolver` считает исход
 * по числу непоглощённых атак, а не по их авторам. Разбор ночи называет стрелявшего
 * по способности из заявок, а не отсюда.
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
