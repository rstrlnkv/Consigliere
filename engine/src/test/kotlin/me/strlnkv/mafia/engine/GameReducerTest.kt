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
            listOf(tableSet(mapOf(BuiltInRoles.CIVILIAN to 2), listOf(Seat(seat(1), "Аня"), Seat(seat(2), "Боря")))),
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
            blocked = emptySet(),
            absorbed = emptyList(),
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
        val outcome = emptyOutcome().copy(blocked = setOf(seat(1)))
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
            tableSet(mapOf(BuiltInRoles.CIVILIAN to 2), listOf(Seat(seat(1), "Аня"), Seat(seat(2), "Боря"))),
            GameEvent.RolesAssigned(mapOf(seat(1) to BuiltInRoles.MAFIA, seat(2) to BuiltInRoles.CIVILIAN)),
            GameEvent.PlayerRemoved(seat(2), RemovalReason.HOST_DECISION),
        )
        val full = GameReducer.fold(events, catalog)
        val prefix = GameReducer.fold(events.dropLast(1), catalog)

        assertFalse(full.player(seat(2)).alive)
        assertTrue(prefix.player(seat(2)).alive)
        assertEquals(BuiltInRoles.MAFIA, prefix.player(seat(1)).roleId)
        assertEquals(Phase.Night(1), prefix.phase)
    }

    @Test
    fun `spent abilities survive later nights`() {
        val start = gameWith(listOf(BuiltInRoles.GUNMAN, BuiltInRoles.MAFIA, BuiltInRoles.DOCTOR, BuiltInRoles.CIVILIAN))
        val shot = listOf(NightAction(seat(1), BuiltInRoles.GUNMAN, 0, seat(2)))
        val afterFirst = GameReducer.reduce(start, GameEvent.NightResolved(1, shot, emptyOutcome()), catalog)
        val day = GameReducer.reduce(afterFirst, GameEvent.DayEnded(1), catalog)

        val heal = listOf(NightAction(seat(3), BuiltInRoles.DOCTOR, 0, seat(4)))
        val afterSecond = GameReducer.reduce(day, GameEvent.NightResolved(2, heal, emptyOutcome()), catalog)

        assertTrue(0 in afterSecond.player(seat(1)).usedAbilities, "разовая способность не должна возвращаться")
    }

    @Test
    fun `spent immortality stays spent`() {
        val start = gameWith(listOf(BuiltInRoles.IMMORTAL, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN))
        val burned = emptyOutcome().copy(immortalitySpent = setOf(seat(1)))
        val day = GameReducer.reduce(start, GameEvent.NightResolved(1, emptyList(), burned), catalog)
        val night = GameReducer.reduce(day, GameEvent.DayEnded(1), catalog)
        val after = GameReducer.reduce(night, GameEvent.NightResolved(2, emptyList(), emptyOutcome()), catalog)

        assertTrue(after.player(seat(1)).immortalityUsed)
    }

    @Test
    fun `vote protection lasts exactly one day`() {
        val start = gameWith(listOf(BuiltInRoles.LAWYER, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN))
        val guarded = emptyOutcome().copy(voteProtected = setOf(seat(3)))
        val day = GameReducer.reduce(start, GameEvent.NightResolved(1, emptyList(), guarded), catalog)
        assertEquals(setOf(seat(3)), day.voteProtected)

        val night = GameReducer.reduce(day, GameEvent.VoteResolved(1, emptyList(), emptyList()), catalog)
        assertEquals(emptySet(), night.voteProtected)
    }

    @Test
    fun `last night targets are replaced, not merged`() {
        val start = gameWith(listOf(BuiltInRoles.DOCTOR, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN))
        val heal = listOf(NightAction(seat(1), BuiltInRoles.DOCTOR, 0, seat(3)))
        val first = GameReducer.reduce(start, GameEvent.NightResolved(1, heal, emptyOutcome()), catalog)
        val day = GameReducer.reduce(first, GameEvent.DayEnded(1), catalog)
        val second = GameReducer.reduce(day, GameEvent.NightResolved(2, emptyList(), emptyOutcome()), catalog)

        assertEquals(emptyMap(), second.lastNightTargets, "доктор, который не ходил, снова волен лечить кого угодно")
    }

    @Test
    fun `only repeat-barred abilities are recorded as last night targets`() {
        val start = gameWith(listOf(BuiltInRoles.SHERIFF, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN))
        val check = listOf(NightAction(seat(1), BuiltInRoles.SHERIFF, 0, seat(2)))
        val after = GameReducer.reduce(start, GameEvent.NightResolved(1, check, emptyOutcome()), catalog)

        assertEquals(emptyMap(), after.lastNightTargets, "правило про повтор есть только у доктора")
    }

    @Test
    fun `night resolved carries the killer into player state, not just the archive event`() {
        val start = gameWith(listOf(BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN))
        val shot = emptyOutcome().copy(deaths = listOf(Death(seat(2), DeathCause.NIGHT_ATTACK, by = seat(1))))
        val after = GameReducer.reduce(start, GameEvent.NightResolved(1, emptyList(), shot), catalog)

        assertEquals(seat(1), after.player(seat(2)).death?.by)
    }

    @Test
    fun `a player keeps the cause of their first death`() {
        val start = gameWith(listOf(BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN))
        val shot = emptyOutcome().copy(deaths = listOf(Death(seat(2), DeathCause.NIGHT_ATTACK)))
        val afterNight = GameReducer.reduce(start, GameEvent.NightResolved(1, emptyList(), shot), catalog)
        val afterRemoval = GameReducer.reduce(
            afterNight,
            GameEvent.PlayerRemoved(seat(2), RemovalReason.LEFT_TABLE),
            catalog,
        )

        assertEquals(DeathCause.NIGHT_ATTACK, afterRemoval.player(seat(2)).death?.cause)
    }

    @Test
    fun `an action naming an unknown ability is ignored, not fatal`() {
        val start = gameWith(listOf(BuiltInRoles.DOCTOR, BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN))
        val nonsense = listOf(
            NightAction(seat(1), RoleId("ghost"), 0, seat(2)),
            NightAction(seat(2), BuiltInRoles.MAFIA, 7, seat(3)),
        )
        val after = GameReducer.reduce(start, GameEvent.NightResolved(1, nonsense, emptyOutcome()), catalog)

        assertEquals(emptyMap(), after.lastNightTargets)
        assertEquals(Phase.Day(1), after.phase)
    }

    @Test
    fun `day ended advances to the next night with nobody eliminated`() {
        val start = gameWith(listOf(BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN))
        val day = GameReducer.reduce(start, GameEvent.NightResolved(1, emptyList(), emptyOutcome()), catalog)
        val after = GameReducer.reduce(day, GameEvent.DayEnded(1), catalog)

        assertEquals(Phase.Night(2), after.phase)
        assertEquals(3, after.alivePlayers.size)
    }

    @Test
    fun `a skipped vote advances to the next night and drops the lawyer's guard`() {
        // На состояние это совпадает с DayEnded — и проверяется отдельно ровно потому,
        // что ветки живут порознь: снять защиту в одной и забыть в другой слишком легко.
        val start = gameWith(listOf(BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN))
        val guarded = emptyOutcome().copy(voteProtected = setOf(seat(2)))
        val day = GameReducer.reduce(start, GameEvent.NightResolved(1, emptyList(), guarded), catalog)
        assertEquals(setOf(seat(2)), day.voteProtected)

        val after = GameReducer.reduce(day, GameEvent.VoteSkipped(1, votesFor = 2), catalog)

        assertEquals(Phase.Night(2), after.phase)
        assertEquals(3, after.alivePlayers.size)
        assertEquals(emptySet(), after.voteProtected, "защита адвоката живёт ровно один день")
    }

    private fun emptyOutcome() = NightOutcome(
        deaths = emptyList(),
        checks = emptyList(),
        blocked = emptySet(),
        absorbed = emptyList(),
        immortalitySpent = emptySet(),
        voteProtected = emptySet(),
    )
}
