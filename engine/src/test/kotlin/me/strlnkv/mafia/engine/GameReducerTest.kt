package me.strlnkv.mafia.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GameReducerTest {

    @Test
    fun `table set creates alive seats without roles`() {
        val state = GameReducer.fold(
            listOf(GameEvent.TableSet(config(mapOf(BuiltInRoles.CIVILIAN to 2)), listOf(Seat(seat(1), "Аня"), Seat(seat(2), "Боря")))),
            catalog,
        )
        assertEquals(2, state.players.size)
        assertEquals("Аня", state.players.first().name)
        assertTrue(state.players.all { it.alive })
        assertNull(state.players.first().roleId)
        assertEquals(Phase.RoleAssignment, state.phase)
    }

    @Test
    fun `roles assigned moves to first night`() {
        val state = gameWith(listOf(BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.SHERIFF))
        assertEquals(BuiltInRoles.MAFIA, state.players.first().roleId)
        assertEquals(Phase.Night(1), state.phase)
    }

    @Test
    fun `player removed by host dies`() {
        val state = gameWith(listOf(BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN)).kill(seat(2))
        assertFalse(state.player(seat(2)).alive)
        assertEquals(DeathCause.HOST_REMOVED, state.player(seat(2)).death?.cause)
    }

    @Test
    fun `night resolved applies deaths and advances phase`() {
        val start = gameWith(listOf(BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN))
        val outcome = NightOutcome(
            deaths = listOf(Death(seat(2), DeathCause.NIGHT_ATTACK)),
            checks = emptyList(),
            blocked = emptyList(),
            saves = emptyList(),
            immortalitySpent = emptySet(),
            voteProtected = emptySet(),
        )
        val after = GameReducer.reduce(start, GameEvent.NightResolved(1, emptyList(), outcome), catalog)
        assertFalse(after.player(seat(2)).alive)
        assertEquals(Phase.Day(1), after.phase)
    }

    @Test
    fun `night resolved records last night targets for repeat-heal rule`() {
        val start = gameWith(listOf(BuiltInRoles.DOCTOR, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN))
        val action = NightAction(seat(1), BuiltInRoles.DOCTOR, abilityIndex = 0, target = seat(3))
        val after = GameReducer.reduce(start, GameEvent.NightResolved(1, listOf(action), emptyOutcome()), catalog)
        assertEquals(seat(3), after.lastNightTargets[seat(1)])
    }

    @Test
    fun `once per game ability is spent even when the action was blocked`() {
        val start = gameWith(listOf(BuiltInRoles.GUNMAN, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN))
        val action = NightAction(seat(1), BuiltInRoles.GUNMAN, abilityIndex = 0, target = seat(2))
        val outcome = emptyOutcome().copy(blocked = listOf(seat(1)))
        val after = GameReducer.reduce(start, GameEvent.NightResolved(1, listOf(action), outcome), catalog)
        assertTrue(0 in after.player(seat(1)).usedAbilities)
    }

    @Test
    fun `vote resolved eliminates and advances to next night`() {
        val start = gameWith(listOf(BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN))
        val day = GameReducer.reduce(start, GameEvent.NightResolved(1, emptyList(), emptyOutcome()), catalog)
        val after = GameReducer.reduce(
            day,
            GameEvent.VoteResolved(1, rounds = emptyList(), eliminated = listOf(seat(3))),
            catalog,
        )
        assertFalse(after.player(seat(3)).alive)
        assertEquals(DeathCause.VOTE, after.player(seat(3)).death?.cause)
        assertEquals(Phase.Night(2), after.phase)
    }

    @Test
    fun `game finished stores the winner`() {
        val start = gameWith(listOf(BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN))
        val after = GameReducer.reduce(start, GameEvent.GameFinished(Faction.BLACK), catalog)
        assertEquals(Faction.BLACK, after.winner)
        assertEquals(Phase.Finished, after.phase)
    }

    @Test
    fun `dropping the last event undoes exactly its effect`() {
        val events = listOf(
            GameEvent.TableSet(config(mapOf(BuiltInRoles.CIVILIAN to 2)), listOf(Seat(seat(1), "Аня"), Seat(seat(2), "Боря"))),
            GameEvent.RolesAssigned(mapOf(seat(1) to BuiltInRoles.MAFIA, seat(2) to BuiltInRoles.CIVILIAN)),
            GameEvent.PlayerRemoved(seat(2), RemovalReason.HOST_DECISION),
        )
        val full = GameReducer.fold(events, catalog)
        val prefix = GameReducer.fold(events.dropLast(1), catalog)

        assertFalse(full.player(seat(2)).alive)
        assertTrue(prefix.player(seat(2)).alive)
        assertEquals(prefix, GameReducer.fold(events.dropLast(1), catalog))
    }

    private fun emptyOutcome() = NightOutcome(
        deaths = emptyList(),
        checks = emptyList(),
        blocked = emptyList(),
        saves = emptyList(),
        immortalitySpent = emptySet(),
        voteProtected = emptySet(),
    )
}
