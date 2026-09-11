package me.strlnkv.mafia.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.archive.ArchiveWords
import me.strlnkv.mafia.app.archive.voteDayPhase
import me.strlnkv.mafia.app.common.accusativeOf
import me.strlnkv.mafia.app.common.SeatNames
import me.strlnkv.mafia.app.common.testFactionWords
import me.strlnkv.mafia.app.night.buildSections
import me.strlnkv.mafia.app.night.claimText
import me.strlnkv.mafia.app.night.nightAloud
import me.strlnkv.mafia.app.night.testNightWords
import me.strlnkv.mafia.app.vote.VoteOutcome
import me.strlnkv.mafia.app.vote.VoteWords
import me.strlnkv.mafia.app.vote.outcomeTitle
import me.strlnkv.mafia.app.vote.pickerTitle
import me.strlnkv.mafia.app.vote.raiseAllQuestionText
import me.strlnkv.mafia.data.ClubPlayer
import me.strlnkv.mafia.data.Gender
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.CheckResult
import me.strlnkv.mafia.engine.Death
import me.strlnkv.mafia.engine.DeathCause
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.GameEvent
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.NightOutcome
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.RevealedInfo
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import me.strlnkv.mafia.engine.VoteEnd
import me.strlnkv.mafia.engine.VoteStep

/**
 * Прозвище на партию — и **вторая форма имени, которой у него нет**.
 *
 * Прозвище берут на рассадке, живёт оно в месте (`Seat.nickname`) и уезжает в архив вместе
 * с ним. За столом человека зовут прозвищем, значит именительный падеж по всему приложению
 * обязан стать прозвищем: плитка, мастер ночи, доска, голосование, разбор, карточка партии.
 *
 * Дальше начинается то, ради чего этот тест написан. **Второй формы у прозвища нет и не
 * будет.** Имя игрока клуба её имеет — поле карточки, которое ведущий правит руками один раз
 * за жизнь игрока; у прозвища такой карточки не существует, а вывести форму правилом — это
 * ровно тот промах, который однажды сделал из семи записей клуба «Annaа». Поэтому
 * `SeatNames.accusative` у такого места возвращает `null`, а фразы, которым винительный был
 * нужен, переписаны в назывные — тем же приёмом, которым разбор уже обходит неизвестный род.
 *
 * Проверка двусторонняя, и это не педантизм. Правило «прозвище вытесняет имя», проверенное
 * только с одной стороны, ловится обнулением: строка, в которой прозвища нет вовсе, прошла бы
 * половину теста, а за живым столом назвала бы человека тем именем, которого стол сегодня
 * не слышал. Поэтому:
 *
 * - прозвище взято → во всех строках стоит прозвище и **нет** имени из клуба;
 * - прозвища нет → всё остаётся ровно таким, каким было до этой работы.
 */
class NicknameTest {

    private val catalog = RoleCatalog.builtIn()

    // Task 19, Stage 3, part A: words read from values-ru/strings.xml by key, the same shape
    // testRoleWords already draws.
    private val nightWords = testNightWords()
    private val factionWords = testFactionWords()

