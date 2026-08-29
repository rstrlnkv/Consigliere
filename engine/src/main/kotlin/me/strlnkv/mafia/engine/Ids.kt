package me.strlnkv.mafia.engine

@JvmInline
value class RoleId(val value: String)

@JvmInline
value class SeatNo(val value: Int) : Comparable<SeatNo> {
    override fun compareTo(other: SeatNo): Int = value.compareTo(other.value)
}
