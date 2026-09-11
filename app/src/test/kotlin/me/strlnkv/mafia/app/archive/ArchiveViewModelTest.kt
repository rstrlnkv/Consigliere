package me.strlnkv.mafia.app.archive

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.FakeArchive
import me.strlnkv.mafia.app.club.FakePlayerRepository
import me.strlnkv.mafia.app.common.GenderedPhrase
import me.strlnkv.mafia.app.common.plural
import me.strlnkv.mafia.app.common.testFactionWords
import me.strlnkv.mafia.app.night.testNightWords
import me.strlnkv.mafia.app.over.SeatFateWords
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.EndingCause
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.GameEnding
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.Phase
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Архив заводился ради одной дыры: «продолжить партию» на главном показывает только самую
 * свежую незакрытую, и вторая прерванная делает первую недостижимой с экранов. Поэтому
 * центральная проверка здесь — две незакрытые партии, обе продолжаемые.
 *
 * Время в тестах фиксировано вместе с часовым поясом: граница вечера — местные 06:00,
 * и тест, читающий часовой пояс машины, проверял бы её настройку, а не разрез по вечерам.
 */
class ArchiveViewModelTest {

    private val catalog = RoleCatalog.builtIn()

    // Task 19, Stage 3: words read from values-ru/strings.xml by key, never a second,
    // hand-typed copy (AppSourceTree.russianString) — the same shape GameOverScreenTest
    // already draws.
    private val words = ArchiveWords(
        title = AppSourceTree.russianString("archive_title"),
        openCardLabel = AppSourceTree.russianString("archive_open_card_label"),
        emptyTitle = AppSourceTree.russianString("archive_empty_title"),
        emptyHint = AppSourceTree.russianString("archive_empty_hint"),
        deleteAction = AppSourceTree.russianString("archive_delete_action"),
        resumeAction = AppSourceTree.russianString("archive_resume_action"),
        cancelAction = AppSourceTree.russianString("archive_cancel_action"),
        interruptedTemplate = AppSourceTree.russianString("archive_interrupted_template"),
        recordedNewerBuild = AppSourceTree.russianString("archive_recorded_newer_build"),
        recordUnreadable = AppSourceTree.russianString("archive_record_unreadable"),
        hintUpdateApp = AppSourceTree.russianString("archive_hint_update_app"),
        hintDataIntact = AppSourceTree.russianString("archive_hint_data_intact"),
        causeParityTemplate = AppSourceTree.russianString("archive_cause_parity_template"),
        causeTableCleared = AppSourceTree.russianString("archive_cause_table_cleared"),
        causeLastNeutral = AppSourceTree.russianString("archive_cause_last_neutral"),
        causeNoOneAlive = AppSourceTree.russianString("archive_cause_no_one_alive"),
        phaseSetup = AppSourceTree.russianString("archive_phase_setup"),
        phaseRoleAssignment = AppSourceTree.russianString("archive_phase_role_assignment"),
        atNightTemplate = AppSourceTree.russianString("archive_at_night_template"),
        nightOrdinals = listOf(
            AppSourceTree.russianString("archive_night_ordinal_1"),
            AppSourceTree.russianString("archive_night_ordinal_2"),
            AppSourceTree.russianString("archive_night_ordinal_3"),
            AppSourceTree.russianString("archive_night_ordinal_4"),
            AppSourceTree.russianString("archive_night_ordinal_5"),
            AppSourceTree.russianString("archive_night_ordinal_6"),
            AppSourceTree.russianString("archive_night_ordinal_7"),
            AppSourceTree.russianString("archive_night_ordinal_8"),
            AppSourceTree.russianString("archive_night_ordinal_9"),
            AppSourceTree.russianString("archive_night_ordinal_10"),
        ),
        nightOrdinalOverflowTemplate = AppSourceTree.russianString("archive_night_ordinal_overflow"),
        atDayTemplate = AppSourceTree.russianString("archive_at_day_template"),
        dayOrdinals = listOf(
            AppSourceTree.russianString("archive_day_ordinal_1"),
            AppSourceTree.russianString("archive_day_ordinal_2"),
            AppSourceTree.russianString("archive_day_ordinal_3"),
            AppSourceTree.russianString("archive_day_ordinal_4"),
            AppSourceTree.russianString("archive_day_ordinal_5"),
            AppSourceTree.russianString("archive_day_ordinal_6"),
            AppSourceTree.russianString("archive_day_ordinal_7"),
            AppSourceTree.russianString("archive_day_ordinal_8"),
            AppSourceTree.russianString("archive_day_ordinal_9"),
            AppSourceTree.russianString("archive_day_ordinal_10"),
        ),
        dayOrdinalOverflowTemplate = AppSourceTree.russianString("archive_day_ordinal_overflow"),
        phaseFinished = AppSourceTree.russianString("archive_phase_finished"),
        deleteTitleUnfinished = AppSourceTree.russianString("archive_delete_title_unfinished"),
        deleteTitle = AppSourceTree.russianString("archive_delete_title"),
        deleteUnfinishedNote = AppSourceTree.russianString("archive_delete_unfinished_note"),
        deleteFinalNote = AppSourceTree.russianString("archive_delete_final_note"),
        winnerRed = AppSourceTree.russianString("archive_winner_red"),
        winnerBlack = AppSourceTree.russianString("archive_winner_black"),
        winnerNeutral = AppSourceTree.russianString("archive_winner_neutral"),
        draw = AppSourceTree.russianString("archive_draw"),
        markUnfinished = AppSourceTree.russianString("archive_mark_unfinished"),
        markUnreadable = AppSourceTree.russianString("archive_mark_unreadable"),
        playerOne = AppSourceTree.russianString("archive_player_one"),
        playerFew = AppSourceTree.russianString("archive_player_few"),
        playerMany = AppSourceTree.russianString("archive_player_many"),
        gameOne = AppSourceTree.russianString("archive_game_one"),
        gameFew = AppSourceTree.russianString("archive_game_few"),
        gameMany = AppSourceTree.russianString("archive_game_many"),
        oneUnreadableTemplate = AppSourceTree.russianString("archive_one_unreadable_template"),
        manyUnreadableTemplate = AppSourceTree.russianString("archive_many_unreadable_template"),
        seatOne = AppSourceTree.russianString("archive_seat_one"),
        seatFew = AppSourceTree.russianString("archive_seat_few"),
        seatMany = AppSourceTree.russianString("archive_seat_many"),
        nightCountOne = AppSourceTree.russianString("archive_night_count_one"),
        nightCountFew = AppSourceTree.russianString("archive_night_count_few"),
        nightCountMany = AppSourceTree.russianString("archive_night_count_many"),
        eventOne = AppSourceTree.russianString("archive_event_one"),
        eventFew = AppSourceTree.russianString("archive_event_few"),
        eventMany = AppSourceTree.russianString("archive_event_many"),
        today = AppSourceTree.russianString("archive_today"),
        yesterday = AppSourceTree.russianString("archive_yesterday"),
        seatLineTemplate = AppSourceTree.russianString("archive_seat_line_template"),
        phaseTitleSeating = AppSourceTree.russianString("archive_phase_title_seating"),
        phaseTitleIntroNight = AppSourceTree.russianString("archive_phase_title_intro_night"),
        phaseTitleNightTemplate = AppSourceTree.russianString("archive_phase_title_night_template"),
        sectionClaims = AppSourceTree.russianString("archive_section_claims"),
        phaseTitleRemoval = AppSourceTree.russianString("archive_phase_title_removal"),
        phaseTitleFoul = AppSourceTree.russianString("archive_phase_title_foul"),
        phaseTitleHostRemoved = AppSourceTree.russianString("archive_phase_title_host_removed"),
        phaseTitleLeftTable = AppSourceTree.russianString("archive_phase_title_left_table"),
        phaseTitleGameFinished = AppSourceTree.russianString("archive_phase_title_game_finished"),
        readFailedTemplate = AppSourceTree.russianString("archive_read_failed_template"),
        gameNotFound = AppSourceTree.russianString("archive_game_not_found"),
        noWinnerLabel = AppSourceTree.russianString("archive_no_winner_label"),
        allRolesSection = AppSourceTree.russianString("archive_all_roles_section"),
        leftOffNote = AppSourceTree.russianString("archive_left_off_note"),
        dayPhaseTitleTemplate = AppSourceTree.russianString("archive_day_phase_title_template"),
        sectionVoting = AppSourceTree.russianString("archive_section_voting"),
        sectionDayOutcome = AppSourceTree.russianString("archive_section_day_outcome"),
        nobodyEliminated = AppSourceTree.russianString("archive_nobody_eliminated"),
        eliminatedTemplate = AppSourceTree.russianString("archive_eliminated_template"),
        eliminatedNominalTemplate = AppSourceTree.russianString("archive_eliminated_nominal_template"),
        cityRefusedVote = AppSourceTree.russianString("archive_city_refused_vote"),
        refusalVotesTemplate = AppSourceTree.russianString("archive_refusal_votes_template"),
        roundTemplate = AppSourceTree.russianString("archive_round_template"),
        noHandsRaised = AppSourceTree.russianString("archive_no_hands_raised"),
        seatVotesTemplate = AppSourceTree.russianString("archive_seat_votes_template"),
        raisedAll = AppSourceTree.russianString("archive_raised_all"),
        didNotRaiseAll = AppSourceTree.russianString("archive_did_not_raise_all"),
        firstDayNoVoteNote = AppSourceTree.russianString("archive_first_day_no_vote_note"),
        noVoteNote = AppSourceTree.russianString("archive_no_vote_note"),
        voteOne = AppSourceTree.russianString("archive_vote_one"),
        voteFew = AppSourceTree.russianString("archive_vote_few"),
        voteMany = AppSourceTree.russianString("archive_vote_many"),
        seatUnnamedTemplate = AppSourceTree.russianString("common_seat_unnamed"),
    )