    // Task 19, Stage 3: words read from values-ru/strings.xml by key, the same shape
    // VoteRhythmTest already draws.
    private val voteWords = VoteWords(
        roundOne = AppSourceTree.russianString("vote_round_one"),
        runoff = AppSourceTree.russianString("vote_runoff"),
        raiseAll = AppSourceTree.russianString("vote_raise_all"),
        voting = AppSourceTree.russianString("vote_voting"),
        runoffTitleTemplate = AppSourceTree.russianString("vote_runoff_title_template"),
        scoreCastTemplate = AppSourceTree.russianString("vote_score_cast_template"),
        scoreAliveTemplate = AppSourceTree.russianString("vote_score_alive_template"),
        scoreNotVotedTemplate = AppSourceTree.russianString("vote_score_not_voted_template"),
        question = AppSourceTree.russianString("vote_question"),
        castLineTemplate = AppSourceTree.russianString("vote_cast_line_template"),
        handsOne = AppSourceTree.russianString("vote_hands_one"),
        handsFew = AppSourceTree.russianString("vote_hands_few"),
        handsMany = AppSourceTree.russianString("vote_hands_many"),
        missedSkipTemplate = AppSourceTree.russianString("vote_missed_skip_template"),
        voterPickerTitleTemplate = AppSourceTree.russianString("vote_voter_picker_title_template"),
        voterPickerTitleNominalTemplate = AppSourceTree.russianString("vote_voter_picker_title_nominal_template"),
        markAllHandsHint = AppSourceTree.russianString("vote_mark_all_hands_hint"),
        confirmCountTemplate = AppSourceTree.russianString("vote_confirm_count_template"),
        skipScoreTemplate = AppSourceTree.russianString("vote_skip_score_template"),
        skipRule = AppSourceTree.russianString("vote_skip_rule"),
        skipQuestionTitle = AppSourceTree.russianString("vote_skip_question_title"),
        finishRoundCountTemplate = AppSourceTree.russianString("vote_finish_round_count_template"),
        dayLineTemplate = AppSourceTree.russianString("vote_day_line_template"),
        finishRound = AppSourceTree.russianString("vote_finish_round"),
        declineToVote = AppSourceTree.russianString("vote_decline_to_vote"),
        cancel = AppSourceTree.russianString("vote_cancel"),
        done = AppSourceTree.russianString("vote_done"),
        scaleRefusalTitle = AppSourceTree.russianString("vote_scale_refusal_title"),
        scaleRefusalFallback = AppSourceTree.russianString("vote_scale_refusal_fallback"),
        scaleRefusalTitleSlotName = AppSourceTree.russianString("vote_scale_refusal_title_slot_name"),
        scaleRefusalSeatTileName = AppSourceTree.russianString("vote_scale_refusal_seat_tile_name"),
        tieAgainTitle = AppSourceTree.russianString("vote_tie_again_title"),
        yes = AppSourceTree.russianString("vote_yes"),
        no = AppSourceTree.russianString("vote_no"),
        next = AppSourceTree.russianString("vote_next"),
        andConjunction = AppSourceTree.russianString("vote_and_conjunction"),
        raiseAllQuestionTemplate = AppSourceTree.russianString("vote_raise_all_question_template"),
        skippedTitle = AppSourceTree.russianString("vote_skipped_title"),
        leavesSingularTemplate = AppSourceTree.russianString("vote_leaves_singular_template"),
        leavesPluralTemplate = AppSourceTree.russianString("vote_leaves_plural_template"),
        nobodyRaisedHands = AppSourceTree.russianString("vote_nobody_raised_hands"),
        tieUnresolvedTitle = AppSourceTree.russianString("vote_tie_unresolved_title"),
        protectedTemplate = AppSourceTree.russianString("vote_protected_template"),
        skippedAsideTemplate = AppSourceTree.russianString("vote_skipped_aside_template"),
        asideProtected = AppSourceTree.russianString("vote_aside_protected"),
        asideNobodyVoted = AppSourceTree.russianString("vote_aside_nobody_voted"),
        asideTieUnresolved = AppSourceTree.russianString("vote_aside_tie_unresolved"),
        closeSeatCard = AppSourceTree.russianString("vote_close_seat_card"),
        roleNotAssigned = AppSourceTree.russianString("vote_role_not_assigned"),
        giveFoul = AppSourceTree.russianString("vote_give_foul"),
        factionRed = AppSourceTree.russianString("vote_faction_red"),
        factionBlack = AppSourceTree.russianString("vote_faction_black"),
        factionNeutral = AppSourceTree.russianString("vote_faction_neutral"),
        handsRaisedHint = AppSourceTree.russianString("vote_hands_raised_hint"),
    )

