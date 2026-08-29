package me.strlnkv.mafia.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class VoteResolverTest {

    private val table = gameWith(listOf(
        BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN,
        BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN))

    private fun round(vararg votes: Pair<Int, Int>) = VoteRound(
        candidates = votes.map { seat(it.first) },
        votes = votes.associate { seat(it.first) to it.second },
    )

    @Test
    fun `plain majority eliminates the leader`() {
        val step = VoteResolver.next(table, listOf(round(1 to 3, 2 to 2)))
        assertEquals(VoteStep.Decided(listOf(seat(1))), step)
    }

    @Test
    fun `tie sends the leaders to a runoff`() {
        val step = VoteResolver.next(table, listOf(round(1 to 2, 2 to 2, 3 to 1)))
        assertEquals(VoteStep.Runoff(listOf(seat(1), seat(2))), step)
    }

    @Test
    fun `repeated tie asks the town to raise all`() {
        val rounds = listOf(round(1 to 2, 2 to 2), round(1 to 2, 2 to 2))
        assertEquals(VoteStep.RaiseAll(listOf(seat(1), seat(2))), VoteResolver.next(table, rounds))
    }

    @Test
    fun `repeated tie eliminates nobody when raise-all is off`() {
        val strict = gameWith(listOf(
            BuiltInRoles.MAFIA, BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN,
            BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN),
            table = config(mapOf(BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 4), raiseAllOnTie = false))
        val rounds = listOf(round(1 to 2, 2 to 2), round(1 to 2, 2 to 2))
        assertEquals(VoteStep.Decided(emptyList()), VoteResolver.next(strict, rounds))
    }

    @Test
    fun `raise-all yes removes every candidate`() {
        assertEquals(
            VoteStep.Decided(listOf(seat(1), seat(2))),
            VoteResolver.afterRaiseAll(table, listOf(seat(1), seat(2)), raiseAll = true),
        )
    }

    @Test
    fun `raise-all no removes nobody`() {
        assertEquals(
            VoteStep.Decided(emptyList()),
            VoteResolver.afterRaiseAll(table, listOf(seat(1), seat(2)), raiseAll = false),
        )
    }

    @Test
    fun `raise-all does not override the lawyer`() {
        val guarded = table.copy(voteProtected = setOf(seat(2)))
        assertEquals(
            VoteStep.Decided(listOf(seat(1))),
            VoteResolver.afterRaiseAll(guarded, listOf(seat(1), seat(2)), raiseAll = true),
        )
    }

    @Test
    fun `a third tied round ends the day without an elimination`() {
        val rounds = listOf(round(1 to 2, 2 to 2), round(1 to 2, 2 to 2), round(1 to 2, 2 to 2))
        assertEquals(VoteStep.Decided(emptyList()), VoteResolver.next(table, rounds))
    }

    @Test
    fun `mayor vote counts twice`() {
        val withMayor = gameWith(listOf(
            BuiltInRoles.MAFIA, BuiltInRoles.MAYOR, BuiltInRoles.CIVILIAN,
            BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN))
        assertEquals(2, VoteResolver.weightOf(seat(2), withMayor, catalog))
        assertEquals(1, VoteResolver.weightOf(seat(3), withMayor, catalog))
    }

    @Test
    fun `vote-protected candidate survives elimination`() {
        val protectedTable = table.copy(voteProtected = setOf(seat(1)))
        assertEquals(
            VoteStep.Decided(emptyList()),
            VoteResolver.next(protectedTable, listOf(round(1 to 3, 2 to 2))),
        )
    }

    @Test
    fun `vote count above the living is reported as a warning`() {
        val warnings = VoteResolver.warnings(table, catalog, round(1 to 4, 2 to 4))
        assertEquals(listOf(VoteWarning.MoreVotesThanPlayers), warnings)
    }

    @Test
    fun `a mayor does not trigger the vote-count warning`() {
        // Пятеро живых, один из них мэр: законный потолок шесть, а не пять.
        val withMayor = gameWith(listOf(
            BuiltInRoles.MAFIA, BuiltInRoles.MAYOR, BuiltInRoles.CIVILIAN,
            BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN))
        assertEquals(emptyList(), VoteResolver.warnings(withMayor, catalog, round(1 to 6)))
        assertEquals(
            listOf(VoteWarning.MoreVotesThanPlayers),
            VoteResolver.warnings(withMayor, catalog, round(1 to 7)),
        )
    }

    @Test
    fun `a round nobody voted in eliminates nobody`() {
        assertEquals(VoteStep.Decided(emptyList()), VoteResolver.next(table, listOf(round(1 to 0, 2 to 0))))
    }

    @Test
    fun `asking before the first round is refused`() {
        assertFailsWith<IllegalArgumentException> { VoteResolver.next(table, emptyList()) }
    }
}
