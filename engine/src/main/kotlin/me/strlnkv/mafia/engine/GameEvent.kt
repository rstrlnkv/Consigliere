package me.strlnkv.mafia.engine

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Отчего место выбыло.
 *
 * `FOULED_OUT` отделён от `HOST_REMOVED` намеренно, хотя фол тоже даёт ведущий: снятие
 * решением — это «так вышло», а фолы — **правило стола**, у которого есть порог, счёт
 * и записанная причина. Слить их в одно значило бы потерять единственное, чем они
 * отличаются: удалённый за фолы ушёл по счёту, а не по усмотрению, — и это первое,
 * что спрашивают при разборе.
 */
enum class DeathCause { NIGHT_ATTACK, VOTE, HOST_REMOVED, FOULED_OUT }

enum class RemovalReason { HOST_DECISION, LEFT_TABLE }

/**
 * `by` — рука, при `cause = NIGHT_ATTACK` и только когда она у смерти одна: единственная
 * атака одиночной роли. У коллективного выстрела руки нет — стреляет фракция, а не место,
 * сколько бы её членов ни подало заявку, — и при нескольких атаках на одну цель тоже:
 * чья долетела, неизвестно. Задумка подписывала и жертву, и руку, но подписать можно
 * только настоящую (`ARCHITECTURE.md § A game is a list of events`). При голосовании и удалении ведущим руки не существует по той же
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

    /**
     * Ведущий дал фол.
     *
     * **Событие, а не счётчик экрана**, по двум причинам сразу. Фол меняет партию: дойдя
     * до порога стола, он выводит место из игры, и без записи голосование, посчитанное
     * без этого места, из архива не воспроизвести. И фол — то, что разбирают после игры:
     * «за что сняли четвёртого» — вопрос, который задают вслух, а счётчик на него не отвечает.
     *
     * **Удаление по порогу считает свёртка, и второго события нет.** Порог живёт
     * в `TableConfig`, а `TableConfig` едет внутри той же ленты — значит партия, сыгранная
     * вчера на пороге четыре, переигрывается по четырём и сегодня, когда ведущий поставил
     * три. Первая редакция писала удаление отдельным событием следом, боясь ровно этого,
     * и ломала отмену: одно нажатие ведущего давало два события, а `undo` снимает одно.
     */
    @Serializable
    @SerialName("FoulGiven")
    data class FoulGiven(val seat: SeatNo, val reason: FoulReason) : GameEvent

    /** winner = null — ничья: живых не осталось. */
    @Serializable
    @SerialName("GameFinished")
    data class GameFinished(val winner: Faction?) : GameEvent
}
