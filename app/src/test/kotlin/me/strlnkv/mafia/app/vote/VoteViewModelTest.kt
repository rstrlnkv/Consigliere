package me.strlnkv.mafia.app.vote

import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.FakeArchive
import me.strlnkv.mafia.app.GameSession
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.GameEvent
import me.strlnkv.mafia.engine.Phase
import me.strlnkv.mafia.engine.RemovalReason
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import me.strlnkv.mafia.engine.VoteEnd
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

class VoteViewModelTest {

    private val catalog = RoleCatalog.builtIn()

    // Task 19, Stage 3: words read from values-ru/strings.xml by key, and a shadow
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
    ): GameSession {
        val archive = FakeArchive()
        val game = Game(catalog)
        game.start(
            TableConfig(
                roster,
                raiseAllOnTie = raiseAllOnTie,
                skipVoteOnMajority = skipVoteOnMajority,
                firstNightIsIntro = true,
            ),
            bySeat.keys.sortedBy { it.value }.map { Seat(it, "И${it.value}") },
            roster.keys.map(catalog::role),
        )
        game.assignRoles(bySeat)
        archive.create("g1", startedAt = 0L)
        val session = GameSession("g1", game, catalog, archive)
        session.commitNight(emptyList())
        return session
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
}