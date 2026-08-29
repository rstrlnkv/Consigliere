package me.strlnkv.mafia.engine

import kotlin.test.Test
import kotlin.test.assertEquals

class NightResolverCheckTest {

    @Test
    fun `sheriff sees the faction`() {
        val state = gameWith(listOf(BuiltInRoles.SHERIFF, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN))
        val outcome = NightResolver.resolve(state, catalog, listOf(NightAction(seat(1), BuiltInRoles.SHERIFF, 0, seat(2))))
        assertEquals(
            listOf(CheckResult(seat(1), seat(2), RevealedInfo.OfFaction(Faction.BLACK))),
            outcome.checks,
        )
    }

    @Test
    fun `godfather shows as red to the sheriff`() {
        val state = gameWith(listOf(BuiltInRoles.SHERIFF, BuiltInRoles.GODFATHER, BuiltInRoles.CIVILIAN))
        val outcome = NightResolver.resolve(state, catalog, listOf(NightAction(seat(1), BuiltInRoles.SHERIFF, 0, seat(2))))
        assertEquals(RevealedInfo.OfFaction(Faction.RED), outcome.checks.single().revealed)
    }

    @Test
    fun `don sees the exact role`() {
        val state = gameWith(listOf(BuiltInRoles.DON, BuiltInRoles.SHERIFF, BuiltInRoles.CIVILIAN))
        val donCheckIndex = catalog.role(BuiltInRoles.DON).abilities.indexOfFirst { it.action == ActionKind.CHECK }
        val outcome = NightResolver.resolve(state, catalog, listOf(NightAction(seat(1), BuiltInRoles.DON, donCheckIndex, seat(2))))
        assertEquals(RevealedInfo.OfRole(BuiltInRoles.SHERIFF), outcome.checks.single().revealed)
    }

    @Test
    fun `a checker killed the same night still gets the answer`() {
        val state = gameWith(listOf(BuiltInRoles.SHERIFF, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN))
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                NightAction(seat(1), BuiltInRoles.SHERIFF, 0, seat(2)),
                NightAction(seat(2), BuiltInRoles.MAFIA, 0, seat(1)),
            ),
        )
        assertEquals(listOf(seat(1)), outcome.deaths.map { it.seat })
        assertEquals(1, outcome.checks.size)
    }

    @Test
    fun `a blocked don keeps the collective shot but loses his own check`() {
        // Единственная роль с двумя способностями. Проверяет, что фильтр блока смотрит
        // на способность, а не на роль: иначе дон сохранил бы и выстрел, и проверку.
        val state = gameWith(
            listOf(BuiltInRoles.COURTESAN, BuiltInRoles.DON, BuiltInRoles.SHERIFF, BuiltInRoles.CIVILIAN)
        )
        val checkIndex = catalog.role(BuiltInRoles.DON).abilities.indexOfFirst { it.action == ActionKind.CHECK }
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                NightAction(seat(1), BuiltInRoles.COURTESAN, 0, seat(2)),
                NightAction(seat(2), BuiltInRoles.DON, 0, seat(4)),
                NightAction(seat(2), BuiltInRoles.DON, checkIndex, seat(3)),
            ),
        )

        assertEquals(listOf(seat(4)), outcome.deaths.map { it.seat }, "коллективный выстрел блок не снимает")
        assertEquals(emptyList(), outcome.checks, "личную проверку — снимает")
    }

    @Test
    fun `blocked sheriff learns nothing`() {
        val state = gameWith(listOf(BuiltInRoles.COURTESAN, BuiltInRoles.SHERIFF, BuiltInRoles.CIVILIAN))
        val outcome = NightResolver.resolve(
            state, catalog,
            listOf(
                NightAction(seat(1), BuiltInRoles.COURTESAN, 0, seat(2)),
                NightAction(seat(2), BuiltInRoles.SHERIFF, 0, seat(1)),
            ),
        )
        assertEquals(emptyList(), outcome.checks)
    }

    @Test
    fun `lawyer marks the target as protected from the vote`() {
        val state = gameWith(listOf(BuiltInRoles.LAWYER, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN))
        val outcome = NightResolver.resolve(state, catalog, listOf(NightAction(seat(1), BuiltInRoles.LAWYER, 0, seat(2))))
        assertEquals(setOf(seat(2)), outcome.voteProtected)
    }
}
