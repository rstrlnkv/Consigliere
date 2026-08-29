package me.strlnkv.mafia.engine

data class VoteRound(val candidates: List<SeatNo>, val votes: Map<SeatNo, Int>)
