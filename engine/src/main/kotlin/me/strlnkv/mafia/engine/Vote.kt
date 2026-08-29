package me.strlnkv.mafia.engine

/** Голоса считаются по кандидатам: ключ — за кого голосуют, значение — сколько голосов. */
data class VoteRound(val candidates: List<SeatNo>, val votes: Map<SeatNo, Int>)

sealed interface VoteStep {
    data class Runoff(val candidates: List<SeatNo>) : VoteStep
    data class RaiseAll(val candidates: List<SeatNo>) : VoteStep
    data class Decided(val eliminated: List<SeatNo>) : VoteStep
}

enum class VoteWarning { MoreVotesThanPlayers }