    // Task 19, Stage 3, part B: words read from values-ru/strings.xml by key, the same shape
    // GameCardTest already draws — only the fields cardLines below reaches.
    private val archiveWords = ArchiveWords(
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

    private val players = listOf(
        PlayerState(SeatNo(1), "Аня", roleId = BuiltInRoles.SHERIFF),
        PlayerState(SeatNo(2), "Боря", roleId = BuiltInRoles.DOCTOR),
        PlayerState(SeatNo(3), "Вова", roleId = BuiltInRoles.MAFIA),
        PlayerState(SeatNo(4), "Лена", roleId = BuiltInRoles.CIVILIAN),
        PlayerState(SeatNo(5), "Глеб", roleId = BuiltInRoles.CIVILIAN),
    )

    /** Стол, где прозвище взяли **всем**: так проверяется вытеснение, а не соседство. */
    private val nicknamed = SeatNames.of(
        listOf(
            Seat(SeatNo(1), "Аня", nickname = "Тень"),
            Seat(SeatNo(2), "Боря", nickname = "Док"),
            Seat(SeatNo(3), "Вова", nickname = "Крот"),
            Seat(SeatNo(4), "Лена", nickname = "Шум"),
            Seat(SeatNo(5), "Глеб", nickname = "Рысь"),
        ),
        unnamedTemplate = AppSourceTree.russianString("common_seat_unnamed"),
    )

    /** Тот же стол именами — контроль: без прозвищ ни одна строка не имеет права поменяться. */
    private val plain = SeatNames.of(
        players.map { Seat(it.seat, it.name) },
        unnamedTemplate = AppSourceTree.russianString("common_seat_unnamed"),
    )

    /**
     * Род всего стола — чтобы падежные ветки фраз были включены. Именно на включённых ветках
     * и видно, что прозвище их разворачивает: на столе без рода фразы и так назывные,
     * и проверка прошла бы по чужой причине.
     */
    private val genders = mapOf(
        SeatNo(1) to Gender.FEMALE,
        SeatNo(2) to Gender.MALE,
        SeatNo(3) to Gender.MALE,
        SeatNo(4) to Gender.FEMALE,
        SeatNo(5) to Gender.MALE,
    )

    private val outcome = NightOutcome(
        deaths = listOf(Death(SeatNo(4), DeathCause.NIGHT_ATTACK)),
        checks = listOf(CheckResult(SeatNo(1), SeatNo(3), RevealedInfo.OfFaction(Faction.BLACK))),
        blocked = setOf(SeatNo(5)),
        absorbed = emptyList(),
        immortalitySpent = emptySet(),
        voteProtected = setOf(SeatNo(3)),
    )

    private val actions = listOf(
        NightAction(SeatNo(3), BuiltInRoles.MAFIA, abilityIndex = 0, target = SeatNo(4)),
        NightAction(SeatNo(1), BuiltInRoles.SHERIFF, abilityIndex = 0, target = SeatNo(3)),
        NightAction(SeatNo(2), BuiltInRoles.DOCTOR, abilityIndex = 0, target = SeatNo(5)),
    )

    private val nicknames = listOf("Тень", "Док", "Крот", "Шум", "Рысь")

    private fun claims(names: SeatNames): List<String> =
        actions.map { claimText(it.roleId, it.abilityIndex, it.target, catalog, names, nightWords, factionWords) }

    private fun breakdown(names: SeatNames): List<String> =
        buildSections(outcome, actions, players, catalog, names, genders, nightWords, factionWords).flatMap { it.lines }

    private fun aloud(names: SeatNames): List<String> =
        nightAloud(outcome, players, names, genders, nightWords).let { listOf(it.headline, it.phrase) }

    private fun voteLines(names: SeatNames): List<String> = listOf(
        outcomeTitle(VoteOutcome.Decided(VoteStep.Decided(listOf(SeatNo(4)), VoteEnd.ELIMINATED)), emptyList(), names, voteWords),
        outcomeTitle(VoteOutcome.Decided(VoteStep.Decided(emptyList(), VoteEnd.PROTECTED)), listOf(SeatNo(3)), names, voteWords),
        pickerTitle(SeatNo(4), names, voteWords),
        raiseAllQuestionText(listOf(SeatNo(3), SeatNo(4)), names, voteWords),
    )

    private fun cardLines(names: SeatNames): List<String> {
        val event = GameEvent.VoteResolved(day = 2, rounds = emptyList(), eliminated = listOf(SeatNo(4)))
        val phase = voteDayPhase(event, TableConfig(roster = emptyMap()), names, archiveWords)
        return phase!!.sections.flatMap { it.lines }
    }

    private fun everything(names: SeatNames): List<String> =
        claims(names) + breakdown(names) + aloud(names) + voteLines(names) + cardLines(names)

    // ── Само правило ─────────────────────────────────────────────────────────────

    @Test
    fun `прозвище становится первой формой, а второй у него нет вовсе`() {
        assertEquals("Шум", nicknamed.nominative(SeatNo(4)))
        assertNull(nicknamed.accusative(SeatNo(4)), "второй формы у прозвища не бывает")
        assertFalse(nicknamed.declinable(SeatNo(4)))

        // Контроль: без прозвища всё как было — иначе тест прошёл бы на сломанном `accusative`.
        assertEquals("Лена", plain.nominative(SeatNo(4)))
        assertEquals("Лену", plain.accusative(SeatNo(4)))
        assertTrue(plain.declinable(SeatNo(4)))
    }

    /**
     * **Правленая руками вторая форма имени в прозвище не переезжает.** Ведущий поправил
     * «Пётра» на «Петра» один раз за жизнь игрока в клубе — это форма **имени**, и к слову,
     * которое ведущий придумал на сегодняшний вечер, она отношения не имеет.
     */
    @Test
    fun `карточка клуба не одалживает прозвищу свою вторую форму`() {
        val seats = listOf(Seat(SeatNo(1), "Пётр", playerId = "p", nickname = "Крот"))
        val club = listOf(ClubPlayer(id = "p", name = "Пётр", accusative = "Петра", active = true))

        val names = SeatNames.of(seats, club, unnamedTemplate = AppSourceTree.russianString("common_seat_unnamed"))

        assertEquals("Крот", names.nominative(SeatNo(1)))
        assertNull(names.accusative(SeatNo(1)), "«Петра» — форма имени, а место названо прозвищем")
    }

    /**
     * Пустое прозвище — это «не брали», а не «взяли пустое»: место остаётся при имени
     * со всеми его формами. Пробелы в поле пустым прозвищем и остаются.
     */
    @Test
    fun `место без прозвища живёт ровно как раньше`() {
        val names = SeatNames.of(
            listOf(Seat(SeatNo(1), "Лена", nickname = "   ")),
            unnamedTemplate = AppSourceTree.russianString("common_seat_unnamed"),
        )

        assertEquals("Лена", names.nominative(SeatNo(1)))
        assertEquals("Лену", names.accusative(SeatNo(1)))
    }

    // ── Вытеснение по всем экранам ───────────────────────────────────────────────

    @Test
    fun `где прозвище взято, во всех строках стоит оно, а имени из клуба нет`() {
        val lines = everything(nicknamed)

        assertTrue(lines.size >= 12, "строк набралось всего ${lines.size} — тест смотрит не туда")
        assertEquals(
            emptyList(),
            lines.filter { line -> players.any { it.name in line } },
            "имя из клуба доехало до строки, которую ведущий читает вслух: $lines",
        )
        assertEquals(
            emptyList(),
            lines.filter { "мест" in it.lowercase() },
            "прозвище известно — координате в строке места нет (§9г): $lines",
        )
    }

    /**
     * **Ни одна строка не выдумывает прозвищу падеж.** Это и есть та ошибка, ради которой
     * `accusative` стал `String?`: «Шум» → «Шума», «Тень» → «Теньа», «Рысь» → «Рысьа».
     * Первое даже верно, второе и третье не бывают ни в каком падеже — и различить их
     * приложению нечем: правило смотрит на последнюю букву и больше ни на что.
     */
    @Test
    fun `правило падежа к прозвищу не применяется ни в одной строке`() {
        val invented = nicknames.map(::accusativeOf).filterNot { it in nicknames }
        assertEquals(
            listOf("Теньа", "Дока", "Крота", "Шума", "Рысьа"),
            invented,
            "проверка обязана знать, что именно она запрещает",
        )

        val lines = everything(nicknamed)
        assertEquals(
            emptyList(),
            lines.filter { line -> invented.any { it in line } },
            "приложению досочинили вторую форму прозвища: $lines",
        )
    }

    /** Ровно те строки, которые переписаны, — словами, а не «не содержит». */
    @Test
    fun `фразы с прозвищем стали назывными`() {
        assertEquals(
            listOf(
                "Мафия стреляет, цель: Шум",
                "Sheriff проверяет, цель: Крот",
                "Doctor защищает, цель: Рысь",
            ),
            claims(nicknamed),
        )
        assertEquals(
            listOf(
                "Шум · Civilian · выстрел: Мафия",
                "Sheriff, проверка — Крот: Мафия",
                "Кто-то, блокировка — Рысь",
                "Кто-то, прикрытие на завтра — Крот",
            ),
            breakdown(nicknamed),
        )
        assertEquals(listOf("Погибла Шум", "Ночью город потерял: Шум."), aloud(nicknamed))
        assertEquals(
            listOf(
                "Уходит Шум",
                "Под защитой: Крот",
                "Кто голосует, кандидат — Шум",
                "Город поднимает всех: Крот и Шум?",
            ),
            voteLines(nicknamed),
        )
        assertEquals(listOf("Увели: Шум"), cardLines(nicknamed))
    }

    /**
     * **Контроль на обнуление.** Те же фразы на столе без прозвищ обязаны остаться падежными:
     * иначе «назывная конструкция» тихо стала бы единственной, и приложение перестало бы
     * склонять имена вовсе.
     */
    @Test
    fun `без прозвищ те же фразы остались падежными`() {
        assertEquals(
            listOf(
                "Мафия стреляет в Лену",
                "Sheriff проверяет Вову",
                "Doctor защищает Глеба",
            ),
            claims(plain),
        )
        assertEquals(listOf("Погибла Лена", "Ночью город потерял Лену."), aloud(plain))
        assertEquals(
            listOf(
                "Уходит Лена",
                "Под защитой: Вова",
                "Кто голосует за Лену",
                "Город поднимает всех: Вову и Лену?",
            ),
            voteLines(plain),
        )
        assertEquals(listOf("Увели Лену"), cardLines(plain))
    }

    /**
     * **Смешанный стол — один падеж на список.** Хватает одного прозвища среди погибших,
     * чтобы «потерял Лену и Шум» стало фразой в двух падежах: ведущий читает её вслух
     * и спотыкается ровно на середине. Поэтому список целиком уходит в именительный.
     */
    @Test
    fun `список в двух падежах не собирается`() {
        val mixed = SeatNames.of(
            listOf(
                Seat(SeatNo(3), "Вова"),
                Seat(SeatNo(4), "Лена", nickname = "Шум"),
            ),
            unnamedTemplate = AppSourceTree.russianString("common_seat_unnamed"),
        )
        val twoDeaths = outcome.copy(
            deaths = listOf(Death(SeatNo(3), DeathCause.NIGHT_ATTACK), Death(SeatNo(4), DeathCause.NIGHT_ATTACK)),
        )

        assertEquals(
            "Ночью город потерял: Вова и Шум.",
            nightAloud(twoDeaths, players, mixed, genders, nightWords).phrase,
        )
        assertEquals(
            "Город поднимает всех: Вова и Шум?",
            raiseAllQuestionText(listOf(SeatNo(3), SeatNo(4)), mixed, voteWords),
        )
    }
}
