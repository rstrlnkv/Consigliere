package me.strlnkv.mafia.app

import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.app.deal.DealViewModel
import me.strlnkv.mafia.app.deal.DealWords
import me.strlnkv.mafia.app.main.MainViewModel
import me.strlnkv.mafia.app.night.NightPrompt
import me.strlnkv.mafia.app.night.NightViewModel
import me.strlnkv.mafia.app.night.testNightWords
import me.strlnkv.mafia.app.setup.FakeSettingsRepository
import me.strlnkv.mafia.app.setup.SeatViewModel
import me.strlnkv.mafia.app.setup.TableSetupViewModel
import me.strlnkv.mafia.app.vote.VoteControllerWords
import me.strlnkv.mafia.app.vote.VoteViewModel
import me.strlnkv.mafia.app.vote.VoteViewModelWords
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.DealMode
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.GameState
import me.strlnkv.mafia.engine.Phase
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.VoteStep
import me.strlnkv.mafia.engine.WinState
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Партия целиком — от пустого стола до победы, поверх тех же моделей, что держат экраны,
 * и ни одного composable.
 *
 * Отдельные тесты моделей проверяют каждую в своём мирке: `NightViewModelTest` даёт мастеру
 * готовую сессию, `VoteViewModelTest` — готовый день. Расхождения между экранами так не видны:
 * ночь, которая оставляет партию не в том состоянии, какое ждёт голосование, зелена в обоих
 * тестах по отдельности. Здесь модели передают партию друг другу так же, как в `MafiaApp`,
 * и стык проверяется вместе со звеньями.
 *
 * Стол — спортивная десятка (дон, две мафии, шериф, шесть мирных), какой её предлагает
 * `RosterSuggester`. Раздача идёт приложением с фиксированным зерном: расклад воспроизводим,
 * а какие места достались чёрным — тест не выдумывает, а читает из партии ([blacks]/[reds]),
 * и потому не сломается, если `RoleDealer` когда-нибудь начнёт тасовать иначе.
 */
class FullGameTest {

    private val catalog = RoleCatalog.builtIn()

    // Task 19, Stage 3: words read from values-ru/strings.xml by key, the same shape the
    // `DealWords` above already draws.
    private val voteViewModelWords = VoteViewModelWords(
        dayOnly = AppSourceTree.russianString("vote_view_model_day_only"),
        alreadyCommitted = AppSourceTree.russianString("vote_view_model_already_committed"),
        notDecided = AppSourceTree.russianString("vote_view_model_not_decided"),
        controller = VoteControllerWords(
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
        ),
    )

    // Task 19, Stage 3, part C: NightViewModel has no Context either — the same shared fixture
    // NightViewModelTest already draws.
    private val nightViewModelWords = testNightWords()

    /**
     * Зерно раздачи. Фиксированное — не ради конкретного расклада (тест его не знает),
     * а чтобы два прогона одной и той же партии — непрерывный и прерванный — получили
     * один расклад и их можно было сравнить.
     */
    private val dealSeed = 20260830

    private val names = listOf("Аня", "Боря", "Вера", "Гоша", "Дина", "Егор", "Жанна", "Зина", "Игорь", "Костя")

    // ---------------------------------------------------------------- сборка стола

