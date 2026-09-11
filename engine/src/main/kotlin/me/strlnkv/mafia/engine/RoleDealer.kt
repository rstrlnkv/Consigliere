package me.strlnkv.mafia.engine

import kotlin.random.Random

/** Раздача ролей по местам. Живёт в движке, чтобы обоим клиентам не писать её заново. */
object RoleDealer {

    fun deal(roster: Map<RoleId, Int>, seats: List<Seat>, random: Random): Map<SeatNo, RoleId> {
        val cards = roster.flatMap { (id, count) -> List(count) { id } }
        require(cards.size == seats.size) {
            "${cards.size} roles for ${seats.size} seats: nothing to deal"
        }
        return seats.map { it.no }.zip(cards.shuffled(random)).toMap()
    }
}
