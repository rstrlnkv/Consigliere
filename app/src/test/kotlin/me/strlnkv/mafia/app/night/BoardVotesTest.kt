package me.strlnkv.mafia.app.night

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.archive.ArchiveWords
import me.strlnkv.mafia.app.archive.voteDayPhase
import me.strlnkv.mafia.app.common.SeatNames
import me.strlnkv.mafia.app.common.plural
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.GameEvent
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import me.strlnkv.mafia.engine.VoteRound

/**
 * Сегмент «Голоса» на доске ночи.
 *
 * Вопрос, с которого он начался: **ночью голосов нет — что он показывает?** Ответ читается
 * из событий, а не выдумывается: день, уже сыгранный, записан `VoteResolved`, `VoteSkipped`
 * или `DayEnded`, и пока партия идёт, доска — единственное место, где его вообще видно.
 * Карточка партии лежит в архиве, за главным экраном, куда из партии дороги нет.
 *
 * Поэтому здесь проверяется два утверждения: день на доске **тот же самый**, что в карточке
 * (одна функция на обе), и дни стоят **все**, а не последний.
 */
class BoardVotesTest {

    private val catalog = RoleCatalog.builtIn()

    // Task 19, Stage 3, part B: words read from values-ru/strings.xml by key, never a second,
    // hand-typed copy (AppSourceTree.russianString) — the same shape GameCardTest already draws.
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

    private val table = listOf(
        BuiltInRoles.DON,
        BuiltInRoles.MAFIA,
        BuiltInRoles.SHERIFF,
        BuiltInRoles.CIVILIAN,
        BuiltInRoles.CIVILIAN,
        BuiltInRoles.CIVILIAN,
        BuiltInRoles.CIVILIAN,
        BuiltInRoles.CIVILIAN,
    )

    private val playerNames =
        listOf("Кирилл", "Глеб", "Аня", "Лена", "Олег", "Настя", "Марк", "Ира")

    private fun game(
        roles: List<RoleId> = table,
        firstDayNoVote: Boolean = false,
        skipVoteOnMajority: Boolean = false,
    ): Game {
        val roster = roles.groupingBy { it }.eachCount()
        val game = Game(catalog)
        game.start(
            TableConfig(
                roster = roster,
                firstDayNoVote = firstDayNoVote,
                skipVoteOnMajority = skipVoteOnMajority,
            ),
            roles.mapIndexed { i, _ -> Seat(SeatNo(i + 1), playerNames[i]) },
            roster.keys.map(catalog::role),
        )
        game.assignRoles(roles.mapIndexed { i, role -> SeatNo(i + 1) to role }.toMap())
        return game
    }

    private fun round(votes: Map<Int, Int>, candidates: List<Int> = emptyList()) = VoteRound(
        candidates = candidates.map(::SeatNo),
        votes = votes.entries.associate { SeatNo(it.key) to it.value },
    )

    /** Дни доски: ровно то, что показывает сегмент «Голоса» (см. `BoardVotes`). */
    private fun daysOf(game: Game) = game.events.mapNotNull {
        voteDayPhase(it, game.state.config, namesOf(game), words)
    }

    private fun namesOf(game: Game) =
        SeatNames.of(
            game.state.players.map { Seat(it.seat, it.name) },
            unnamedTemplate = AppSourceTree.russianString("common_seat_unnamed"),
        )

    // Built beside votesText, not through it (Task 19, Stage 3, part B tester fix, M4): a swap
    // of voteOne/voteFew inside votesText must turn this red, which calling votesText from the
    // expected side never would.
    private fun votes(n: Int) = "$n ${plural(n, words.voteOne, words.voteFew, words.voteMany)}"

    // ── Что показывает сегмент ───────────────────────────────────────────────────

    /**
     * **Дни стоят все и в том порядке, в каком шли.** Доска — ведомость, а не сводка:
     * «последний день» ответил бы на вопрос, которого ведущий не задавал, а ошибку
     * в подсчёте замечают и через сутки.
     */
    @Test
    fun `сегмент показывает все дни партии, а не последний`() {
        val game = game()
        game.commitNight(actions = emptyList())
        game.commitVote(listOf(round(candidates = listOf(4, 5), votes = mapOf(4 to 5, 5 to 2))))
        game.commitNight(actions = emptyList())
        game.commitVote(listOf(round(candidates = listOf(6), votes = mapOf(6 to 4))))

        assertEquals(
            listOf(words.dayPhaseTitleTemplate.format(1), words.dayPhaseTitleTemplate.format(2)),
            daysOf(game).map { it.title },
        )

        // Сам сегмент режет список ровно так же, то есть никак: `daysOf` здесь повторяет
        // строку доски, и без этой сверки подрезанный на экране список остался бы зелёным.
        val days = source.substringAfter("val days = remember(").substringBefore("\n")
        assertTrue("events.mapNotNull { voteDayPhase(" in days, "доска собирает дни не по событиям")
        assertTrue(
            "take" !in days && "last" !in days && "drop" !in days,
            "доска подрезала список дней: $days",
        )
    }

