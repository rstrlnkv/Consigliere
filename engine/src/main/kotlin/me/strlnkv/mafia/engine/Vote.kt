package me.strlnkv.mafia.engine

import kotlinx.serialization.Serializable

/**
 * Круг голосования.
 *
 * `votes` — уже **взвешенные** голоса: ключ — за кого голосуют, значение — сколько голосов
 * подано. Вес применяет тот, кто вводит числа (голос мэра стоит двух, см.
 * `VoteResolver.weightOf`), а не резолвер: кто за кого голосовал, движок не знает и знать
 * не должен — в круге хранятся итоги, а не бюллетени.
 */
@Serializable
data class VoteRound(val candidates: List<SeatNo>, val votes: Map<SeatNo, Int>)

sealed interface VoteStep {
    data class Runoff(val candidates: List<SeatNo>) : VoteStep
    data class RaiseAll(val candidates: List<SeatNo>) : VoteStep
    data class Decided(val eliminated: List<SeatNo>, val reason: VoteEnd) : VoteStep
}

/** Почему день кончился именно так: ведущему это объявлять вслух, и формулировки разные. */
enum class VoteEnd { ELIMINATED, NOBODY_VOTED, TIE_UNRESOLVED, PROTECTED }

enum class VoteWarning { MoreVotesThanPlayers }