    private val fateWords = SeatFateWords(
        alive = GenderedPhrase(
            AppSourceTree.russianString("over_alive_m"),
            AppSourceTree.russianString("over_alive_f"),
            AppSourceTree.russianString("over_alive_genderless"),
        ),
        gone = GenderedPhrase(
            AppSourceTree.russianString("over_gone_m"),
            AppSourceTree.russianString("over_gone_f"),
            AppSourceTree.russianString("over_gone_genderless"),
        ),
        hostRemoved = GenderedPhrase(
            AppSourceTree.russianString("over_host_removed_m"),
            AppSourceTree.russianString("over_host_removed_f"),
            AppSourceTree.russianString("over_host_removed_genderless"),
        ),
        leftTable = GenderedPhrase(
            AppSourceTree.russianString("over_left_table_m"),
            AppSourceTree.russianString("over_left_table_f"),
            AppSourceTree.russianString("over_left_table_genderless"),
        ),
        killedAtTemplate = GenderedPhrase(
            AppSourceTree.russianString("over_killed_at_m"),
            AppSourceTree.russianString("over_killed_at_f"),
            AppSourceTree.russianString("over_killed_at_genderless"),
        ),
        votedOutAtTemplate = GenderedPhrase(
            AppSourceTree.russianString("over_voted_out_at_m"),
            AppSourceTree.russianString("over_voted_out_at_f"),
            AppSourceTree.russianString("over_voted_out_at_genderless"),
        ),
    )

