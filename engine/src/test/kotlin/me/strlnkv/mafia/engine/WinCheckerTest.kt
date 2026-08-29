package me.strlnkv.mafia.engine

import kotlin.test.Test
import kotlin.test.assertEquals

class WinCheckerTest {

    private fun outcomeOf(roles: List<RoleId>, dead: List<Int> = emptyList()): WinState {
        val state = gameWith(roles).kill(dead.map { seat(it) })
        return WinChecker.check(state, catalog)
    }

    @Test
    fun `game continues while red outnumber black`() {
        assertEquals(WinState.Continue, outcomeOf(listOf(BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN)))
    }

    @Test
    fun `black win at parity`() {
        assertEquals(
            WinState.Won(Faction.BLACK),
            outcomeOf(listOf(BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN), dead = listOf(3)),
        )
    }

    @Test
    fun `red win when no black and no neutral remain`() {
        assertEquals(
            WinState.Won(Faction.RED),
            outcomeOf(listOf(BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN), dead = listOf(1)),
        )
    }

    @Test
    fun `red do not win while a neutral is alive`() {
        assertEquals(
            WinState.Continue,
            outcomeOf(listOf(BuiltInRoles.MANIAC, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN)),
        )
    }

    @Test
    fun `neutral counts against black parity`() {
        // 1 нейтрал + 1 чёрный + 1 красный: чёрных 1, прочих 2 — игра идёт.
        assertEquals(
            WinState.Continue,
            outcomeOf(listOf(BuiltInRoles.MAFIA, BuiltInRoles.MANIAC, BuiltInRoles.CIVILIAN)),
        )
    }

    @Test
    fun `black beat a lone neutral at parity`() {
        assertEquals(
            WinState.Won(Faction.BLACK),
            outcomeOf(listOf(BuiltInRoles.MAFIA, BuiltInRoles.MANIAC, BuiltInRoles.CIVILIAN), dead = listOf(3)),
        )
    }

    @Test
    fun `last neutral standing wins`() {
        assertEquals(
            WinState.Won(Faction.NEUTRAL),
            outcomeOf(listOf(BuiltInRoles.MAFIA, BuiltInRoles.MANIAC, BuiltInRoles.CIVILIAN), dead = listOf(1, 3)),
        )
    }

    @Test
    fun `empty table is a draw`() {
        assertEquals(
            WinState.Draw,
            outcomeOf(listOf(BuiltInRoles.MAFIA, BuiltInRoles.MANIAC), dead = listOf(1, 2)),
        )
    }

    @Test
    fun `black win when they outnumber the rest`() {
        assertEquals(
            WinState.Won(Faction.BLACK),
            outcomeOf(listOf(BuiltInRoles.MAFIA, BuiltInRoles.DON, BuiltInRoles.CIVILIAN)),
        )
    }

    @Test
    fun `two neutrals keep playing even with nobody else left`() {
        // Нейтрал побеждает, только оставшись единственным живым: второй нейтрал ему враг.
        assertEquals(
            WinState.Continue,
            outcomeOf(listOf(BuiltInRoles.MANIAC, BuiltInRoles.MANIAC, BuiltInRoles.CIVILIAN), dead = listOf(3)),
        )
    }

    @Test
    fun `a seat without a role counts against black parity`() {
        // Не подстраховка ради подстраховки: RolesAssigned сливает карту через
        // `?: it.roleId`, поэтому пропущенное место остаётся живым и без роли.
        val roster = mapOf(BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 2)
        val seats = listOf(Seat(seat(1), "А"), Seat(seat(2), "Б"), Seat(seat(3), "В"))
        val state = GameReducer.fold(
            listOf(
                tableSet(roster, seats),
                GameEvent.RolesAssigned(mapOf(seat(1) to BuiltInRoles.MAFIA, seat(2) to BuiltInRoles.CIVILIAN)),
            ),
            catalog,
        )

        assertEquals(WinState.Continue, WinChecker.check(state, catalog))
    }
}