    /**
     * Круги и итог дня — теми же словами, что в карточке партии: строку печатает одна
     * функция на оба места (`voteDayPhase`). Вторая копия разошлась бы с первой молча —
     * доску читают в ту же ночь, карточку месяц спустя, и сверять их между собой некому.
     */
    @Test
    fun `день назван теми же словами, что в карточке партии`() {
        val game = game()
        game.commitNight(actions = emptyList())
        game.commitVote(listOf(round(candidates = listOf(4, 5), votes = mapOf(4 to 5, 5 to 2))))

        val day = daysOf(game).single()

        assertEquals(listOf(words.sectionVoting, words.sectionDayOutcome), day.sections.map { it.title })
        assertEquals(
            listOf(
                words.roundTemplate.format(
                    1,
                    listOf(
                        words.seatVotesTemplate.format("Лена", votes(5)),
                        words.seatVotesTemplate.format("Олег", votes(2)),
                    ).joinToString(", "),
                ),
            ),
            day.sections[0].lines,
        )
        assertEquals(listOf(words.eliminatedTemplate.format("Лена", "Лену")), day.sections[1].lines)
    }

    /** Отказ города — не голосование с пустым исходом, и на доске он выглядит иначе. */
    @Test
    fun `отказ города виден на доске отказом, а не пустым днём`() {
        val game = game(skipVoteOnMajority = true)
        game.commitNight(actions = emptyList())
        game.skipVote(votesFor = 6)

        assertEquals(
            listOf(words.cityRefusedVote),
            daysOf(game).single().sections.map { it.title },
        )
    }

    /**
     * Первый день без голосования — правило стола, а не решение ведущего, и день говорит,
     * что он такой по устройству партии.
     */
    @Test
    fun `день без голосования называет причину`() {
        val game = game(firstDayNoVote = true)
        game.commitNight(actions = emptyList())
        game.endDay()

        assertEquals(
            listOf(words.firstDayNoVoteNote),
            daysOf(game).single().lines,
        )
    }

    /**
     * Ночь, рассадка и конец партии в сегмент не приходят: он про дни. Проверяется прямо,
     * а не через счёт дней, — `null` здесь и есть граница функции.
     */
    @Test
    fun `события не про день в сегмент не приходят`() {
        val game = game()
        game.commitNight(actions = emptyList())
        val config = game.state.config
        val names = namesOf(game)

        assertNull(voteDayPhase(game.events.first { it is GameEvent.TableSet }, config, names, words))
        assertNull(voteDayPhase(game.events.first { it is GameEvent.NightResolved }, config, names, words))
    }

    /**
     * **Первая ночь — сегмент пуст, и он это пишет.** Пустое на доске печатается словами
     * (§8): молчащий сегмент заставил бы ведущего гадать, потерялся ли день или его не было.
     */
    @Test
    fun `до первого дня сегмент пуст и подписан словами`() {
        assertEquals(emptyList(), daysOf(game()).map { it.title })
        assertTrue(
            """text = words.boardNoVotesYet,""" in source,
            "пустой сегмент «Голоса» перестал говорить, почему он пуст",
        )
    }

    // ── Одна функция на карточку и на доску ──────────────────────────────────────

    /**
     * Копии текста дня на доске нет: она зовёт разбор карточки, а не пишет свой. Проверяется
     * исходник, потому что копия, заведённая завтра, будет верной завтра и разойдётся молча.
     */
    @Test
    fun `доска не заводит второй копии текста дня`() {
        assertTrue("voteDayPhase(" in source, "the board stopped calling the card's shared day reading")
        assertTrue("voteDayPhase(" in card, "the card stopped calling the shared day reading")
        // The words live in archive/ArchiveWords.kt (CLAUDE.md: a word lives where it was first
        // written); the board reaches them only through voteDayPhase above — neither retyping
        // their Russian text by hand nor formatting the templates itself a second time (CLAUDE.md:
        // anchor a source assertion on the call or the branch, never a bare name — a bare
        // "archiveWords.eliminatedTemplate" stayed green over a hand-typed round-line literal).
        assertTrue(
            "\"Увели " !in source,
            "the board hand-typed the eliminated line instead of reading voteDayPhase's own",
        )
        assertTrue(
            "круг " !in source,
            "the board hand-typed the round line instead of reading voteDayPhase's own",
        )
        assertTrue(
            "eliminatedTemplate.format(" !in source,
            "the board formats the eliminated template itself instead of calling voteDayPhase",
        )
        assertTrue(
            "roundTemplate.format(" !in source,
            "the board formats the round template itself instead of calling voteDayPhase",
        )
    }

    private val root: File = run {
        AppSourceTree.repoRoot()
    }

    private val source: String by lazy { File(root, MAIN + "night/NightBoard.kt").readText() }
    private val card: String by lazy { File(root, MAIN + "archive/GameCard.kt").readText() }

    private companion object {
        const val MAIN = "app/src/main/kotlin/me/strlnkv/mafia/app/"
    }
}
