package me.strlnkv.mafia.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NightResolverAttackTest {

    private fun attackBy(seat: SeatNo, roleId: RoleId, target: SeatNo) =
        NightAction(seat, roleId, abilityIndex = 0, target = target)

    @Test
    fun `single attack kills the target`() {
        val state = gameWith(listOf(BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN))
        val outcome = NightResolver.resolve(state, catalog, listOf(attackBy(seat(1), BuiltInRoles.MAFIA, seat(2))))
        assertEquals(listOf(Death(seat(2), DeathCause.NIGHT_ATTACK)), outcome.deaths)
    }

    @Test
    fun `mafia and maniac shoot at the same time and both shots land`() {
        // Расклад из спеки: мафия убивает мирного, маньяк убивает мафию, гибнут оба.
        val state = gameWith(listOf(BuiltInRoles.MAFIA, BuiltInRoles.MANIAC, BuiltInRoles.CIVILIAN))
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                attackBy(seat(1), BuiltInRoles.MAFIA, seat(3)),
                attackBy(seat(2), BuiltInRoles.MANIAC, seat(1)),
            ),
        )
        assertEquals(setOf(seat(1), seat(3)), outcome.deaths.map { it.seat }.toSet())
    }

    @Test
    fun `order of actions does not change the outcome`() {
        val state = gameWith(listOf(BuiltInRoles.MAFIA, BuiltInRoles.MANIAC, BuiltInRoles.CIVILIAN))
        val a = attackBy(seat(1), BuiltInRoles.MAFIA, seat(3))
        val b = attackBy(seat(2), BuiltInRoles.MANIAC, seat(1))
        assertEquals(
            NightResolver.resolve(state, catalog, listOf(a, b)).deaths.toSet(),
            NightResolver.resolve(state, catalog, listOf(b, a)).deaths.toSet(),
        )
    }

    @Test
    fun `protection cancels one attack and is reported as a save`() {
        val state = gameWith(listOf(BuiltInRoles.MAFIA, BuiltInRoles.DOCTOR, BuiltInRoles.CIVILIAN))
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                attackBy(seat(1), BuiltInRoles.MAFIA, seat(3)),
                NightAction(seat(2), BuiltInRoles.DOCTOR, abilityIndex = 0, target = seat(3)),
            ),
        )
        assertEquals(emptyList(), outcome.deaths)
        assertEquals(listOf(Save(seat(3), seat(2))), outcome.saves)
    }

    @Test
    fun `two attacks against one protection still kill`() {
        val state = gameWith(listOf(BuiltInRoles.MAFIA, BuiltInRoles.MANIAC, BuiltInRoles.DOCTOR, BuiltInRoles.CIVILIAN))
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                attackBy(seat(1), BuiltInRoles.MAFIA, seat(4)),
                attackBy(seat(2), BuiltInRoles.MANIAC, seat(4)),
                NightAction(seat(3), BuiltInRoles.DOCTOR, abilityIndex = 0, target = seat(4)),
            ),
        )
        assertEquals(listOf(seat(4)), outcome.deaths.map { it.seat })
        assertTrue(outcome.saves.isNotEmpty())
    }

    @Test
    fun `actions from dead seats are ignored`() {
        val state = gameWith(listOf(BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN)).kill(seat(1))
        val outcome = NightResolver.resolve(state, catalog, listOf(attackBy(seat(1), BuiltInRoles.MAFIA, seat(2))))
        assertEquals(emptyList(), outcome.deaths)
    }
}