    /**
     * Стол собирается тем же путём, что и на экранах: **рассадка — состав — раздача**,
     * и только потом `Game`. Копия `MafiaApp.onFinish`, ужатая до того, что делает модель.
     *
     * Порядок здесь не косметика: число игроков рождается на рассадке и уезжает в состав
     * стола, а не наоборот. Партия начинается с людей.
     */
    private suspend fun assemble(archive: FakeArchive, id: String): GameSession {
        val settings = FakeSettingsRepository()

        val seating = SeatViewModel.forNewTable(settings)
        assertEquals(10, seating.state.slots.size, "спортивная десятка — стол по умолчанию")
        names.forEachIndexed { index, name -> seating.assignGuest(index, name) }
        assertTrue(seating.state.canProceed, "рассажены все десять")

        val setup = TableSetupViewModel(
            catalog,
            settings,
            playerCount = seating.state.slots.size,
            minPlayersMessage = "placeholder",
        )
        // Ночь знакомства выключена: тесту нужны три настоящие ночи, а не две и пролог.
        setup.setFirstNightIsIntro(false)
        setup.setDealMode(DealMode.APP_DEALS)

        assertEquals(10, setup.state.playerCount, "число игроков приезжает с рассадки")
        assertEquals(
            mapOf(BuiltInRoles.DON to 1, BuiltInRoles.MAFIA to 2, BuiltInRoles.SHERIFF to 1, BuiltInRoles.CIVILIAN to 6),
            setup.state.roster,
            "подсказчик обязан предложить спортивную классику, иначе тест играет не тот стол",
        )
        assertTrue(setup.state.canStart, "состав по умолчанию не должен содержать ошибок")

        val deal = DealViewModel(
            seats = seating.seats(),
            config = setup.tableConfig(),
            catalog = catalog,
            mode = DealMode.APP_DEALS,
            words = DealWords(
                seatTakenWith = AppSourceTree.russianString("deal_seat_taken_with"),
                seatTaken = AppSourceTree.russianString("deal_seat_taken"),
                roleFull = AppSourceTree.russianString("deal_role_full"),
                incompleteManual = AppSourceTree.russianString("deal_incomplete_manual"),
                incompleteApp = AppSourceTree.russianString("deal_incomplete_app"),
                seatUnnamedTemplate = AppSourceTree.russianString("common_seat_unnamed"),
            ),
            random = Random(dealSeed),
        )
        // Раздача приложением закрывается не выдачей роли, а тем, что каждое место её видело.
        deal.state.seats.forEach { deal.markShown(it.no) }
        val bySeat = deal.finish()

        archive.create(id, startedAt = 0L)
        val game = Game(catalog)
        game.start(setup.tableConfig(), seating.seats(), setup.state.roster.keys.map(catalog::role))
        game.assignRoles(bySeat)
        archive.save(id, game, finishedAt = null)

        return GameSession(id, game, catalog, archive)
    }

    private fun seatsOf(state: GameState, faction: Faction): List<SeatNo> = state.players
        .filter { player -> player.roleId?.let { catalog.role(it).faction } == faction }
        .map { it.seat }
        .sortedBy { it.value }

    private fun blacks(session: GameSession) = seatsOf(session.state.value, Faction.BLACK)

    private fun reds(session: GameSession) = seatsOf(session.state.value, Faction.RED)

    private fun aliveSeats(session: GameSession) = session.state.value.alivePlayers.map { it.seat }

    // ---------------------------------------------------------------- ходы

    /**
     * Проходит мастер ночи до конца, не сводя её: коллективный выстрел уходит в [kill],
     * одиночные проверки — в первое допустимое место. Черновик до `commit` в партии не живёт.
     */
    private fun fillNight(vm: NightViewModel, kill: SeatNo) {
        while (!vm.finished) {
            when (val prompt = vm.prompt) {
                is NightPrompt.Collective -> {
                    assertTrue(
                        kill in prompt.allowedTargets,
                        "мафии не дают стрелять в место ${kill.value}, а тест на это рассчитывает",
                    )
                    vm.choose(kill)
                }
                is NightPrompt.Individual -> vm.choose(prompt.allowedTargets.first())
                NightPrompt.Empty, NightPrompt.Done ->
                    error("мастер кончился раньше черновика — шагов больше, чем вопросов")
            }
            vm.next()
        }
    }

    private suspend fun playNight(session: GameSession, kill: SeatNo) {
        val vm = NightViewModel(session, nightViewModelWords)
        fillNight(vm, kill)
        vm.commit()
    }

    /** Голосование единогласно против [out]: все живые, кроме него самого. */
    private suspend fun playVote(session: GameSession, out: SeatNo): VoteStep {
        val vm = VoteViewModel(session, voteViewModelWords)
        val voters = vm.ui.alive.filterNot { it == out }.toSet()
        vm.setVoters(out, voters)

        val step = vm.finishRound()
        assertTrue(step is VoteStep.Decided, "круг с явным большинством решается сразу, а не уходит в перестрелку: $step")
        assertEquals(listOf(out), step.eliminated, "уводят того, против кого голосовали")

        vm.commit()
        return step
    }

    // ---------------------------------------------------------------- партия целиком

