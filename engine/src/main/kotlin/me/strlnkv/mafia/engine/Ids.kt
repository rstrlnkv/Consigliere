package me.strlnkv.mafia.engine

import kotlinx.serialization.Serializable

@Serializable
@JvmInline
value class RoleId(val value: String)

@Serializable
@JvmInline
value class SeatNo(val value: Int) : Comparable<SeatNo> {
    override fun compareTo(other: SeatNo): Int = value.compareTo(other.value)
}
