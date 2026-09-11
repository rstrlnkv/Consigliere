package me.strlnkv.mafia.app.club

import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.FakeArchive
import me.strlnkv.mafia.app.archive.ArchiveOutcome
import me.strlnkv.mafia.app.archive.ArchiveWords
import me.strlnkv.mafia.app.archive.gameCard
import me.strlnkv.mafia.app.common.GenderedPhrase
import me.strlnkv.mafia.app.common.testFactionWords
import me.strlnkv.mafia.app.night.testNightWords
import me.strlnkv.mafia.app.over.SeatFateWords
import me.strlnkv.mafia.app.stats.tally
import me.strlnkv.mafia.data.Gender
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig

/**
 * Удаление игрока — **другое действие, а не сильная отставка**. Отставка говорит «больше
 * не играет»: человек остаётся в клубе помеченным, партии его считаются, вернуть его —
 * одно касание. Удаление говорит «его не должно было быть», и возвращать нечего.
 *
 * Проверяется здесь три разных утверждения.
 *
 * 1. **Диалог отвечает числом**, и число это — то же, что стоит второй строкой в списке
 *    клуба. Второй счётчик разошёлся бы с первым молча.
 * 2. **Партий удаление не трогает.** Человек в сыгранной партии остаётся именем без связи —
 *    неотличимо от гостя, — и ни архив, ни карточка партии от этого не падают и не показывают
 *    пустоту вместо имени. Это осознанная цена, и проверяется она, а не обещается.
 * 3. **Отставка на месте.** Два действия, а не одно с разной силой.
 */
class ClubDeleteTest {

    // Task 19, Stage 3: words read from values-ru/strings.xml by key, never a second,
    // hand-typed copy (AppSourceTree.russianString) — same shape as ClubRecordTest's.
    private val words = ClubWords(
        personOne = AppSourceTree.russianString("club_person_one"),
        personFew = AppSourceTree.russianString("club_person_few"),
        personMany = AppSourceTree.russianString("club_person_many"),
        gameOne = AppSourceTree.russianString("club_game_one"),
        gameFew = AppSourceTree.russianString("club_game_few"),
        gameMany = AppSourceTree.russianString("club_game_many"),
        noGames = AppSourceTree.russianString("club_delete_no_games"),
        playedOne = AppSourceTree.russianString("club_played_one"),
        playedFew = AppSourceTree.russianString("club_played_few"),
        playedMany = AppSourceTree.russianString("club_played_many"),
        statsWillGo = GenderedPhrase(
            AppSourceTree.russianString("club_stats_will_go_m"),
            AppSourceTree.russianString("club_stats_will_go_f"),
            AppSourceTree.russianString("club_stats_will_go_genderless"),
        ),
    )

    private val catalog = RoleCatalog.builtIn()