    private val zone = ZoneId.of("Europe/Moscow")

    /** Вечер 30 августа 2026 идёт уже вторые сутки — «сегодня» для всех тестов ниже. */
    private val now = at(day = 31, hour = 1, minute = 15)

    private fun at(day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(2026, 8, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    // Task 19, Stage 3, part A: words read from values-ru/strings.xml by key, the same shape
    // testRoleWords already draws.
    private val nightWords = testNightWords()
    private val factionWords = testFactionWords()

    private fun viewModel(archive: FakeArchive, club: FakePlayerRepository = FakePlayerRepository()) = ArchiveViewModel(
        archive,
        club,
        zone = zone,
        now = { now },
        words = words,
        fateWords = fateWords,
        nightWords = nightWords,
        factionWords = factionWords,
    )

    private fun game(roles: List<RoleId>): Game {
        val roster = roles.groupingBy { it }.eachCount()
        val game = Game(catalog)
        game.start(
            TableConfig(roster),
            roles.mapIndexed { i, _ -> Seat(SeatNo(i + 1), "Игрок ${i + 1}") },
            roster.keys.map(catalog::role),
        )
        game.assignRoles(roles.mapIndexed { i, role -> SeatNo(i + 1) to role }.toMap())
        return game
    }

    private fun shot(actor: Int, target: Int) =
        NightAction(SeatNo(actor), BuiltInRoles.MAFIA, abilityIndex = 0, target = SeatNo(target))

    /** Мафия и три мирных: партия остановлена на второй ночи, никто ещё не выбыл спорно. */
    private fun stoppedOnNightTwo(): Game {
        val game = game(listOf(BuiltInRoles.MAFIA) + List(3) { BuiltInRoles.CIVILIAN })
        game.commitNight(listOf(shot(actor = 1, target = 4)))
        game.endDay()
        return game
    }

    /** Мафия и пять мирных: каждую ночь уводят одного, паритет приходит на четвёртой ночи. */
    private fun blackParityOnNightFour(): Game {
        val game = game(List(5) { BuiltInRoles.CIVILIAN } + BuiltInRoles.MAFIA)
        for (target in listOf(1, 2, 3)) {
            game.commitNight(listOf(shot(actor = 6, target = target)))
            game.endDay()
        }
        game.commitNight(listOf(shot(actor = 6, target = 4)))
        game.finish()
        return game
    }

    private suspend fun FakeArchive.put(id: String, startedAt: Long, game: Game, finishedAt: Long? = null) {
        create(id, startedAt)
        save(id, game, finishedAt)
    }

    @Test
    fun `an empty archive says so instead of showing an empty screen`() = runTest {
        val vm = viewModel(FakeArchive())
        vm.refresh()

        val state = vm.state.value
        assertTrue(state.loaded, "экран обязан отличать «ещё не читали» от «партий нет»")
        assertTrue(state.evenings.isEmpty())
        assertEquals(0, state.total)
    }

    /**
     * Партия, начатая в 02:28, принадлежит вечеру предыдущего дня: мафию заканчивают
     * за полночь, и разрез по календарным суткам показал бы два вечера там, где был один.
     */
    @Test
    fun `a game started after midnight stays in the evening it was played in`() = runTest {
        val archive = FakeArchive()
        archive.put("early", at(day = 29, hour = 21, minute = 4), stoppedOnNightTwo(), finishedAt = at(29, 22))
        archive.put("late", at(day = 30, hour = 2, minute = 28), stoppedOnNightTwo(), finishedAt = at(30, 3))

        val vm = viewModel(archive)
        vm.refresh()

        val evenings = vm.state.value.evenings
        assertEquals(1, evenings.size, "два вечера там, где ведущий играл один: $evenings")
        assertEquals(LocalDate.of(2026, 8, 29), evenings.single().date)
        assertEquals(listOf("late", "early"), evenings.single().games.map { it.id })
    }

    /** Ровно 06:00 — уже новый вечер: граница принадлежит тому, что после неё. */
    @Test
    fun `six in the morning starts a new evening`() = runTest {
        val archive = FakeArchive()
        archive.put("before", at(day = 30, hour = 5, minute = 59), stoppedOnNightTwo())
        archive.put("after", at(day = 30, hour = 6, minute = 0), stoppedOnNightTwo())

        val vm = viewModel(archive)
        vm.refresh()

        assertEquals(
            listOf(LocalDate.of(2026, 8, 30), LocalDate.of(2026, 8, 29)),
            vm.state.value.evenings.map { it.date },
        )
    }

    @Test
    fun `evenings run from the freshest down, and so do the games inside them`() = runTest {
        val archive = FakeArchive()
        archive.put("old", at(day = 28, hour = 20), stoppedOnNightTwo())
        archive.put("newest", at(day = 30, hour = 23), stoppedOnNightTwo())
        archive.put("newer", at(day = 30, hour = 20), stoppedOnNightTwo())

        val vm = viewModel(archive)
        vm.refresh()

        val evenings = vm.state.value.evenings
        assertEquals(listOf(LocalDate.of(2026, 8, 30), LocalDate.of(2026, 8, 28)), evenings.map { it.date })
        assertEquals(listOf("newest", "newer"), evenings.first().games.map { it.id })
    }

    /**
     * Незакрытой партии нужна фаза, которой в `ArchivedGame` нет: она выводится из событий,
     * и денормализовать её в базу нельзя — отмена переигрывает события, а записанная фаза
     * разошлась бы с историей молча.
     */
    @Test
    fun `an unfinished game shows where it stopped`() = runTest {
        val archive = FakeArchive()
        archive.put("g1", at(day = 30, hour = 21), stoppedOnNightTwo())

        val vm = viewModel(archive)
        vm.refresh()

        val entry = vm.state.value.evenings.single().games.single()
        assertEquals(ArchiveOutcome.Interrupted(Phase.Night(2)), entry.outcome)
        assertTrue(entry.resumable)
        assertEquals(
            words.interruptedTemplate.format(words.atNightTemplate.format(words.nightOrdinals[1])),
            outcomeLine(entry.outcome, words),
        )
    }

    /** Доигранная партия называет сработавшее правило, а слова к нему подбирает экран. */
    @Test
    fun `a finished game names the rule that ended it, with the night it happened on`() = runTest {
        val archive = FakeArchive()
        archive.put("g1", at(day = 30, hour = 21), blackParityOnNightFour(), finishedAt = at(30, 23))

        val vm = viewModel(archive)
        vm.refresh()

        val entry = vm.state.value.evenings.single().games.single()
        assertEquals(
            ArchiveOutcome.Ended(GameEnding(Faction.BLACK, EndingCause.PARITY, Phase.Night(4))),
            entry.outcome,
        )
        assertFalse(entry.resumable, "доигранную партию не продолжают")
        assertEquals(
            words.causeParityTemplate.format(words.atNightTemplate.format(words.nightOrdinals[3])),
            outcomeLine(entry.outcome, words),
        )
    }

    /**
     * §8: цвет не называется там, где приложение сообщает **факт про партию**, а не имя группы
     * на игровом экране. У одного факта одно имя — ведущий не должен держать «Мафии нет»
     * в мастере и «чёрные» в архиве.
     *
     * Проверка идёт по всем четырём причинам сразу, а не по одной исправленной: словарь
     * `EndingCause` закрыт движком, и пятая причина, добавленная цветом, должна уронить тест,
     * а не разъехаться молча.
     */
    @Test
    fun `ни одна причина конца партии не называет цвет`() {
        val colours = Regex("чёрн|черн|красн", RegexOption.IGNORE_CASE)
        for (cause in EndingCause.entries) {
            val line = outcomeLine(ArchiveOutcome.Ended(GameEnding(Faction.RED, cause, Phase.Night(2))), words)
            assertFalse(colours.containsMatchIn(line), "«$line» называет цвет вместо вывода")
        }
        assertEquals(
            words.causeTableCleared,
            outcomeLine(ArchiveOutcome.Ended(GameEnding(Faction.RED, EndingCause.TABLE_CLEARED, Phase.Night(2))), words),
        )
    }

    /**
     * Продолжают **последнюю** незакрытую партию, а не любую. Новая партия за столом
     * означает, что предыдущую бросили: она уходит в архив недоигранной и остаётся там
     * записью о вечере, а не отложенным ходом.
     *
     * Это же правило главный экран выполняет с самого начала (`GameArchive.unfinished()`
     * возвращает самую свежую), и до сих пор архив ему противоречил.
     */
    @Test
    fun `only the newest unfinished game can be continued`() = runTest {
        val archive = FakeArchive()
        val older = stoppedOnNightTwo()
        val newer = game(listOf(BuiltInRoles.MAFIA) + List(4) { BuiltInRoles.CIVILIAN })
        archive.put("older", at(day = 29, hour = 21), older)
        archive.put("newer", at(day = 30, hour = 21), newer)

        val vm = viewModel(archive)
        vm.refresh()

        val entries = vm.state.value.evenings.flatMap { it.games }
        assertEquals(listOf("newer", "older"), entries.map { it.id })
        assertEquals(
            listOf("newer"),
            entries.filter { it.resumable }.map { it.id },
            "продолжается только последняя незакрытая",
        )

        // Разобрать брошенную партию по-прежнему можно: закрыта дверь «доиграть», а не «прочитать».
        assertTrue(entries.all { it.openable }, "обе партии открываются карточкой")

        val restoredNewer = assertNotNull(vm.resume("newer"))
        assertEquals(newer.state.phase, restoredNewer.state.value.phase)
        assertEquals(5, restoredNewer.state.value.players.size)
    }

    /**
     * Свежая незакрытая партия записана более новой сборкой — продолжать нечего, и
     * предыдущая на её место не встаёт. Иначе «последняя» тихо превратилась бы в
     * «последняя из читаемых», а ведущий доигрывал бы позавчерашний стол.
     */
    @Test
    fun `an unreadable newest unfinished game does not hand the turn to an older one`() = runTest {
        val archive = FakeArchive()
        archive.put("older", at(day = 29, hour = 21), stoppedOnNightTwo())
        archive.put("newer", at(day = 30, hour = 21), stoppedOnNightTwo())
        archive.recordedByNewerBuild("newer")

        val vm = viewModel(archive)
        vm.refresh()

        val entries = vm.state.value.evenings.flatMap { it.games }
        assertEquals(listOf("newer", "older"), entries.map { it.id })
        assertTrue(entries.none { it.resumable }, "продолжать нечего: свежая запись не читается")
    }

    /**
     * Нечитаемая запись остаётся строкой на своём месте и попадает в счёт. Уронить экран
     * нельзя — одна партия закрыла бы весь архив; тихо отфильтровать нельзя — счётчик
     * сказал бы 2, а видно было бы 1.
     */
    @Test
    fun `a game recorded by a newer build keeps its place and is counted`() = runTest {
        val archive = FakeArchive()
        archive.put("readable", at(day = 30, hour = 20), stoppedOnNightTwo())
        archive.put("newer", at(day = 30, hour = 22), stoppedOnNightTwo())
        archive.recordedByNewerBuild("newer")

        val vm = viewModel(archive)
        vm.refresh()

        val state = vm.state.value
        assertEquals(2, state.total)
        assertEquals(1, state.unreadable)

        val entry = state.evenings.single().games.first()
        assertEquals("newer", entry.id, "нечитаемая партия держит порядок вечера")
        assertEquals(ArchiveOutcome.Unreadable(recordedByNewerBuild = true), entry.outcome)
        assertFalse(entry.resumable, "открывать нечего: запись не читается")
        assertEquals(words.recordedNewerBuild, outcomeLine(entry.outcome, words))
    }

    /** Заведённая, но ни разу не сохранённая партия — тоже строка, а не падение списка. */
    @Test
    fun `a row with no events at all does not take the screen down with it`() = runTest {
        val archive = FakeArchive()
        archive.create("empty", startedAt = at(day = 30, hour = 21))

        val vm = viewModel(archive)
        vm.refresh()

        val entry = vm.state.value.evenings.single().games.single()
        assertEquals(ArchiveOutcome.Unreadable(recordedByNewerBuild = false), entry.outcome)
        assertFalse(entry.resumable)
    }

    private fun games(n: Int) = "$n ${plural(n, words.gameOne, words.gameFew, words.gameMany)}"

    @Test
    fun `the count is written out in Russian, and the unreadable ones are named in it`() {
        assertEquals(games(31), archiveCount(total = 31, unreadable = 0, words = words))
        assertEquals(games(2), archiveCount(total = 2, unreadable = 0, words = words))
        assertEquals(games(14), archiveCount(total = 14, unreadable = 0, words = words))
        assertEquals(words.oneUnreadableTemplate.format(games(31)), archiveCount(total = 31, unreadable = 1, words = words))
        assertEquals(
            "${games(31)} · ${words.manyUnreadableTemplate.format(3)}",
            archiveCount(total = 31, unreadable = 3, words = words),
        )
    }

    @Test
    fun `the evening headline says today and yesterday before it says a date`() {
        val today = LocalDate.of(2026, 8, 30)

        assertEquals(words.today, eveningTitle(today, today, words))
        assertEquals(words.yesterday, eveningTitle(today.minusDays(1), today, words))
        assertEquals("28 августа", eveningTitle(LocalDate.of(2026, 8, 28), today, words))
        assertEquals("28 августа 2025", eveningTitle(LocalDate.of(2025, 8, 28), today, words))
    }
}
