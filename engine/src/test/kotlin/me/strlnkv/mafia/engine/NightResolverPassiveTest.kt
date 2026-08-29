package me.strlnkv.mafia.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NightResolverPassiveTest {

    @Test
    fun `immortal survives the first attack and dies on the second`() {
        val start = gameWith(listOf(BuiltInRoles.MAFIA, BuiltInRoles.IMMORTAL, BuiltInRoles.CIVILIAN))
        val shot = listOf(NightAction(seat(1), BuiltInRoles.MAFIA, 0, seat(2)))

        val firstOutcome = NightResolver.resolve(start, catalog, shot)
        assertEquals(emptyList(), firstOutcome.deaths)
        assertEquals(setOf(seat(2)), firstOutcome.immortalitySpent)

        val afterFirst = GameReducer.reduce(start, GameEvent.NightResolved(1, shot, firstOutcome), catalog)
        assertTrue(afterFirst.player(seat(2)).immortalityUsed)

        val secondOutcome = NightResolver.resolve(afterFirst, catalog, shot)
        assertEquals(listOf(seat(2)), secondOutcome.deaths.map { it.seat })
    }

    @Test
    fun `two attacks in one night get through the immortal`() {
        val state = gameWith(
            listOf(BuiltInRoles.MAFIA, BuiltInRoles.MANIAC, BuiltInRoles.IMMORTAL, BuiltInRoles.CIVILIAN)
        )
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                NightAction(seat(1), BuiltInRoles.MAFIA, 0, seat(3)),
                NightAction(seat(2), BuiltInRoles.MANIAC, 0, seat(3)),
            ),
        )
        assertEquals(listOf(seat(3)), outcome.deaths.map { it.seat }, "бессмертие снимает одну атаку, не обе")
        assertEquals(setOf(seat(3)), outcome.immortalitySpent)
    }

    @Test
    fun `a once-per-game shot is marked spent after the night`() {
        // Резолвер не мешает выстрелить второй раз — он вообще не смотрит на
        // потраченные способности. Здесь проверяется только отметка в состоянии;
        // не показывать такую способность на следующую ночь — работа NightPlanner.
        val start = gameWith(listOf(BuiltInRoles.GUNMAN, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN))
        val shot = listOf(NightAction(seat(1), BuiltInRoles.GUNMAN, 0, seat(2)))
        val outcome = NightResolver.resolve(start, catalog, shot)
        val after = GameReducer.reduce(start, GameEvent.NightResolved(1, shot, outcome), catalog)

        assertTrue(0 in after.player(seat(1)).usedAbilities)
        assertFalse(after.player(seat(2)).alive)
    }
}