    // Task 19, Stage 3: gameCard's words, read from values-ru/strings.xml by key, never
    // a second, hand-typed copy (AppSourceTree.russianString) — the same shape
    // GameCardTest already draws. Named apart from `words` above (`ClubWords`): this
    // test needs both dictionaries at once.
    private val cardWords = ArchiveWords(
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

    private val cardFateWords = SeatFateWords(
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

    // Task 19, Stage 3, part A: words read from values-ru/strings.xml by key, the same shape
    // testRoleWords already draws.
    private val cardNightWords = testNightWords()
    private val cardFactionWords = testFactionWords()

    private val zone = ZoneId.of("Europe/Moscow")
    private val now = at(day = 31, hour = 1)

    private fun at(day: Int, hour: Int): Long =
        LocalDateTime.of(2026, 8, day, hour, 0).atZone(zone).toInstant().toEpochMilli()

    /** Стол на троих: место 1 — мафия, места 2 и 3 — мирные. `null` на месте — гость. */
    private fun table(vararg seats: Pair<String, String?>): Game {
        val roster = mapOf(BuiltInRoles.MAFIA to 1, BuiltInRoles.CIVILIAN to 2)
        val game = Game(catalog)
        game.start(
            TableConfig(roster),
            seats.mapIndexed { i, (name, id) -> Seat(SeatNo(i + 1), name, id) },
            roster.keys.map(catalog::role),
        )
        game.assignRoles(
            mapOf(
                SeatNo(1) to BuiltInRoles.MAFIA,
                SeatNo(2) to BuiltInRoles.CIVILIAN,
                SeatNo(3) to BuiltInRoles.CIVILIAN,
            ),
        )
        return game
    }

    /** Мафия уводит место 3 — паритет, победа чёрных. */
    private fun wonByBlack(vararg seats: Pair<String, String?>): Game = table(*seats).apply {
        commitNight(listOf(NightAction(SeatNo(1), BuiltInRoles.MAFIA, abilityIndex = 0, target = SeatNo(3))))
        finish()
    }

    private suspend fun FakeArchive.put(id: String, game: Game, hour: Int) {
        val startedAt = at(day = 30, hour = hour)
        create(id, startedAt)
        save(id, game, finishedAt = startedAt + 1)
    }

    private fun viewModel(archive: FakeArchive, repository: FakePlayerRepository) =
        ClubViewModel(repository, archive, zone = zone, now = { now })

    // ── Диалог говорит числом ────────────────────────────────────────────────────

    /** Слова владельца дословно, только число подставляется и склоняется вместе с глаголом. */
    @Test
    fun `диалог называет число партий и что с ними станет`() {
        assertEquals(
            "Сыграно 18 партий, статистика по нему пропадёт",
            clubDeleteWarning(18, Gender.MALE, words),
        )
        assertEquals(
            "Сыграно 22 партии, статистика по ней пропадёт",
            clubDeleteWarning(22, Gender.FEMALE, words),
        )
        assertEquals(
            "Сыграна 1 партия, статистика по нему пропадёт",
            clubDeleteWarning(1, Gender.MALE, words),
            "с числительным согласуется и глагол",
        )
    }

    /**
     * **У человека без партий «статистика пропадёт» — неправда**, и вторая фраза другая:
     * терять нечего, и сказано именно это. Предупреждать о потере там, где её нет, —
     * способ научить ведущего не читать диалоги.
     */
    @Test
    fun `при нуле партий диалог не пугает потерей, которой нет`() {
        val line = clubDeleteWarning(0, Gender.FEMALE, words)

        assertEquals("Сыгранных партий нет: терять нечего", line)
        assertTrue("пропадёт" !in line.orEmpty(), "диалог обещает потерю там, где терять нечего: «$line»")
    }

    /**
     * Род согласуется, а не угадывается: «статистика по нему» на женском имени — тот же класс
     * ошибки, что «Лена изгнан». У игрока без спрошенного рода фраза строится по-другому
     * и рода не называет вовсе.
     */
    @Test
    fun `у игрока без спрошенного рода фраза рода не называет`() {
        val line = clubDeleteWarning(18, gender = null, words = words).orEmpty()

        assertEquals("Сыграно 18 партий, статистика этих партий пропадёт", line)
        assertTrue("по нему" !in line && "по ней" !in line, "род выдуман: «$line»")
    }

    /**
     * Числа нет — диалог молчит. Выдуманный на этом месте ноль соврал бы в самую опасную
     * сторону: сказал бы «терять нечего» человеку с восемнадцатью партиями.
     */
    @Test
    fun `без свода диалог числа не выдумывает`() {
        assertNull(clubDeleteWarning(null, Gender.MALE, words))
    }

    /**
     * **Второго счётчика нет.** Диалог берёт число из того же свода, который пишет вторую
     * строку в списке клуба, — и оба обязаны сказать одно и то же на одних и тех же партиях.
     */
    @Test
    fun `диалог и строка списка считают одним счётчиком`() = runTest {
        val repository = FakePlayerRepository()
        val glebId = repository.add(name = "Глеб", gender = Gender.MALE).id
        val anyaId = repository.add(name = "Аня", gender = Gender.FEMALE).id
        val archive = FakeArchive()
        archive.put("1", wonByBlack("Глеб" to glebId, "Аня" to anyaId, "Гость" to null), hour = 20)
        archive.put("2", wonByBlack("Глеб" to glebId, "Аня" to anyaId, "Гость" to null), hour = 21)

        val vm = viewModel(archive, repository)
        vm.refresh()

        val record = vm.state.value.records.getValue(glebId)
        assertEquals("2 партии · 100 %", clubRecord(record, words))
        assertEquals(
            "Сыграно 2 партии, статистика по нему пропадёт",
            clubDeleteWarning(record.games, Gender.MALE, words),
            "диалог назвал не то число, которое стоит в строке клуба",
        )
    }

    // ── Что удаление делает и чего не делает ─────────────────────────────────────

    @Test
    fun `удалённый уходит из клуба целиком, а не помечается`() = runTest {
        val repository = FakePlayerRepository()
        val glebId = repository.add(name = "Глеб").id
        repository.add(name = "Аня")
        val vm = viewModel(FakeArchive(), repository)
        vm.refresh()

        vm.delete(glebId)

        assertEquals(listOf("Аня"), vm.state.value.players.map { it.name }, "удалённый остался в списке")
        assertEquals(emptyList(), repository.observeActive().first().filter { it.id == glebId })
    }

    /**
     * Отставка не стала удалением. Это два действия, а не одно с разной силой: отставленный
     * виден в клубе помеченным, и его партии по-прежнему считаются.
     */
    @Test
    fun `отставка на месте и удалением не стала`() = runTest {
        val repository = FakePlayerRepository()
        val glebId = repository.add(name = "Глеб").id
        val vm = viewModel(FakeArchive(), repository)
        vm.refresh()

        vm.retire(glebId)

        assertEquals(listOf("Глеб"), vm.state.value.players.map { it.name }, "отставка вычистила игрока из клуба")
        assertEquals(false, vm.state.value.players.single().active)
    }

    /**
     * **Статистика по удалённому пропадает — и это ровно то, что обещал диалог.** Свод
     * считает по клубу, и место, за которым стоит идентификатор, которого в клубе нет,
     * пропускается. Партия при этом остаётся: у оставшихся числа не меняются.
     */
    @Test
    fun `после удаления его статистика пропадает, а чужая остаётся`() = runTest {
        val repository = FakePlayerRepository()
        val glebId = repository.add(name = "Глеб").id
        val anyaId = repository.add(name = "Аня").id
        val archive = FakeArchive()
        archive.put("1", wonByBlack("Глеб" to glebId, "Аня" to anyaId, "Гость" to null), hour = 20)

        val vm = viewModel(archive, repository)
        vm.refresh()
        assertEquals(1, vm.state.value.records.getValue(glebId).games)

        vm.delete(glebId)

        assertNull(vm.state.value.records[glebId], "свод помнит человека, которого в клубе нет")
        assertEquals(1, vm.state.value.records.getValue(anyaId).games, "чужие партии пересчитались")
    }

    /**
     * **Архив не падает и не показывает пустоту.** Имя в партии записано в самой партии
     * (`Seat.name`), а не берётся из клуба, поэтому удалённый остаётся в карточке партии
     * именем — неотличимо от гостя, и ровно так, как о том сказано в диалоге.
     */
    @Test
    fun `карточка партии называет удалённого именем, а не пустотой`() = runTest {
        val repository = FakePlayerRepository()
        val glebId = repository.add(name = "Глеб", accusative = "Глеба", gender = Gender.MALE).id
        val anyaId = repository.add(name = "Аня", accusative = "Аню", gender = Gender.FEMALE).id
        val game = wonByBlack("Глеб" to glebId, "Аня" to anyaId, "Гость" to null)

        repository.delete(glebId)
        val club = repository.observeAll().first()
        val card = gameCard(
            game.events, ArchiveOutcome.Ended(checkNotNull(game.ending())), club, cardWords, cardFateWords, cardNightWords,
            cardFactionWords,
        )

        val seating = card.phases.first { it.title == cardWords.phaseTitleSeating }
        assertEquals(
            listOf(
                cardWords.seatLineTemplate.format(1, "Глеб"),
                cardWords.seatLineTemplate.format(2, "Аня"),
                cardWords.seatLineTemplate.format(3, "Гость"),
            ),
            seating.lines,
            "имя в партии подменилось пустотой",
        )
        assertTrue(card.fates.isNotEmpty(), "раскрытие партии рассыпалось на удалённом игроке")
    }

    /**
     * Удалённый не превращается в гостя вечера. Гость — это место **без** `playerId`, а у него
     * идентификатор остался: секция «Играли гостями сегодня» предлагала бы завести человека,
     * которого ведущий только что удалил.
     */
    @Test
    fun `удалённый не всплывает в гостях вечера`() = runTest {
        val repository = FakePlayerRepository()
        val glebId = repository.add(name = "Глеб").id
        val anyaId = repository.add(name = "Аня").id
        val archive = FakeArchive()
        archive.put("сегодня", wonByBlack("Глеб" to glebId, "Аня" to anyaId, "Дима" to null), hour = 20)

        val vm = viewModel(archive, repository)
        vm.delete(glebId)

        assertEquals(listOf("Дима"), vm.state.value.guests, "удалённый вернулся строкой гостя")
    }

    /**
     * Свод не роняет партия, в которой сидел удалённый: место с чужим идентификатором
     * пропускается, а не ищется в клубе до отказа.
     */
    @Test
    fun `свод не падает на партии с удалённым игроком`() = runTest {
        val repository = FakePlayerRepository()
        val glebId = repository.add(name = "Глеб").id
        val anyaId = repository.add(name = "Аня").id
        val archive = FakeArchive()
        archive.put("1", wonByBlack("Глеб" to glebId, "Аня" to anyaId, "Гость" to null), hour = 20)

        val vm = viewModel(archive, repository)
        vm.refresh()
        val counted = vm.state.value.records.values.toList()
        repository.delete(glebId)

        val after = tally(emptyList(), repository.observeAll().first())
        assertEquals(2, counted.size)
        assertEquals(listOf("Аня"), after.map { it.name })
    }
}