    @Test
    fun `a whole game runs from an empty table to a win`() = runTest {
        val archive = FakeArchive()
        val session = assemble(archive, id = "g1")

        assertEquals(Phase.Night(1), session.state.value.phase, "собранный стол стоит первой ночью")
        assertEquals(WinState.Continue, session.winState())

        val blacks = blacks(session)
        val reds = reds(session)
        assertEquals(3, blacks.size, "дон и две мафии")
        assertEquals(7, reds.size, "шериф и шесть мирных")

        // Три ночи мафия забирает по мирному, три дня город уводит по чёрному. На третьем
        // голосовании чёрных не остаётся — это и есть победа красных.
        for (round in 0..2) {
            val night = round + 1
            val day = round + 1

            assertEquals(Phase.Night(night), session.state.value.phase)
            val savesBeforeNight = archive.saves

            playNight(session, kill = reds[round])

            assertEquals(savesBeforeNight + 1, archive.saves, "сведённая ночь обязана доехать до архива")
            assertEquals(Phase.Day(day), session.state.value.phase, "после ночи $night начинается день $day")
            assertTrue(!session.state.value.player(reds[round]).alive, "выстрел мафии должен сработать")
            assertEquals(
                WinState.Continue,
                session.winState(),
                "партия решается последним ходом, а не ночью $night",
            )

            val savesBeforeVote = archive.saves
            playVote(session, out = blacks[round])

            assertEquals(savesBeforeVote + 1, archive.saves, "голосование обязано доехать до архива")
            assertTrue(!session.state.value.player(blacks[round]).alive, "изгнанный не может остаться живым")

            if (round < 2) {
                assertEquals(
                    Phase.Night(night + 1),
                    session.state.value.phase,
                    "после дня $day начинается ночь ${night + 1}",
                )
                assertEquals(WinState.Continue, session.winState(), "партия решается последним ходом, а не днём $day")
            }
        }

        // Последний ход и только он меняет исход.
        assertEquals(WinState.Won(Faction.RED), session.winState(), "чёрных не осталось — победа красных")
        assertNotNull(archive.unfinished(), "до `finish` партия в архиве недоигранная")

        session.finish(finishedAt = 5_000L)

        assertEquals(Phase.Finished, session.state.value.phase)
        assertEquals(5_000L, archive.lastFinishedAt)
        assertNull(archive.unfinished(), "доигранная партия не должна предлагаться к продолжению")
    }

    /**
     * Главная проверка задачи: всё, что экраны держат в памяти, а в архив не кладут,
     * теряется при убийстве приложения. Черновик ночи — как раз такое, и это правильно;
     * а вот партия после восстановления обязана прийти туда же, куда пришла непрерывная.
     */
    @Test
    fun `a game restored mid-night finishes exactly like one that was never interrupted`() = runTest {
        val straightArchive = FakeArchive()
        val straight = assemble(straightArchive, id = "straight")
        val straightBlacks = blacks(straight)
        val straightReds = reds(straight)

        for (round in 0..2) {
            playNight(straight, kill = straightReds[round])
            playVote(straight, out = straightBlacks[round])
        }
        straight.finish(finishedAt = 5_000L)

        // Тот же стол, то же зерно, тот же план — но приложение умирает посреди третьей ночи.
        val brokenArchive = FakeArchive()
        val interrupted = assemble(brokenArchive, id = "interrupted")
        val blacks = blacks(interrupted)
        val reds = reds(interrupted)
        assertEquals(straightBlacks, blacks, "фиксированное зерно обязано дать тот же расклад")

        for (round in 0..1) {
            playNight(interrupted, kill = reds[round])
            playVote(interrupted, out = blacks[round])
        }

        // Третья ночь: мастер пройден до конца, но «Закончить ночь» не нажата.
        val savesBeforeDraft = brokenArchive.saves
        fillNight(NightViewModel(interrupted, nightViewModelWords), kill = reds[2])
        assertEquals(
            savesBeforeDraft,
            brokenArchive.saves,
            "черновик ночи в архив не едет — на то он и черновик",
        )

        // Приложение убито: сессия и мастер исчезают, остаётся только архив. Восстанавливаемся
        // тем же путём, что и кнопка «продолжить партию» на главном экране.
        val main = MainViewModel(
            brokenArchive,
            unreadable = "unreadable",
            unreadableTemplate = "unreadable: %1\$s",
            refusalReasonUnknown = "unknown reason",
        )
        main.refresh()
        assertEquals("interrupted", main.state.value.resumable?.id, "недоигранная партия обязана предлагаться")
        val restored = assertNotNull(main.resume(), "восстановить партию из архива не удалось")

        assertEquals(
            Phase.Night(3),
            restored.state.value.phase,
            "несведённая ночь пропала вместе с сессией — партия стоит там, где её застал архив",
        )
        assertEquals(aliveSeats(interrupted), aliveSeats(restored))

        playNight(restored, kill = reds[2])
        playVote(restored, out = blacks[2])
        restored.finish(finishedAt = 5_000L)

        assertEquals(
            straight.state.value,
            restored.state.value,
            "восстановленная партия обязана прийти туда же, куда непрерывная",
        )
        assertEquals(
            straight.events,
            restored.events,
            "история обязана совпасть событие в событие, а не только итогом",
        )
        assertNull(brokenArchive.unfinished(), "доигранная партия закрыта и в этом архиве")
    }
}
