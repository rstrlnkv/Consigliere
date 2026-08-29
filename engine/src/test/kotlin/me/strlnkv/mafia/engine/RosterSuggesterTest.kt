package me.strlnkv.mafia.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class RosterSuggesterTest {

    private fun blackCount(roster: Map<RoleId, Int>): Int =
        roster.entries.filter { catalog.role(it.key).faction == Faction.BLACK }.sumOf { it.value }

    @Test
    fun `roster always sums to the player count`() {
        for (n in 4..24) {
            assertEquals(n, RosterSuggester.suggest(n).values.sum(), "состав на $n игроков")
        }
    }

    @Test
    fun `black count is one third rounded down`() {
        for (n in 4..24) {
            assertEquals(n / 3, blackCount(RosterSuggester.suggest(n)), "чёрных на $n игроков")
        }
    }

    @Test
    fun `ten players is the sport classic`() {
        assertEquals(
            mapOf(
                BuiltInRoles.DON to 1,
                BuiltInRoles.MAFIA to 2,
                BuiltInRoles.SHERIFF to 1,
                BuiltInRoles.CIVILIAN to 6,
            ),
            RosterSuggester.suggest(10),
        )
    }

    @Test
    fun `don appears from three black`() {
        assertTrue(BuiltInRoles.DON !in RosterSuggester.suggest(8))
        assertTrue(BuiltInRoles.DON in RosterSuggester.suggest(9))
    }

    @Test
    fun `doctor appears from seven players`() {
        assertTrue(BuiltInRoles.DOCTOR !in RosterSuggester.suggest(6))
        assertTrue(BuiltInRoles.DOCTOR in RosterSuggester.suggest(7))
    }

    @Test
    fun `neutral appears from eleven players`() {
        assertTrue(BuiltInRoles.MANIAC !in RosterSuggester.suggest(10))
        assertTrue(BuiltInRoles.MANIAC in RosterSuggester.suggest(11))
    }

    @Test
    fun `courtesan from thirteen and bodyguard from fourteen`() {
        assertTrue(BuiltInRoles.COURTESAN !in RosterSuggester.suggest(12))
        assertTrue(BuiltInRoles.COURTESAN in RosterSuggester.suggest(13))
        assertTrue(BuiltInRoles.BODYGUARD !in RosterSuggester.suggest(13))
        assertTrue(BuiltInRoles.BODYGUARD in RosterSuggester.suggest(14))
    }

    @Test
    fun `above fifteen the extra seats only add civilians`() {
        assertEquals(RosterSuggester.suggest(15).keys, RosterSuggester.suggest(18).keys)
        assertTrue(RosterSuggester.suggest(18)[BuiltInRoles.CIVILIAN]!! > RosterSuggester.suggest(15)[BuiltInRoles.CIVILIAN]!!)
    }

    @Test
    fun `fewer than four players is rejected`() {
        assertFailsWith<IllegalArgumentException> { RosterSuggester.suggest(3) }
    }
}
