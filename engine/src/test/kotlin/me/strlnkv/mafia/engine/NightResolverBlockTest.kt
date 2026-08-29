package me.strlnkv.mafia.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NightResolverBlockTest {

    @Test
    fun `block removes a solo action`() {
        val state = gameWith(listOf(BuiltInRoles.COURTESAN, BuiltInRoles.MANIAC, BuiltInRoles.CIVILIAN))
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                NightAction(seat(1), BuiltInRoles.COURTESAN, 0, seat(2)),
                NightAction(seat(2), BuiltInRoles.MANIAC, 0, seat(3)),
            ),
        )
        assertEquals(emptyList(), outcome.deaths)
        assertEquals(setOf(seat(2)), outcome.blocked)
    }

    @Test
    fun `block does not stop a collective faction attack`() {
        val state = gameWith(listOf(BuiltInRoles.COURTESAN, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN))
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                NightAction(seat(1), BuiltInRoles.COURTESAN, 0, seat(2)),
                NightAction(seat(2), BuiltInRoles.MAFIA, 0, seat(3)),
            ),
        )
        assertEquals(listOf(seat(3)), outcome.deaths.map { it.seat })
    }

    @Test
    fun `immune target ignores the block`() {
        val state = gameWith(listOf(BuiltInRoles.COURTESAN, BuiltInRoles.SILENT, BuiltInRoles.CIVILIAN))
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(NightAction(seat(1), BuiltInRoles.COURTESAN, 0, seat(2))),
        )
        assertEquals(emptySet(), outcome.blocked)
    }

    @Test
    fun `blocked doctor saves nobody`() {
        val state = gameWith(listOf(BuiltInRoles.COURTESAN, BuiltInRoles.MAFIA, BuiltInRoles.DOCTOR, BuiltInRoles.CIVILIAN))
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                NightAction(seat(1), BuiltInRoles.COURTESAN, 0, seat(3)),
                NightAction(seat(2), BuiltInRoles.MAFIA, 0, seat(4)),
                NightAction(seat(3), BuiltInRoles.DOCTOR, 0, seat(4)),
            ),
        )
        assertEquals(listOf(seat(4)), outcome.deaths.map { it.seat })
        assertTrue(outcome.absorbed.isEmpty())
    }
}
