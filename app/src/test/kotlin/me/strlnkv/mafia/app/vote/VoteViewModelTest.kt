package me.strlnkv.mafia.app.vote

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.data.GameArchive
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.FakeArchive
import me.strlnkv.mafia.app.GameSession
import me.strlnkv.mafia.app.VoteDraftStore
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.GameEvent
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.Phase
import me.strlnkv.mafia.engine.RemovalReason
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import me.strlnkv.mafia.engine.VoteEnd
import me.strlnkv.mafia.engine.VoteStep
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VoteViewModelTest {

    private val catalog = RoleCatalog.builtIn()

    // Words read from values-ru/ by key, and a shadow
    // `VoteViewModel` keeping every existing one-argument call site unchanged — the same
    // shape AbilityTextTest's `roleBriefing(role, catalog)` already draws.
    private val controllerWords = VoteControllerWords(
        closed = AppSourceTree.russianString("vote_error_closed"),
        inputLocked = AppSourceTree.russianString("vote_error_input_locked"),
        notCountable = AppSourceTree.russianString("vote_error_not_countable"),
        voterNotAlive = AppSourceTree.russianString("vote_error_voter_not_alive"),
        voterAlreadyCast = AppSourceTree.russianString("vote_error_voter_already_cast"),
        notStanding = AppSourceTree.russianString("vote_error_not_standing"),
        roundByName = AppSourceTree.russianString("vote_error_round_by_name"),
        negativeHands = AppSourceTree.russianString("vote_error_negative_hands"),
        handsExceedAlive = AppSourceTree.russianString("vote_error_hands_exceed_alive"),
        alreadyFinished = AppSourceTree.russianString("vote_error_already_finished"),
        awaitingRaiseAll = AppSourceTree.russianString("vote_error_awaiting_raise_all"),
        raiseAllNotAsked = AppSourceTree.russianString("vote_error_raise_all_not_asked"),
        skipNotOffered = AppSourceTree.russianString("vote_error_skip_not_offered"),
        skipStrangers = AppSourceTree.russianString("vote_error_skip_strangers"),
    )
    private val words = VoteViewModelWords(
        dayOnly = AppSourceTree.russianString("vote_view_model_day_only"),
        alreadyCommitted = AppSourceTree.russianString("vote_view_model_already_committed"),
        notDecided = AppSourceTree.russianString("vote_view_model_not_decided"),
        controller = controllerWords,
    )

    private fun VoteViewModel(session: GameSession) = VoteViewModel(session, words)

    private val roster = mapOf(BuiltInRoles.MAFIA to 2, BuiltInRoles.CIVILIAN to 5)

    private val bySeat = (1..7).associate { seat ->
        SeatNo(seat) to if (seat <= 2) BuiltInRoles.MAFIA else BuiltInRoles.CIVILIAN
    }

    /** Партия, доведённая до первого дня: ночь свели пустой, никто не погиб. */
    private suspend fun session(
        raiseAllOnTie: Boolean = true,
        skipVoteOnMajority: Boolean = false,
        lawyerClient: SeatNo? = null,
    ): GameSession {
        val archive = FakeArchive()
        val game = Game(catalog)
        val lawyer = SeatNo(1)
        val roles = if (lawyerClient == null) bySeat else bySeat + (lawyer to BuiltInRoles.LAWYER)
        val counts = roles.values.groupingBy { it }.eachCount()
        game.start(
            TableConfig(
                counts,
                raiseAllOnTie = raiseAllOnTie,
                skipVoteOnMajority = skipVoteOnMajority,
                firstNightIsIntro = lawyerClient == null,
            ),
            roles.keys.sortedBy { it.value }.map { Seat(it, "И${it.value}") },
            counts.keys.map(catalog::role),
        )
        game.assignRoles(roles)
        archive.create("g1", startedAt = 0L)
        val session = GameSession("g1", game, catalog, archive)
        session.commitNight(
            lawyerClient?.let { listOf(NightAction(lawyer, BuiltInRoles.LAWYER, 0, it)) }.orEmpty(),
        )
        return session
    }

    private suspend fun reopened(s: GameSession, archive: FakeArchive = FakeArchive()): GameSession {
        archive.create(s.id, 0L, Game.from(s.events))
        return assertNotNull(GameSession.restore(s.id, archive))
    }

    @Test
    fun `live and restored nights replay the same vote or skip without retaining hands`() = runTest {
        for (skip in listOf(false, true)) {
            val live = session(skipVoteOnMajority = true)
            val day = live.state.value
            val vm = VoteViewModel(live)
            if (skip) {
                vm.putSkipToTheCity(vm.ui.alive.toSet())
            } else {
                vm.setVoters(SeatNo(7), setOf(SeatNo(1), SeatNo(2)))
                vm.finishRound()
            }
            vm.commit()
            val archive = FakeArchive()
            val restored = reopened(live, archive)
            val replay = assertNotNull(restored.voteToReplay())
            assertEquals(vm.day, replay.day)
            assertFalse(live.replayVote(replay))
            vm.cancel()
            assertTrue(restored.replayVote(replay))
            assertEquals(day, restored.state.value)
            assertEquals(live.events, archive.loadEvents(live.id))
            assertEquals(vm.ui, VoteViewModel(restored).ui)
            assertFalse(restored.replayVote(replay))
            assertNull(restored.voteToReplay())
        }
    }

    @Test
    fun `an obsolete replay cannot undo a different move or a later vote on the same day`() = runTest {
        val s = session()
        assertNull(s.voteToReplay())
        val vm = VoteViewModel(s)
        vm.finishRound()
        vm.commit()
        val old = assertNotNull(s.voteToReplay())
        vm.cancel()
        vm.finishRound()
        vm.commit()
        assertFalse(s.replayVote(old))
        val current = assertNotNull(s.voteToReplay())
        s.commitNight(emptyList())
        val before = s.events
        assertNull(s.voteToReplay())
        assertFalse(s.replayVote(current))
        assertEquals(before, s.events)
    }

    @Test
    fun `the introduction and a day ended without a ballot offer no vote replay`() = runTest {
        val s = session()
        s.undo()
        assertNull(s.voteToReplay())
        s.commitNight(emptyList())
        s.endDay()
        assertNull(reopened(s).voteToReplay())
    }

    @Test
    fun `a vote must follow its own day and still be the last event`() = runTest {
        val s = session()
        val vm = VoteViewModel(s)
        vm.finishRound()
        vm.commit()
        val vote = s.events.last() as GameEvent.VoteResolved
        val malformed = Game.from(s.events.dropLast(1) + vote.copy(day = vote.day + 1))
        assertNull(GameSession(s.id, malformed, catalog, FakeArchive()).voteToReplay())
        val pending = assertNotNull(s.voteToReplay())
        s.removePlayer(SeatNo(7), RemovalReason.LEFT_TABLE)
        val before = s.events
        assertNull(s.voteToReplay())
        assertFalse(s.replayVote(pending))
        assertEquals(before, s.events)
    }

    @Test
    fun `a second tap during replay cannot undo an additional event`() = runTest {
        val s = session(skipVoteOnMajority = true)
        val day = s.events
        s.skipVote(s.state.value.alivePlayers.size)
        val archive = FakeArchive()
        archive.create(s.id, 0L, Game.from(s.events))
        val entered = CompletableDeferred<Unit>()
        val proceed = CompletableDeferred<Unit>()
        val slow = object : GameArchive by archive {
            override suspend fun save(id: String, game: Game, finishedAt: Long?) {
                entered.complete(Unit)
                proceed.await()
                archive.save(id, game, finishedAt)
            }
        }
        val live = assertNotNull(GameSession.restore(s.id, slow))
        val pending = assertNotNull(live.voteToReplay())
        val first = async { live.replayVote(pending) }
        entered.await()
        val second = async { live.replayVote(pending) }
        assertEquals(s.events, live.events)
        proceed.complete(Unit)
        assertTrue(first.await())
        assertFalse(second.await())
        assertEquals(day, live.events)
        assertEquals(day, archive.loadEvents(s.id))
    }

    @Test
    fun `a failed replay stays on the archived night and retries exactly once`() = runTest {
        val s = session()
        val day = s.events
        val vm = VoteViewModel(s)
        vm.finishRound()
        vm.commit()
        val archive = FakeArchive()
        val restored = reopened(s, archive)
        val pending = assertNotNull(restored.voteToReplay())
        archive.failOnSave = true
        assertFailsWith<IllegalStateException> { restored.replayVote(pending) }
        val cold = assertNotNull(GameSession.restore(s.id, archive))
        assertEquals(cold.state.value, restored.state.value)
        assertEquals(s.events, restored.events)
        assertEquals(s.events, cold.events)
        assertNotNull(cold.voteToReplay())
        archive.failOnSave = false
        assertTrue(restored.replayVote(pending))
        assertFalse(restored.replayVote(pending))
        assertEquals(day, restored.events)
        assertEquals(day, assertNotNull(GameSession.restore(s.id, archive)).events)
    }

    @Test
    fun `a cancelled skip replay leaves the night intact for a cold retry`() = runTest {
        val s = session(skipVoteOnMajority = true)
        val day = s.events
        s.skipVote(s.state.value.alivePlayers.size)
        val archive = FakeArchive()
        archive.create(s.id, 0L, Game.from(s.events))
        val cancelled = object : GameArchive by archive {
            override suspend fun save(id: String, game: Game, finishedAt: Long?) {
                assertEquals(day, game.events)
                throw CancellationException("before write")
            }
        }
        val live = assertNotNull(GameSession.restore(s.id, cancelled))
        val pending = assertNotNull(live.voteToReplay())
        assertFailsWith<CancellationException> { live.replayVote(pending) }
        val cold = assertNotNull(GameSession.restore(s.id, archive))
        assertEquals(cold.state.value, live.state.value)
        assertEquals(s.events, live.events)
        assertFalse(cold.replayVote(pending))
        assertTrue(cold.replayVote(assertNotNull(cold.voteToReplay())))
        assertEquals(day, archive.loadEvents(s.id))
        assertNull(cold.voteToReplay())
    }

    @Test
    fun `a rejected replacement preserves every ballot and undo order`() = runTest {
        val vm = VoteViewModel(session())
        vm.setVoters(SeatNo(1), setOf(SeatNo(3)))
        vm.setVoters(SeatNo(2), setOf(SeatNo(4)))
        val before = vm.ui.ballots.toList()
        assertFailsWith<IllegalStateException> {
            vm.setVoters(SeatNo(1), linkedSetOf(SeatNo(5), SeatNo(4)))
        }
        assertEquals(before, vm.controller.ballots.toList())
        assertEquals(before, vm.ui.ballots.toList())
    }

    @Test
    fun `counted hands cannot overflow the table limit`() = runTest {
        val vm = VoteViewModel(session())
        vm.setByCount(true)
        vm.setVotes(SeatNo(1), 1)
        val before = vm.controller.countedBallots
        assertFailsWith<IllegalArgumentException> { vm.setVotes(SeatNo(2), Int.MAX_VALUE) }
        assertEquals(before, vm.controller.countedBallots)
    }

    @Test
    fun `named ballots cannot hide in a counted round`() = runTest {
        val vm = VoteViewModel(session())
        vm.setByCount(true)
        vm.setVotes(SeatNo(1), 1)
        assertFailsWith<IllegalStateException> { vm.setVoters(SeatNo(2), setOf(SeatNo(3))) }
        assertTrue(vm.controller.ballots.isEmpty())
    }

    @Test
    fun `the vote knows which day it is`() = runTest {
        val vm = VoteViewModel(session())

        assertEquals(1, vm.day)
        assertEquals(7, vm.ui.alive.size)
    }

    @Test
    fun `a vote outside a day is a loud error, not a silent empty screen`() = runTest {
        val archive = FakeArchive()
        val game = Game(catalog)
        game.start(TableConfig(roster), bySeat.keys.sortedBy { it.value }.map { Seat(it, "И${it.value}") }, roster.keys.map(catalog::role))
        game.assignRoles(bySeat)
        archive.create("g1", startedAt = 0L)

        assertFailsWith<IllegalStateException> { VoteViewModel(GameSession("g1", game, catalog, archive)) }
    }

    /**
     * `MafiaApp.kt` wires the "finish round" and "raise all" buttons straight to these two
     * methods, not through `move`: a second tap — the control's disabled state lags the
     * redraw that would show it — used to reach `VoteController.finishRound` after the round
     * was already decided and kill the game with an `IllegalStateException`. The answer has
     * to live here, in the model, and not only in a dimmed button.
     */
    @Test
    fun `a repeated tap on finish round does not crash the game`() = runTest {
        val vm = VoteViewModel(session())
        vm.setVoters(SeatNo(7), setOf(SeatNo(1), SeatNo(2), SeatNo(3)))
        val first = vm.finishRound()

        val second = vm.finishRound()

        assertEquals(first, second, "a repeated tap did not answer with the same step")
        assertTrue(vm.ui.finished)
    }

    @Test
    fun `a repeated tap on the raise-all answer does not crash the game`() = runTest {
        val s = session(raiseAllOnTie = true)
        val vm = VoteViewModel(s)
        vm.setVoters(SeatNo(6), setOf(SeatNo(1)))
        vm.setVoters(SeatNo(7), setOf(SeatNo(2)))
        vm.finishRound()
        vm.setVoters(SeatNo(6), setOf(SeatNo(1)))
        vm.setVoters(SeatNo(7), setOf(SeatNo(2)))
        vm.finishRound()
        val first = vm.answerRaiseAll(false)

        val second = vm.answerRaiseAll(true)

        assertEquals(first, second, "the second answer replayed the question instead of repeating the first answer")
        assertEquals(false, vm.controller.raiseAllAnswer)
    }

    @Test
    fun `committing the vote hands the played rounds to the game`() = runTest {
        val s = session()
        val vm = VoteViewModel(s)
        vm.setVoters(SeatNo(7), setOf(SeatNo(1), SeatNo(2), SeatNo(3)))
        vm.finishRound()

        vm.commit()

        assertFalse(s.state.value.player(SeatNo(7)).alive, "изгнанный уходит из партии")
        assertEquals(Phase.Night(2), s.state.value.phase)
    }

    @Test
    fun `committing carries the raise-all answer, so both leaders go`() = runTest {
        val s = session(raiseAllOnTie = true)
        val vm = VoteViewModel(s)
        vm.setVoters(SeatNo(6), setOf(SeatNo(1)))
        vm.setVoters(SeatNo(7), setOf(SeatNo(2)))
        vm.finishRound()
        vm.setVoters(SeatNo(6), setOf(SeatNo(1)))
        vm.setVoters(SeatNo(7), setOf(SeatNo(2)))
        vm.finishRound()
        vm.answerRaiseAll(true)

        vm.commit()

        assertFalse(s.state.value.player(SeatNo(6)).alive)
        assertFalse(s.state.value.player(SeatNo(7)).alive)
    }

    @Test
    fun `after two ties a yes answer eliminates only the unprotected leader`() = runTest {
        val protected = SeatNo(6)
        val exposed = SeatNo(7)
        val session = session(lawyerClient = protected)
        val vm = repeatedTie(session, protected, exposed)

        assertEquals(VoteStep.Decided(listOf(exposed), VoteEnd.ELIMINATED), vm.answerRaiseAll(true))
        vm.commit()

        assertTrue(session.state.value.player(protected).alive)
        assertFalse(session.state.value.player(exposed).alive)
        val recorded = session.events.last() as GameEvent.VoteResolved
        assertEquals(true, recorded.raiseAllAnswer)
        assertEquals(listOf(exposed), recorded.eliminated)
    }

    @Test
    fun `after two ties a no answer stays a town refusal with a protected leader`() = runTest {
        val protected = SeatNo(6)
        val exposed = SeatNo(7)
        val session = session(lawyerClient = protected)
        val vm = repeatedTie(session, protected, exposed)
        val expected = VoteStep.Decided(emptyList(), VoteEnd.TIE_UNRESOLVED)

        assertEquals(expected, vm.answerRaiseAll(false))
        assertEquals<VoteOutcome?>(VoteOutcome.Decided(expected), vm.ui.outcome)
        vm.commit()

        assertTrue(session.state.value.player(protected).alive)
        assertTrue(session.state.value.player(exposed).alive)
        val recorded = session.events.last() as GameEvent.VoteResolved
        assertEquals(false, recorded.raiseAllAnswer)
        assertTrue(recorded.eliminated.isEmpty())
    }

    private fun repeatedTie(session: GameSession, protected: SeatNo, exposed: SeatNo): VoteViewModel {
        assertEquals(setOf(protected), session.state.value.voteProtected)
        val vm = VoteViewModel(session)
        val candidates = listOf(protected, exposed)
        repeat(2) { round ->
            vm.setVoters(protected, setOf(SeatNo(1)))
            vm.setVoters(exposed, setOf(SeatNo(2)))
            val expected = if (round == 0) VoteStep.Runoff(candidates) else VoteStep.RaiseAll(candidates)
            assertEquals<VoteStep?>(expected, vm.finishRound())
        }
        return vm
    }

    @Test
    fun `a whole show of hands is entered at once and shows up in the round`() = runTest {
        val vm = VoteViewModel(session())

        vm.setVoters(candidate = SeatNo(7), voters = setOf(SeatNo(1), SeatNo(2), SeatNo(3)))

        assertEquals(3, vm.ui.tally[SeatNo(7)])
        assertEquals(listOf(SeatNo(1), SeatNo(2), SeatNo(3)), vm.ui.votersFor(SeatNo(7)))
        assertEquals(listOf(4, 5, 6, 7).map { SeatNo(it) }, vm.ui.remainingVoters)
    }

    @Test
    fun `taking a hand out of the list gives that voter back`() = runTest {
        val vm = VoteViewModel(session())
        vm.setVoters(SeatNo(7), setOf(SeatNo(1), SeatNo(2)))

        vm.setVoters(SeatNo(7), setOf(SeatNo(2)))

        assertEquals(1, vm.ui.tally[SeatNo(7)])
        assertTrue(SeatNo(1) in vm.ui.remainingVoters)
    }

    @Test
    fun `the round the screen reads follows every step of the vote`() = runTest {
        val vm = VoteViewModel(session())
        vm.setVoters(SeatNo(6), setOf(SeatNo(1)))
        vm.setVoters(SeatNo(7), setOf(SeatNo(2)))

        vm.finishRound()

        assertTrue(vm.ui.runoff)
        assertEquals(2, vm.ui.round)
        assertEquals(listOf(SeatNo(6), SeatNo(7)), vm.ui.standing)
        assertTrue(vm.ui.ballots.isEmpty())

        vm.setVoters(SeatNo(6), setOf(SeatNo(1)))
        vm.setVoters(SeatNo(7), setOf(SeatNo(2)))
        vm.finishRound()

        assertEquals(listOf(SeatNo(6), SeatNo(7)), vm.ui.raiseAllCandidates)

        vm.answerRaiseAll(false)

        assertEquals(VoteEnd.TIE_UNRESOLVED, vm.ui.result?.reason)
    }

    @Test
    fun `a changed game state rebuilds the controller instead of being fed to it`() = runTest {
        val s = session()
        val vm = VoteViewModel(s)
        val before = vm.controller
        vm.setVoters(SeatNo(7), setOf(SeatNo(1)))

        s.removePlayer(SeatNo(5), RemovalReason.HOST_DECISION)
        val rebuilt = vm.syncToGame()

        assertTrue(rebuilt)
        assertNotSame(before, vm.controller)
        assertTrue(vm.ui.ballots.isEmpty(), "круг начинается заново от нового состояния")
        assertFalse(SeatNo(5) in vm.ui.alive, "выбывший больше не голосует и не стоит")
    }

    @Test
    fun `an unchanged game state leaves the round alone`() = runTest {
        val s = session()
        val vm = VoteViewModel(s)
        val before = vm.controller
        vm.setVoters(SeatNo(7), setOf(SeatNo(1)))

        assertFalse(vm.syncToGame())
        assertEquals(before, vm.controller)
        assertEquals(mapOf(SeatNo(1) to SeatNo(7)), vm.ui.ballots)
    }

    @Test
    fun `the skip stays off the screen unless the table enabled it`() = runTest {
        assertFalse(VoteViewModel(session(skipVoteOnMajority = false)).ui.skipOffered)
        assertTrue(VoteViewModel(session(skipVoteOnMajority = true)).ui.skipOffered)
    }

    @Test
    fun `a skip that misses leaves the round where it stood`() = runTest {
        val s = session(skipVoteOnMajority = true)
        val vm = VoteViewModel(s)
        vm.setVoters(SeatNo(7), setOf(SeatNo(1), SeatNo(2)))

        val carried = vm.putSkipToTheCity(setOf(SeatNo(1), SeatNo(2), SeatNo(3)))

        assertFalse(carried, "трое из семерых — не большинство")
        assertFalse(vm.ui.finished)
        assertEquals(2, vm.ui.tally[SeatNo(7)], "бюллетени круга целы")
        assertEquals(Phase.Day(1), s.state.value.phase, "в партии ничего не записано")
    }

    @Test
    fun `a carried skip closes the day with its own event, nobody eliminated`() = runTest {
        val s = session(skipVoteOnMajority = true)
        val vm = VoteViewModel(s)

        assertTrue(vm.putSkipToTheCity((1..4).map(::SeatNo).toSet()))
        assertEquals(VoteOutcome.Skipped(votesFor = 4), vm.ui.outcome)

        vm.commit()

        assertEquals(7, s.state.value.alivePlayers.size, "никто не уходит")
        assertEquals(Phase.Night(2), s.state.value.phase)
        val skipped = s.events.filterIsInstance<GameEvent.VoteSkipped>().single()
        assertEquals(4, skipped.votesFor)
        assertTrue(
            s.events.none { it is GameEvent.VoteResolved },
            "«город отказался» не пишется голосованием с пустым результатом",
        )
    }

    @Test
    fun `taking a resolved vote back returns the day and the round`() = runTest {
        val s = session()
        val vm = VoteViewModel(s)
        vm.setVoters(SeatNo(7), setOf(SeatNo(1), SeatNo(2), SeatNo(3)))
        vm.finishRound()
        vm.commit()

        vm.cancel()

        assertEquals(Phase.Day(1), s.state.value.phase, "партия вернулась в день")
        assertTrue(s.events.none { it is GameEvent.VoteResolved }, "событие голосования снято")
        assertTrue(s.state.value.player(SeatNo(7)).alive, "изгнанный снова жив")
        assertFalse(vm.ui.finished, "экран собирает круг заново")
        assertTrue(vm.ui.ballots.isEmpty())
        assertEquals(1, vm.ui.round)
    }

    @Test
    fun `taking a skipped vote back returns the day and the round`() = runTest {
        val s = session(skipVoteOnMajority = true)
        val vm = VoteViewModel(s)
        vm.putSkipToTheCity((1..4).map(::SeatNo).toSet())
        vm.commit()

        vm.cancel()

        assertEquals(Phase.Day(1), s.state.value.phase, "партия вернулась в день")
        assertTrue(s.events.none { it is GameEvent.VoteSkipped }, "событие отказа снято")
        assertFalse(vm.ui.finished, "экран собирает круг заново")
        assertEquals(1, vm.ui.round)
    }

    @Test
    fun `a vote taken back can be held again`() = runTest {
        val s = session()
        val vm = VoteViewModel(s)
        vm.setVoters(SeatNo(7), setOf(SeatNo(1), SeatNo(2), SeatNo(3)))
        vm.finishRound()
        vm.commit()
        vm.cancel()

        vm.setVoters(SeatNo(6), setOf(SeatNo(1), SeatNo(2), SeatNo(3)))
        vm.finishRound()
        vm.commit()

        assertTrue(s.state.value.player(SeatNo(7)).alive, "ошибочный подсчёт не остался в партии")
        assertFalse(s.state.value.player(SeatNo(6)).alive, "уходит тот, кого назвал второй подсчёт")
    }

    /**
     * Настоящий случай отмены — не «передумал на экране», а **записал неверный подсчёт
     * и ушёл в ночь**: ошибку за столом замечают через минуту, когда ведущий уже в мастере.
     * Модель того дня к этому времени жива только затем, чтобы её было чем снять, и мастер
     * ночи спрашивает у неё ровно [VoteViewModel.committed].
     */
    @Test
    fun `a vote already recorded is offered back from the night that followed it`() = runTest {
        val s = session()
        val vm = VoteViewModel(s)
        vm.setVoters(SeatNo(7), setOf(SeatNo(1), SeatNo(2), SeatNo(3)))
        vm.finishRound()
        vm.commit()

        assertTrue(vm.committed, "по этому флагу мастер ночи и решает, предлагать ли отмену")
        assertEquals(Phase.Night(2), s.state.value.phase, "ведущий уже ушёл в ночь")

        vm.cancel()

        assertEquals(Phase.Day(1), s.state.value.phase, "партия вернулась в тот же день")
        assertTrue(s.state.value.player(SeatNo(7)).alive, "уведённый снова за столом")
        assertTrue(s.events.none { it is GameEvent.VoteResolved }, "событие снято")
        assertFalse(vm.committed, "снимать больше нечего — второй отмены ночь не предложит")
    }

    /**
     * Отказ города — **другое событие** (`VoteSkipped`, не `VoteResolved`), и починить один
     * путь, забыв второй, ничего не стоит. Отсюда та же проверка целиком для отказа.
     */
    @Test
    fun `a skip already recorded comes back from the night the same way`() = runTest {
        val s = session(skipVoteOnMajority = true)
        val vm = VoteViewModel(s)
        vm.putSkipToTheCity((1..4).map(::SeatNo).toSet())
        vm.commit()

        assertTrue(vm.committed)
        assertEquals(Phase.Night(2), s.state.value.phase, "ведущий уже ушёл в ночь")

        vm.cancel()

        assertEquals(Phase.Day(1), s.state.value.phase, "партия вернулась в тот же день")
        assertTrue(s.events.none { it is GameEvent.VoteSkipped }, "событие отказа снято")
        assertFalse(vm.committed)
    }

    /**
     * И день, снятый из ночи, снова годится в дело: ошибочный подсчёт в партии не остаётся,
     * а на его месте оказывается тот, который ведущий записал вторым.
     */
    @Test
    fun `a day taken back from the night is voted again from scratch`() = runTest {
        val s = session(skipVoteOnMajority = true)
        val vm = VoteViewModel(s)
        vm.putSkipToTheCity((1..4).map(::SeatNo).toSet())
        vm.commit()
        vm.cancel()

        vm.setVoters(SeatNo(7), setOf(SeatNo(1), SeatNo(2), SeatNo(3)))
        vm.finishRound()
        vm.commit()

        assertTrue(s.events.none { it is GameEvent.VoteSkipped }, "ошибочный отказ в партии не остался")
        assertFalse(s.state.value.player(SeatNo(7)).alive, "уходит тот, кого назвал второй подсчёт")
        assertEquals(Phase.Night(2), s.state.value.phase)
    }

    @Test
    fun `taking back a vote that was never committed leaves the game untouched`() = runTest {
        val s = session()
        val vm = VoteViewModel(s)
        vm.setVoters(SeatNo(7), setOf(SeatNo(1), SeatNo(2), SeatNo(3)))
        vm.finishRound()
        val eventsBefore = s.events

        vm.cancel()

        assertEquals(eventsBefore, s.events, "в партии ничего не записано, снимать нечего")
        assertEquals(Phase.Day(1), s.state.value.phase)
        assertFalse(vm.ui.finished)
        assertTrue(vm.ui.ballots.isEmpty())
    }

    @Test
    fun `undoing a skip brings the day back`() = runTest {
        val s = session(skipVoteOnMajority = true)
        val vm = VoteViewModel(s)
        vm.putSkipToTheCity((1..4).map(::SeatNo).toSet())
        vm.commit()

        s.undo()

        assertEquals(Phase.Day(1), s.state.value.phase)
        assertTrue(s.events.none { it is GameEvent.VoteSkipped })
    }
    /**
     * **«Отменить голос» снимает ровно одну руку и ровно ту, что записана последней.**
     *
     * Экран делает это тем же `setVoters`, каким руки и отмечались, — второго пути записи
     * голоса в круг нет. Проверка повторяет его вычисление: последний бюллетень, список
     * его кандидата без этого места.
     */
    @Test
    fun `the last hand recorded is the one the undo takes back`() = runTest {
        val vm = VoteViewModel(session())

        vm.setVoters(SeatNo(3), setOf(SeatNo(1), SeatNo(2)))
        vm.setVoters(SeatNo(4), setOf(SeatNo(5)))

        val last = checkNotNull(vm.ui.lastBallot) { "рука есть, а последней нет" }
        assertEquals(SeatNo(5) to SeatNo(4), last)
        assertEquals(3, vm.ui.ballots.size)

        vm.setVoters(last.second, vm.ui.votersFor(last.second).toSet() - last.first)

        assertEquals(2, vm.ui.ballots.size, "снялась не одна рука")
        assertTrue(SeatNo(5) in vm.ui.remainingVoters, "место не вернулось к неголосовавшим")
        assertEquals(mapOf(SeatNo(3) to 2), vm.ui.tally, "снятие задело чужого кандидата")
        assertEquals(SeatNo(2) to SeatNo(3), vm.ui.lastBallot, "последней стала не предыдущая рука")
    }

    /** Пустой круг снимать нечего — кнопки на экране в этот момент и нет. */
    @Test
    fun `an empty round has no last hand to take back`() = runTest {
        val vm = VoteViewModel(session())

        assertEquals(null, vm.ui.lastBallot)
        assertEquals(0, vm.ui.ballots.size)
    }

    /**
     * **Лента кругов обязана помнить, что город уже спрашивали.** Список кандидатов
     * пустеет вместе с ответом, и по нему «спросили и ответили» неотличимо от «не спрашивали»;
     * колонка «Поднимать всех» на экране исхода стояла бы тогда ждущей после того,
     * как её прошли.
     */
    @Test
    fun `the state remembers the city was asked to raise all`() = runTest {
        val vm = VoteViewModel(session())

        assertFalse(vm.ui.raiseAllAsked, "никого ещё не спрашивали")

        vm.setVoters(SeatNo(3), setOf(SeatNo(1)))
        vm.setVoters(SeatNo(4), setOf(SeatNo(2)))
        vm.finishRound()
        vm.setVoters(SeatNo(3), setOf(SeatNo(1)))
        vm.setVoters(SeatNo(4), setOf(SeatNo(2)))
        vm.finishRound()

        assertTrue(vm.ui.awaitingRaiseAll, "равенство второй раз — город спрашивают")
        assertTrue(vm.ui.raiseAllAsked)

        vm.answerRaiseAll(false)

        assertFalse(vm.ui.awaitingRaiseAll, "вопрос закрыт")
        assertTrue(vm.ui.raiseAllAsked, "а то, что его задавали, забывать нельзя")
        assertTrue(vm.ui.finished)
    }

    // --- Inputs the repeat fix was never fed ---

    /**
     * What `MafiaApp` saves of a vote — `Drafts.VoteSnapshot(s.id, vm.day, c.ballotRounds,
     * c.countedRounds, c.ballots, c.countedBallots, c.byCount, c.raiseAllAnswer, c.skipVoters)` —
     * and hands to a fresh model through `restore` when the activity is recreated, through the
     * same encoder and decoder.
     */
    private fun recreated(s: GameSession, vm: VoteViewModel): VoteViewModel {
        val c = vm.controller
        val saved = checkNotNull(
            me.strlnkv.mafia.app.Drafts.decodeVote(
                me.strlnkv.mafia.app.Drafts.encodeVote(
                    me.strlnkv.mafia.app.Drafts.VoteSnapshot(
                        s.id, vm.day, c.ballotRounds, c.countedRounds,
                        c.ballots, c.countedBallots, c.byCount,
                        c.raiseAllAnswer, c.skipVoters,
                    ),
                ),
            ),
        ) { "the vote draft did not decode — the probe looks at nothing" }
        return VoteViewModel(s).also {
            it.restore(
                saved.rounds, saved.roundCounts, saved.current, saved.currentCounts,
                saved.byCount, saved.raiseAllAnswer, saved.skipVoters,
            )
        }
    }

    /**
     * A repeated tap after the vote came back from the saved state answers what the restored vote
     * says. The restored controller is a new object, so an answer kept anywhere but in the replayed
     * rounds would pass every live test and fail here.
     */
    @Test
    fun `a repeated tap after restore answers what the restored vote says`() = runTest {
        val s = session(raiseAllOnTie = true)
        val vm = VoteViewModel(s)
        repeat(2) {
            vm.setVoters(SeatNo(6), setOf(SeatNo(1)))
            vm.setVoters(SeatNo(7), setOf(SeatNo(2)))
            vm.finishRound()
        }
        vm.answerRaiseAll(false)
        assertTrue(vm.ui.finished, "precondition: the city's answer did not close the vote — the probe looks at nothing")

        val back = recreated(s, vm)
        assertEquals(vm.ui, back.ui, "the restored vote is not the vote that was saved")
        back.finishRound()
        back.answerRaiseAll(true)
        back.setVoters(SeatNo(6), setOf(SeatNo(3)))

        assertEquals(vm.ui, back.ui, "a repeated tap after restore changed the restored vote")
        assertEquals(false, back.controller.raiseAllAnswer, "a repeat after restore became the city's answer")
    }

    @Test
    fun `a repeated skip after restore answers that the skip carried`() = runTest {
        val s = session(skipVoteOnMajority = true)
        val vm = VoteViewModel(s)
        val hands = setOf(SeatNo(1), SeatNo(2), SeatNo(3), SeatNo(4))
        assertTrue(vm.putSkipToTheCity(hands), "precondition: four of seven did not carry the skip — the probe looks at nothing")

        val back = recreated(s, vm)
        assertEquals(vm.ui, back.ui, "the restored skip is not the skip that was saved")
        assertTrue(back.putSkipToTheCity(hands), "a repeated skip after restore said the skip did not carry")
        assertEquals(vm.ui, back.ui, "a repeated skip after restore changed the restored vote")
    }

    /**
     * **A double tap on "finish round" at a tie plays the runoff with no hands.** The first tap
     * closes round one and opens the runoff; the second, from the same double tap, finds an open
     * round and closes it empty, and the day is decided `NOBODY_VOTED` before the runoff was drawn.
     * `move`'s busy gate does not stop it: the gated block does not suspend, so the gate is open
     * again before the second tap arrives. Both taps of one double tap are drawn from the same
     * frame, so both name the round that was open then — `tappedRound` below stands in for the
     * button's own captured round (`MafiaApp`'s `roundBeingClosed`), read once, not per tap.
     */
    @Test
    fun `a double tap on finish round at a tie leaves the runoff to be voted`() = runTest {
        val vm = VoteViewModel(session())
        vm.setVoters(SeatNo(6), setOf(SeatNo(1)))
        vm.setVoters(SeatNo(7), setOf(SeatNo(2)))
        val tappedRound = vm.ui.round

        vm.finishRound(tappedRound)
        assertTrue(vm.ui.runoff, "precondition: the tie did not go to a runoff — the probe looks at nothing")
        val runoff = vm.ui
        vm.finishRound(tappedRound)

        assertEquals(runoff, vm.ui, "the second tap of one double tap played the runoff with no hands and decided the day")
    }

    /**
     * **A vote counted by hands does not survive the activity being recreated.** The draft carries
     * named ballots only, and in count mode there are none: a played round comes back as a round
     * nobody raised a hand in, the replay closes it `NOBODY_VOTED`, and the hands of the round under
     * way are gone. A tie that went to a runoff reopens as a day nobody voted in.
     */
    @Test
    fun `a vote counted by hands comes back as it was saved`() = runTest {
        val s = session()
        val vm = VoteViewModel(s)
        vm.setByCount(true)
        vm.setVotes(SeatNo(6), 3)
        vm.setVotes(SeatNo(7), 3)
        vm.finishRound()
        assertTrue(vm.ui.runoff, "precondition: the tie did not go to a runoff — the probe looks at nothing")
        vm.setVotes(SeatNo(6), 2)

        val back = recreated(s, vm)
        back.setByCount(true) // what MafiaApp's input-mode effect runs once the restored screen composes

        assertEquals(vm.ui, back.ui, "the vote counted by hands came back as another vote")
    }

    /**
     * **A foul given during the vote wipes the round.** `MafiaApp` runs `syncToGame` on every change
     * of the game state, and a foul is one — `GameState.fouls` — even when nobody leaves the table,
     * so the model rebuilds its controller and every hand raised so far is gone. The engine's foul
     * list names faults committed during the vote itself, `PULLED_HAND` among them.
     */
    @Test
    fun `a foul given during the vote keeps the hands already raised`() = runTest {
        val s = session()
        val vm = VoteViewModel(s)
        vm.setVoters(SeatNo(7), setOf(SeatNo(1), SeatNo(2)))
        val before = vm.ui

        val removed = s.giveFoul(SeatNo(3), me.strlnkv.mafia.engine.FoulReason.PULLED_HAND)
        assertFalse(removed, "precondition: the foul took the seat off the table — this probe is about one that does not")
        vm.syncToGame()

        assertEquals(before, vm.ui, "a foul that removed nobody changed the vote under way")
    }

    /**
     * The same foul in count mode also drops the input mode: the rebuilt controller starts by name,
     * and the effect that sets the mode is keyed on the host's setting and the round number, neither
     * of which changed, so nothing sets it back.
     */
    @Test
    fun `a foul given during a vote counted by hands keeps the hands and the mode`() = runTest {
        val s = session()
        val vm = VoteViewModel(s)
        vm.setByCount(true)
        vm.setVotes(SeatNo(7), 2)
        val before = vm.ui

        val removed = s.giveFoul(SeatNo(3), me.strlnkv.mafia.engine.FoulReason.PULLED_HAND)
        assertFalse(removed, "precondition: the foul took the seat off the table — this probe is about one that does not")
        vm.syncToGame()

        assertEquals(before, vm.ui, "a foul that removed nobody changed the counted vote under way")
    }

    // --- The drafts and the fouls the second fix was never fed ---

    /**
     * A vote counted by hand that reached the city's question comes back asking it, and a second
     * recreation in a row gives back the same vote again. The runoff test above stops before the
     * question; at the question both played rounds have to replay from their counts.
     */
    @Test
    fun `a vote counted by hands at the city's question comes back asking it, twice in a row`() = runTest {
        val s = session(raiseAllOnTie = true)
        val vm = VoteViewModel(s)
        vm.setByCount(true)
        repeat(2) {
            vm.setVotes(SeatNo(6), 3)
            vm.setVotes(SeatNo(7), 3)
            vm.finishRound()
        }
        assertTrue(vm.ui.awaitingRaiseAll, "precondition: two counted ties did not reach the city's question — the probe looks at nothing")

        val back = recreated(s, recreated(s, vm))

        assertEquals(vm.ui, back.ui, "the counted vote came back as another vote")
        assertEquals(vm.controller.rounds, back.controller.rounds, "the counted rounds came back as other rounds")
        assertEquals(vm.answerRaiseAll(true), back.answerRaiseAll(true), "the same answer decided the restored day differently")
    }

    /**
     * A draft whose mode flag disagrees with its hands: the flag says "by hand" and only a named
     * ballot is there, or the other way round. Nothing in the tree writes one, and the restore
     * replays every hand through the controller's own doors, so what comes back is what those doors
     * take: the round opens in the mode the flag names, with only the hands that mode takes.
     */
    @Test
    fun `a draft whose mode flag disagrees with its hands opens the round in the flag's mode`() = runTest {
        val s = session()

        val countedButNamed = VoteViewModel(s)
        countedButNamed.restore(emptyList(), emptyList(), mapOf(SeatNo(1) to SeatNo(6)), emptyMap(), true, null, null)
        assertTrue(countedButNamed.ui.byCount, "the flag said by hand and the round opened by name")
        assertEquals(emptyMap(), countedButNamed.ui.ballots, "a named ballot came back into a round counted by hand")

        val namedButCounted = VoteViewModel(s)
        namedButCounted.restore(emptyList(), emptyList(), emptyMap(), mapOf(SeatNo(6) to 3), false, null, null)
        assertFalse(namedButCounted.ui.byCount, "the flag said by name and the round opened by hand")
        assertEquals(emptyMap(), namedButCounted.ui.tally, "a raised-hand count came back into a round taken by name")
    }

    /**
     * A forged draft: more rounds than the protocol has, a count past the living, a seat that is not
     * standing, a negative count, a stranger's ballot, an answer to a question nobody asked and a
     * skip at a table that offers none. Each goes to the door that refuses it, so the restore gives
     * back exactly the vote a live one driven through the acceptable hands makes, without a crash.
     */
    @Test
    fun `a forged vote draft restores as the vote its acceptable hands make`() = runTest {
        val s = session(raiseAllOnTie = true)
        val forged = VoteViewModel(s)
        forged.restore(
            rounds = List(4) { emptyMap() },
            roundCounts = listOf(
                mapOf(SeatNo(6) to 3, SeatNo(7) to 3, SeatNo(5) to -1),
                mapOf(SeatNo(6) to 4, SeatNo(1) to 2, SeatNo(7) to 99),
                mapOf(SeatNo(7) to 5),
                mapOf(SeatNo(42) to 1),
            ),
            current = mapOf(SeatNo(42) to SeatNo(6)),
            currentCounts = mapOf(SeatNo(6) to 8),
            byCount = true,
            raiseAllAnswer = true,
            skipVoters = setOf(SeatNo(42)),
        )

        val live = VoteViewModel(s)
        live.setByCount(true)
        live.setVotes(SeatNo(6), 3)
        live.setVotes(SeatNo(7), 3)
        live.finishRound()
        live.setVotes(SeatNo(6), 4)
        live.finishRound()
        assertTrue(live.ui.finished, "precondition: the live runoff did not decide the day — the probe looks at nothing")

        assertEquals(live.ui, forged.ui, "the forged draft restored a vote no live vote reaches")
        assertEquals(live.controller.rounds, forged.controller.rounds, "a forged round reached the resolver")
    }

    /**
     * The neighbour of the foul that removes nobody: a foul that does remove a seat mid-vote. The
     * table changed under the vote, so it starts again from the new table, and a ballot from the
     * seat that left does not survive into the round the host closes.
     */
    @Test
    fun `a foul that removes a voter who already voted starts the vote again without that ballot`() = runTest {
        val s = session()
        val vm = VoteViewModel(s)
        vm.setVoters(SeatNo(7), setOf(SeatNo(1), SeatNo(2), SeatNo(3)))

        val removed = s.giveFoul(SeatNo(3), me.strlnkv.mafia.engine.FoulReason.ABUSE)
        assertTrue(removed, "precondition: the foul did not take the seat off the table — this probe is about one that does")

        assertTrue(vm.syncToGame(), "a foul that removed a voter left the vote as it was")
        assertFalse(SeatNo(3) in vm.ui.alive, "the seat that left still votes")
        assertFalse(SeatNo(3) in vm.ui.ballots, "a ballot from the seat that left survived into the round")
    }

    /**
     * A foul that removes a candidate standing in the runoff. The vote starts again from the new
     * table, and what it hands the facade is a vote the facade takes — a round naming a candidate
     * who has left is refused loudly there (`Game.commitVote`).
     */
    @Test
    fun `a foul that removes a runoff candidate starts the vote again without them`() = runTest {
        val s = session()
        val vm = VoteViewModel(s)
        vm.setVoters(SeatNo(6), setOf(SeatNo(1)))
        vm.setVoters(SeatNo(7), setOf(SeatNo(2)))
        vm.finishRound()
        assertTrue(vm.ui.runoff, "precondition: the tie did not go to a runoff — the probe looks at nothing")

        val removed = s.giveFoul(SeatNo(6), me.strlnkv.mafia.engine.FoulReason.ABUSE)
        assertTrue(removed, "precondition: the foul did not take the seat off the table — this probe is about one that does")

        assertTrue(vm.syncToGame(), "a foul that removed a runoff candidate left the runoff standing")
        assertFalse(SeatNo(6) in vm.ui.standing, "a candidate who has left still stands")
        vm.setVoters(SeatNo(7), setOf(SeatNo(1), SeatNo(2)))
        vm.finishRound()
        vm.commit()
        assertTrue(vm.committed, "the facade did not take the vote rebuilt after the removal")
    }

    private fun draftTest(block: suspend (java.io.File, VoteDraftStore) -> Unit) = runTest {
        val root = kotlin.io.path.createTempDirectory("ballots").toFile()
        try {
            block(root, VoteDraftStore(root))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun phoneRestartKeepsTwoHandsWithoutWritingTheGame() = draftTest { dir, drafts ->
        val s = session()
        val before = s.events
        val vm = VoteViewModel(s)
        vm.setVoters(SeatNo(1), linkedSetOf(SeatNo(3), SeatNo(2)))
        drafts.save(s, vm)
        val restored = VoteDraftStore(dir).open(session(), words)
        assertEquals(vm.ui, restored.ui)
        assertEquals(SeatNo(2) to SeatNo(1), restored.ui.lastBallot)
        assertEquals(before, s.events)
        val raw = dir.listFiles()!!.single().readText()
        assertTrue(s.seats.none { it.name in raw })
        restored.setVoters(SeatNo(1), emptySet())
        drafts.save(s, restored)
        assertTrue(dir.listFiles()!!.isEmpty())
    }

    @Test
    fun emptyCountedRoundKeepsItsDecisionAfterRestart() = draftTest { dir, drafts ->
        val s = session()
        val vm = VoteViewModel(s)
        vm.setByCount(true)
        vm.finishRound()
        assertTrue(vm.ui.finished)
        drafts.save(s, vm)
        assertEquals(vm.ui, VoteDraftStore(dir).open(session(), words).ui)
    }

    @Test
    fun emptyCountedRunoffKeepsTheFirstRoundAfterRestart() = draftTest { dir, drafts ->
        val s = session()
        val vm = VoteViewModel(s)
        vm.setByCount(true)
        vm.setVotes(SeatNo(1), 2)
        vm.setVotes(SeatNo(2), 2)
        vm.finishRound()
        vm.finishRound()
        assertTrue(vm.ui.finished)
        drafts.save(s, vm)
        val restored = VoteDraftStore(dir).open(session(), words)
        assertEquals(vm.ui, restored.ui)
        assertEquals(vm.controller.rounds, restored.controller.rounds)
    }

    @Test
    fun countedRunoffAndDecisionSurviveUntilCommit() = draftTest { dir, drafts ->
        val s = session()
        val vm = VoteViewModel(s)
        vm.setByCount(true)
        vm.setVotes(SeatNo(6), 2)
        vm.setVotes(SeatNo(7), 2)
        vm.finishRound()
        vm.setVotes(SeatNo(6), 3)
        drafts.save(s, vm)
        val resumed = drafts.open(s, words)
        assertEquals(vm.ui, resumed.ui)
        assertEquals(2, resumed.ui.round)
        resumed.finishRound()
        drafts.save(s, resumed)
        val decision = drafts.open(s, words)
        assertEquals(resumed.ui, decision.ui)
        decision.commit()
        drafts.clear(s.id)
        assertTrue(dir.listFiles()!!.isEmpty())
        decision.cancel()
        assertEquals(0, drafts.open(s, words).ui.handsRaised)
    }

    @Test
    fun changedRosterThenUndoCannotReviveDiscardedHands() = draftTest { dir, drafts ->
        val s = session()
        val vm = VoteViewModel(s)
        vm.setVoters(SeatNo(1), setOf(SeatNo(2)))
        drafts.save(s, vm)
        s.removePlayer(SeatNo(5), RemovalReason.HOST_DECISION)
        assertEquals(0, drafts.open(s, words).ui.handsRaised)
        assertTrue(dir.listFiles()!!.isEmpty())
        s.undo()
        assertEquals(0, drafts.open(s, words).ui.handsRaised)
    }

    @Test
    fun rejectCorruptionAndUnboundedRoundsWithoutPartialReplay() = draftTest { dir, drafts ->
        val s = session()
        val vm = VoteViewModel(s)
        vm.setVoters(SeatNo(1), setOf(SeatNo(2)))
        for (extra in listOf("end\u001f2147483647", "c\u001f9\u001f1", "c\u001f2\u001f3", "bad")) {
            drafts.save(s, vm)
            val file = dir.listFiles()!!.single()
            val body = file.readText().substringAfter('\n') + "\n" + extra
            val hash = java.security.MessageDigest.getInstance("SHA-256").digest(body.toByteArray())
                .joinToString("") { "%02x".format(it) }
            file.writeText("$hash\n$body")
            assertEquals(0, drafts.open(s, words).ui.handsRaised)
            assertFalse(file.exists())
        }
        drafts.save(s, vm)
        dir.listFiles()!!.single().appendText("corrupt")
        assertEquals(0, drafts.open(s, words).ui.handsRaised)
    }

    @Test
    fun deletionAndImportDoNotTouchOtherFiles() = draftTest { dir, drafts ->
        val unrelated = dir.resolve("unrelated").apply { writeText("keep") }
        val s = session()
        val vm = VoteViewModel(s)
        vm.setVoters(SeatNo(1), setOf(SeatNo(2)))
        drafts.save(s, vm)
        drafts.clear("../other-game")
        assertEquals(1, drafts.open(s, words).ui.handsRaised)
        drafts.clear(s.id)
        assertEquals(0, drafts.open(s, words).ui.handsRaised)
        drafts.save(s, vm)
        drafts.clearAll()
        assertEquals(listOf(unrelated), dir.listFiles()!!.toList())
    }
}
