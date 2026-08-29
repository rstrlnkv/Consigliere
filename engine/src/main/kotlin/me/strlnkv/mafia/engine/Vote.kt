package me.strlnkv.mafia.engine

/** Голоса считаются по кандидатам: ключ — за кого голосуют, значение — сколько голосов. */
data class VoteRound(val candidates: List<SeatNo>, val votes: Map<SeatNo, Int>)
