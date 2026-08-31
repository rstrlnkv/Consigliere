package me.strlnkv.mafia.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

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
        assertEquals(
            VoteStep.Decided(listOf(seat(1)), VoteEnd.ELIMINATED),
            VoteResolver.next(table, listOf(round(1 to 3, 2 to 2))),
        )
    }

    @Test
    fun `tie sends the leaders to a runoff`() {
        assertEquals(
            VoteStep.Runoff(listOf(seat(1), seat(2))),
            VoteResolver.next(table, listOf(round(1 to 2, 2 to 2, 3 to 1))),
        )
    }

    @Test
    fun `a runoff can settle it`() {
        // Самый обычный путь: перестрелка, и во втором круге лидер один.
        val rounds = listOf(round(1 to 2, 2 to 2), round(1 to 3, 2 to 1))
        assertEquals(
            VoteStep.Decided(listOf(seat(1)), VoteEnd.ELIMINATED),
            VoteResolver.next(table, rounds),
        )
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
        assertEquals(
            VoteStep.Decided(emptyList(), VoteEnd.TIE_UNRESOLVED),
            VoteResolver.next(strict, rounds),
        )
    }

    @Test
    fun `raise-all yes removes every candidate`() {
        assertEquals(
            VoteStep.Decided(listOf(seat(1), seat(2)), VoteEnd.ELIMINATED),
            VoteResolver.afterRaiseAll(table, listOf(seat(1), seat(2)), raiseAll = true),
        )
    }

    /**
     * Город рук не поднял — **и причина у этого своя**: равенство осталось неразрешённым.
     * Раньше её достраивало приложение по пустому списку и ответу «нет»; теперь правило
     * игры живёт в движке, где ему и место.
     */
    @Test
    fun `raise-all no removes nobody`() {
        assertEquals(
            VoteStep.Decided(emptyList(), VoteEnd.TIE_UNRESOLVED),
            VoteResolver.afterRaiseAll(table, listOf(seat(1), seat(2)), raiseAll = false),
        )
    }

    @Test
    fun `raise-all does not override the lawyer`() {
        val guarded = table.copy(voteProtected = setOf(seat(2)))
        assertEquals(
            VoteStep.Decided(listOf(seat(1)), VoteEnd.ELIMINATED),
            VoteResolver.afterRaiseAll(guarded, listOf(seat(1), seat(2)), raiseAll = true),
        )
    }

    /**
     * **Защита удержала всех, кого назвал город, — и это `PROTECTED`, а не «ничья».**
     * Различить эти два исхода по пустому списку нельзя, и раньше их различало приложение.
     */
    @Test
    fun `raise-all yes with everyone guarded is PROTECTED`() {
        val guarded = table.copy(voteProtected = setOf(seat(1), seat(2)))
        assertEquals(
            VoteStep.Decided(emptyList(), VoteEnd.PROTECTED),
            VoteResolver.afterRaiseAll(guarded, listOf(seat(1), seat(2)), raiseAll = true),
        )
    }

    @Test
    fun `vote-protected leader survives and the day says why`() {
        val guarded = table.copy(voteProtected = setOf(seat(1)))
        assertEquals(
            VoteStep.Decided(emptyList(), VoteEnd.PROTECTED),
            VoteResolver.next(guarded, listOf(round(1 to 3, 2 to 2))),
        )
    }

    @Test
    fun `a protected leader survives the runoff too`() {
        // Защиту нельзя вычитать раньше: тайный подзащитный, пропавший из бюллетеня
        // перестрелки, выдал бы адвоката всему столу.
        val guarded = table.copy(voteProtected = setOf(seat(1)))
        val rounds = listOf(round(1 to 2, 2 to 2), round(1 to 3, 2 to 1))
        assertEquals(
            VoteStep.Decided(emptyList(), VoteEnd.PROTECTED),
            VoteResolver.next(guarded, rounds),
        )
    }

    @Test
    fun `a round nobody voted in eliminates nobody`() {
        assertEquals(
            VoteStep.Decided(emptyList(), VoteEnd.NOBODY_VOTED),
            VoteResolver.next(table, listOf(round(1 to 0, 2 to 0))),
        )
    }

    @Test
    fun `votes for a dead seat are ignored`() {
        val afterNight = table.kill(seat(3))
        assertEquals(
            VoteStep.Decided(listOf(seat(1)), VoteEnd.ELIMINATED),
            VoteResolver.next(afterNight, listOf(round(3 to 4, 1 to 2))),
        )
    }

    @Test
    fun `votes for a seat that is not at the table are ignored`() {
        assertEquals(
            VoteStep.Decided(listOf(seat(2)), VoteEnd.ELIMINATED),
            VoteResolver.next(table, listOf(VoteRound(listOf(seat(2)), mapOf(SeatNo(99) to 5, seat(2) to 1)))),
        )
    }

    @Test
    fun `mayor vote counts twice`() {
        val withMayor = gameWith(listOf(
            BuiltInRoles.MAFIA, BuiltInRoles.MAYOR, BuiltInRoles.CIVILIAN,
            BuiltInRoles.CIVILIAN, BuiltInRoles.CIVILIAN))
        assertEquals(2, VoteResolver.weightOf(withMayor, catalog, seat(2)))
        assertEquals(1, VoteResolver.weightOf(withMayor, catalog, seat(3)))
    }

    @Test
    fun `vote count above the living is reported as a warning`() {
        assertEquals(
            listOf(VoteWarning.MoreVotesThanPlayers),
            VoteResolver.warnings(table, catalog, round(1 to 4, 2 to 4)),
        )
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
    fun `a vote for someone outside the round's candidates does not count`() {
        // Первый круг — равенство, лидеры 1 и 2 идут в перестрелку. Во втором круге
        // ведущий по ошибке (или потому что перестрелка — это тап по живым, а не только
        // по лидерам) отмечает голоса и за место 3, которое лидером не было.
        val rounds = listOf(
            round(1 to 2, 2 to 2, 3 to 1),
            VoteRound(candidates = listOf(seat(1), seat(2)), votes = mapOf(seat(1) to 1, seat(2) to 1, seat(3) to 3)),
        )
        // Без фильтра по кандидатам место 3 набрало бы явное большинство и ушло бы —
        // хотя оно не участвовало в перестрелке. С фильтром его голоса не считаются,
        // и второй круг снова оказывается равенством между 1 и 2.
        assertEquals(VoteStep.RaiseAll(listOf(seat(1), seat(2))), VoteResolver.next(table, rounds))
    }

    /** Стол на `alive` живых: один чёрный, остальные мирные. */
    private fun tableOf(alive: Int): GameState =
        gameWith(listOf(BuiltInRoles.MAFIA) + List(alive - 1) { BuiltInRoles.CIVILIAN })

    /** Тот же стол, но место 2 занимает мэр: его голос в круге весит два. */
    private fun tableWithMayorOf(alive: Int): GameState =
        gameWith(listOf(BuiltInRoles.MAFIA, BuiltInRoles.MAYOR) + List(alive - 2) { BuiltInRoles.CIVILIAN })

    @Test
    fun `half the table is not a majority, half plus one is`() {
        val state = tableOf(alive = 6)
        assertFalse(VoteResolver.skipCarries(state, 3))
        assertTrue(VoteResolver.skipCarries(state, 4))
    }

    @Test
    fun `an odd table carries on the smaller half plus one`() {
        // Половина пятерых — два с половиной, и остаток соблазняет округлить вверх.
        // Округлили — и трое из пяти перестают быть большинством, хотя они им являются.
        val state = tableOf(alive = 5)
        assertFalse(VoteResolver.skipCarries(state, 2))
        assertTrue(VoteResolver.skipCarries(state, 3))
    }

    @Test
    fun `the mayor is one head here, not two`() {
        // Порог считается по головам: применит кто-нибудь `weightOf` «для единообразия» —
        // трое с мэром среди них дадут четыре голоса и пропустят день втроём.
        val state = tableWithMayorOf(alive = 6)
        assertFalse(VoteResolver.skipCarries(state, 3))
    }

    @Test
    fun `the dead do not count toward the threshold`() {
        // Порог живой: после ночи стол меньше, и вчерашнее большинство сегодня другое.
        val state = tableOf(alive = 6).kill(listOf(seat(5), seat(6)))
        assertTrue(VoteResolver.skipCarries(state, 3))
    }

    @Test
    fun `asking before the first round is refused`() {
        assertFailsWith<IllegalArgumentException> { VoteResolver.next(table, emptyList()) }
    }

    @Test
    fun `a third round is refused`() {
        // Третьего круга не бывает: «поднимать всех» — это ответ да/нет, а не круг.
        val rounds = listOf(round(1 to 2, 2 to 2), round(1 to 2, 2 to 2), round(1 to 2, 2 to 2))
        assertFailsWith<IllegalArgumentException> { VoteResolver.next(table, rounds) }
    }
}
