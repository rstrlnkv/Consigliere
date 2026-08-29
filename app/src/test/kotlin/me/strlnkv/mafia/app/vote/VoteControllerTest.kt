package me.strlnkv.mafia.app.vote

import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.GameState
import me.strlnkv.mafia.engine.Phase
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import me.strlnkv.mafia.engine.VoteEnd
import me.strlnkv.mafia.engine.VoteStep
import me.strlnkv.mafia.engine.VoteWarning
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class VoteControllerTest {

    private val catalog = RoleCatalog.builtIn()

    private fun state(
        players: List<PlayerState>,
        raiseAllOnTie: Boolean = true,
        voteProtected: Set<SeatNo> = emptySet(),
    ) = GameState(
        config = TableConfig(roster = emptyMap(), raiseAllOnTie = raiseAllOnTie),
        players = players,
        phase = Phase.Vote(1),
        voteProtected = voteProtected,
    )

    private fun civilians(n: Int): List<PlayerState> =
        (1..n).map { PlayerState(SeatNo(it), "И$it", roleId = BuiltInRoles.CIVILIAN) }

    @Test
    fun `the first round starts with all alive standing and nothing voted`() {
        val controller = VoteController(state(civilians(5)), catalog)

        assertEquals(listOf(1, 2, 3, 4, 5).map { SeatNo(it) }, controller.standing)
        assertTrue(controller.tally.isEmpty())
    }

    @Test
    fun `casting votes tallies them by candidate`() {
        val controller = VoteController(state(civilians(5)), catalog)

        controller.castVote(voter = SeatNo(1), target = SeatNo(3))
        controller.castVote(voter = SeatNo(2), target = SeatNo(3))
        controller.castVote(voter = SeatNo(4), target = SeatNo(5))

        assertEquals(mapOf(SeatNo(3) to 2, SeatNo(5) to 1), controller.tally)
    }

    @Test
    fun `a clear leader is decided and eliminated`() {
        val controller = VoteController(state(civilians(5)), catalog)
        controller.castVote(SeatNo(1), SeatNo(3))
        controller.castVote(SeatNo(2), SeatNo(3))
        controller.castVote(SeatNo(4), SeatNo(5))

        val step = controller.finishRound()

        assertEquals(VoteStep.Decided(listOf(SeatNo(3)), VoteEnd.ELIMINATED), step)
        assertTrue(controller.finished)
    }

    @Test
    fun `a tie sends only the leaders into a runoff`() {
        val controller = VoteController(state(civilians(5)), catalog)
        controller.castVote(SeatNo(1), SeatNo(3))
        controller.castVote(SeatNo(2), SeatNo(4))

        val step = controller.finishRound()

        assertEquals(VoteStep.Runoff(listOf(SeatNo(3), SeatNo(4))), step)
        assertEquals(listOf(SeatNo(3), SeatNo(4)), controller.standing)
        assertTrue(controller.tally.isEmpty(), "новый круг начинается с чистого счёта")
    }

    @Test
    fun `a second tie with raise-all enabled asks the city`() {
        val controller = VoteController(state(civilians(5), raiseAllOnTie = true), catalog)
        controller.castVote(SeatNo(1), SeatNo(3))
        controller.castVote(SeatNo(2), SeatNo(4))
        controller.finishRound()

        controller.castVote(SeatNo(1), SeatNo(3))
        controller.castVote(SeatNo(2), SeatNo(4))
        val step = controller.finishRound()

        assertEquals(VoteStep.RaiseAll(listOf(SeatNo(3), SeatNo(4))), step)
        assertTrue(controller.awaitingRaiseAll)
        assertTrue(!controller.finished, "вопрос городу — ещё не решение")
    }

    @Test
    fun `the city declining leaves nobody eliminated with a tie reason`() {
        val controller = VoteController(state(civilians(5), raiseAllOnTie = true), catalog)
        controller.castVote(SeatNo(1), SeatNo(3))
        controller.castVote(SeatNo(2), SeatNo(4))
        controller.finishRound()
        controller.castVote(SeatNo(1), SeatNo(3))
        controller.castVote(SeatNo(2), SeatNo(4))
        controller.finishRound()

        val step = controller.answerRaiseAll(false)

        assertEquals(VoteStep.Decided(emptyList(), VoteEnd.TIE_UNRESOLVED), step)
        assertTrue(controller.finished)
    }

    @Test
    fun `a lawyer's client stays seated with a protected reason, not a tie reason`() {
        val protected = SeatNo(3)
        val controller = VoteController(state(civilians(5), voteProtected = setOf(protected)), catalog)
        controller.castVote(SeatNo(1), protected)
        controller.castVote(SeatNo(2), protected)
        controller.castVote(SeatNo(4), SeatNo(5))

        val step = controller.finishRound()

        assertEquals(VoteStep.Decided(emptyList(), VoteEnd.PROTECTED), step)
        assertTrue(
            step is VoteStep.Decided && step.reason != VoteEnd.TIE_UNRESOLVED,
            "«город не поднял» и «адвокат прикрыл» — разные причины, экран не должен их путать",
        )
    }

    @Test
    fun `too many votes warns but does not block the round`() {
        val controller = VoteController(state(civilians(3)), catalog)
        controller.castVote(SeatNo(1), SeatNo(2))
        controller.castVote(SeatNo(2), SeatNo(3))
        controller.castVote(SeatNo(3), SeatNo(2))
        // Подделываем лишний голос, чтобы поднять сумму выше потолка в три живых.
        controller.castVote(SeatNo(1), SeatNo(2))

        assertTrue(VoteWarning.MoreVotesThanPlayers in controller.warnings())

        val step = controller.finishRound()
        assertTrue(step is VoteStep.Decided, "предупреждение не блокирует подведение круга")
    }

    @Test
    fun `the mayor's vote counts as two, applied when it is cast`() {
        val players = civilians(4) + PlayerState(SeatNo(5), "И5", roleId = BuiltInRoles.MAYOR)
        val controller = VoteController(state(players), catalog)

        controller.castVote(voter = SeatNo(5), target = SeatNo(2))

        assertEquals(2, controller.tally[SeatNo(2)], "голос мэра весит дважды уже в момент ввода")
    }

    @Test
    fun `a third round never reaches the resolver`() {
        val controller = VoteController(state(civilians(5)), catalog)
        controller.castVote(SeatNo(1), SeatNo(3))
        controller.castVote(SeatNo(2), SeatNo(3))
        controller.finishRound()

        assertTrue(controller.finished)
        assertFailsWith<IllegalStateException> { controller.finishRound() }
    }
}
