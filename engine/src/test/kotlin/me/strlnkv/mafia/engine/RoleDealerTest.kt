package me.strlnkv.mafia.engine

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RoleDealerTest {

    @Test
    fun `every seat gets a role and the roster counts are preserved`() {
        val roster = mapOf(BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 2)
        val seats = listOf(Seat(seat(1), "А"), Seat(seat(2), "Б"), Seat(seat(3), "В"))

        val dealt = RoleDealer.deal(roster, seats, Random(1))

        assertEquals(setOf(seat(1), seat(2), seat(3)), dealt.keys)
        assertEquals(roster, dealt.values.groupingBy { it }.eachCount())
    }

    @Test
    fun `dealing with the same seed is deterministic`() {
        val roster = mapOf(BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 4)
        val seats = (1..5).map { Seat(seat(it), "И$it") }

        assertEquals(
            RoleDealer.deal(roster, seats, Random(7)),
            RoleDealer.deal(roster, seats, Random(7)),
        )
    }

    @Test
    fun `different seeds can deal differently`() {
        val roster = mapOf(BuiltInRoles.MAFIA to 2, BuiltInRoles.CIVILIAN to 8)
        val seats = (1..10).map { Seat(seat(it), "И$it") }

        val a = RoleDealer.deal(roster, seats, Random(1))
        val b = RoleDealer.deal(roster, seats, Random(2))
        // Не строгий тест на случайность — просто страховка от заглушки вида
        // «раздать по порядку места».
        assertEquals(false, a == b)
    }

    @Test
    fun `a mismatch between roles and seats is refused`() {
        val roster = mapOf(BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 1)
        val seats = listOf(Seat(seat(1), "А"), Seat(seat(2), "Б"), Seat(seat(3), "В"))

        assertFailsWith<IllegalArgumentException> { RoleDealer.deal(roster, seats, Random(1)) }
    }
}
