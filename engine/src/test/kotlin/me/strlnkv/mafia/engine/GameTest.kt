package me.strlnkv.mafia.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GameTest {

    private fun startedGame(): Game {
        val game = Game(catalog)
        game.apply(
            tableSet(
                mapOf(BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 2),
                listOf(Seat(seat(1), "Аня"), Seat(seat(2), "Боря"), Seat(seat(3), "Вика")),
            )
        )
        game.apply(
            GameEvent.RolesAssigned(
                mapOf(seat(1) to BuiltInRoles.MAFIA, seat(2) to BuiltInRoles.CIVILIAN, seat(3) to BuiltInRoles.CIVILIAN)
            )
        )
        return game
    }

    @Test
    fun `state is the fold of applied events`() {
        val game = startedGame()
        assertEquals(Phase.Night(1), game.state.phase)
        assertEquals(3, game.state.players.size)
    }

    @Test
    fun `undo removes the last event and its effect`() {
        val game = startedGame()
        game.apply(GameEvent.PlayerRemoved(seat(2), RemovalReason.HOST_DECISION))
        assertFalse(game.state.player(seat(2)).alive)

        game.undo()
        assertTrue(game.state.player(seat(2)).alive)
        assertEquals(2, game.events.size)
    }

    @Test
    fun `undo on an empty game does nothing`() {
        val game = Game(catalog)
        game.undo()
        assertEquals(emptyList(), game.events)
    }

    @Test
    fun `commit night resolves and stores one event`() {
        val game = startedGame()
        val before = game.events.size
        game.commitNight(listOf(NightAction(seat(1), BuiltInRoles.MAFIA, 0, seat(2))))

        assertEquals(before + 1, game.events.size)
        assertFalse(game.state.player(seat(2)).alive)
        assertEquals(Phase.Day(1), game.state.phase)
    }

    @Test
    fun `finishing the game is a separate event the caller applies`() {
        val game = startedGame()
        game.commitNight(listOf(NightAction(seat(1), BuiltInRoles.MAFIA, 0, seat(2))))
        assertEquals(WinState.Won(Faction.BLACK), game.winState())

        game.apply(GameEvent.GameFinished(Faction.BLACK))
        assertEquals(Phase.Finished, game.state.phase)
        assertEquals(Faction.BLACK, game.state.winner)
    }

    @Test
    fun `a game restored from events equals the original`() {
        val game = startedGame()
        game.commitNight(listOf(NightAction(seat(1), BuiltInRoles.MAFIA, 0, seat(3))))
        val restored = Game.from(game.events)
        assertEquals(game.state, restored.state)
    }

    @Test
    fun `a restored game reads the roles stored in it, not the current catalog`() {
        val game = startedGame()
        val restored = Game.from(game.events)
        // Каталог собран из события, а не из RoleCatalog.builtIn(): в нём только роли этого стола.
        assertEquals(BuiltInRoles.MAFIA, restored.state.player(seat(1)).roleId)
        assertEquals("Мафия", restored.state.roleOf(seat(1), RoleCatalog.of((game.events.first() as GameEvent.TableSet).roles)).name)
    }

    @Test
    fun `the intro night refuses actions`() {
        val roster = mapOf(BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 2)
        val game = Game(catalog)
        game.apply(
            tableSet(
                roster,
                listOf(Seat(seat(1), "Аня"), Seat(seat(2), "Боря"), Seat(seat(3), "Вика")),
                config(roster, firstNightIsIntro = true),
            )
        )
        game.apply(
            GameEvent.RolesAssigned(
                mapOf(seat(1) to BuiltInRoles.MAFIA, seat(2) to BuiltInRoles.CIVILIAN, seat(3) to BuiltInRoles.CIVILIAN)
            )
        )

        assertFailsWith<IllegalArgumentException> {
            game.commitNight(listOf(NightAction(seat(1), BuiltInRoles.MAFIA, 0, seat(2))))
        }
        // Пустую ночь знакомства свести можно — она и должна быть пустой.
        game.commitNight(emptyList())
        assertEquals(Phase.Day(1), game.state.phase)
    }

    @Test
    fun `a decided game refuses to be played further`() {
        val game = startedGame()
        game.commitNight(listOf(NightAction(seat(1), BuiltInRoles.MAFIA, 0, seat(2))))
        assertEquals(WinState.Won(Faction.BLACK), game.winState())

        // Победа есть, GameFinished ещё нет — фасад не даёт продолжать вслепую.
        assertFailsWith<IllegalStateException> { game.endDay() }

        game.apply(GameEvent.GameFinished(Faction.BLACK))
        assertFailsWith<IllegalStateException> { game.commitNight(emptyList()) }
    }

    @Test
    fun `a day can end without a vote`() {
        val game = startedGame()
        game.commitNight(emptyList())
        assertEquals(Phase.Day(1), game.state.phase)

        game.endDay()
        assertEquals(Phase.Night(2), game.state.phase)
        assertTrue(game.events.last() is GameEvent.DayEnded)
    }

    @Test
    fun `ending a day is refused at night`() {
        val game = startedGame()
        assertFailsWith<IllegalStateException> { game.endDay() }
    }
}
