package me.strlnkv.mafia.app.archive

import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.common.GenderedPhrase
import me.strlnkv.mafia.app.common.plural
import me.strlnkv.mafia.app.common.testFactionWords
import me.strlnkv.mafia.app.night.testNightWords
import me.strlnkv.mafia.app.over.SeatFateWords
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.Game
import me.strlnkv.mafia.engine.GameEvent
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.NightResolver
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import me.strlnkv.mafia.engine.VoteRound
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Карточка партии проверяется на настоящих партиях, а не на собранном руками списке событий:
 * она читает ровно то, что движок записал, и подделанная история проверила бы сам тест.
 *
 * Главное, что здесь пришпилено, — три вещи, которые ломаются молча:
 *
 * 1. Фраза про конец партии берётся из `ArchiveText`, и только оттуда. Дизайн-сессия поймала
 *    карточку с шапкой «ночь 4» при строке архива «паритет на четвёртой ночи»: короткая
 *    формулировка выбросила не длину, а причину — то единственное, ради чего `GameEnding`
 *    заводился.
 * 2. Пропуск дня отличается от «голосовали и никого не увели». Ради этого различия и заведено
 *    отдельное событие `VoteSkipped`; карточка — единственное место, где различие видно глазом.
 * 3. Незакрытая партия открывается и не притворяется доигранной.
 */
class GameCardTest {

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

    // Task 19, Stage 3, part A: words read from values-ru/strings.xml by key, the same shape
    // testRoleWords already draws.
    private val nightWords = testNightWords()
    private val factionWords = testFactionWords()

    private fun game(
        roles: List<RoleId>,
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
            // Имена, а не «Игрок N»: карточка называет игроков по именам (§9г), и вторая
            // форма («увели Борю») выводится правилом из первой. Все десять кончаются
            // на гласную, где правило точно, — крупность правила проверяет `AccusativeTest`,
            // а не этот тест.
            roles.mapIndexed { i, _ -> Seat(SeatNo(i + 1), NAMES[i]) },
            roster.keys.map(catalog::role),
        )
        game.assignRoles(roles.mapIndexed { i, role -> SeatNo(i + 1) to role }.toMap())
        return game
    }

    private fun act(seat: Int, role: RoleId, target: Int, ability: Int = 0) =
        NightAction(SeatNo(seat), role, abilityIndex = ability, target = SeatNo(target))

    private fun round(votes: Map<Int, Int>, candidates: List<Int> = emptyList()) = VoteRound(
        candidates = candidates.map(::SeatNo),
        votes = votes.entries.associate { SeatNo(it.key) to it.value },
    )

    /**
     * Партия, доигранная до конца, — с ней и сверяется всё остальное.
     *
     * Клуб пуст: места стола здесь без `playerId`, то есть гости, и рода у них нет.
     * Раскрытие внизу карточки говорит о них формами без рода — см. `GameOverScreenTest`.
     */
    private fun ended(game: Game) = gameCard(
        game.events, ArchiveOutcome.Ended(checkNotNull(game.ending())), emptyList(), words, fateWords, nightWords, factionWords,
    )

    private fun interrupted(game: Game) = gameCard(
        game.events, ArchiveOutcome.Interrupted(game.state.phase), emptyList(), words, fateWords, nightWords, factionWords,
    )

    private fun phase(card: GameCard, title: String): CardPhase =
        card.phases.first { it.title == title }

    private fun linesOf(phase: CardPhase, section: String): List<String> =
        phase.sections.first { it.title == section }.lines

    // Built beside votesText, not through it (Task 19, Stage 3, part B tester fix, M4): a swap
    // of voteOne/voteFew inside votesText must turn this red, which calling votesText from the
    // expected side never would.
    private fun votes(n: Int) = "$n ${plural(n, words.voteOne, words.voteFew, words.voteMany)}"

    /**
     * Стол на десятерых с тремя ночами: мафия на десятом месте, город уводит её на третий день.
     * По дороге — обычное голосование, отказ города голосовать и ещё одна ночь.
     */
    private fun tenSeatsThreeNights(): Game {
        val game = game(List(9) { BuiltInRoles.CIVILIAN } + BuiltInRoles.MAFIA, skipVoteOnMajority = true)
        game.commitNight(listOf(act(10, BuiltInRoles.MAFIA, target = 1)))
        game.commitVote(listOf(round(mapOf(2 to 5))))
        game.commitNight(listOf(act(10, BuiltInRoles.MAFIA, target = 3)))
        game.skipVote(votesFor = 4)
        game.commitNight(listOf(act(10, BuiltInRoles.MAFIA, target = 4)))
        game.commitVote(listOf(round(mapOf(10 to 4))))
        game.finish()
        return game
    }

    @Test
    fun `a ten seat game unrolls into its phases in order`() {
        val card = ended(tenSeatsThreeNights())

        assertEquals(
            listOf(
                words.phaseTitleSeating,
                words.phaseTitleNightTemplate.format(1),
                words.dayPhaseTitleTemplate.format(1),
                words.phaseTitleNightTemplate.format(2),
                words.dayPhaseTitleTemplate.format(2),
                words.phaseTitleNightTemplate.format(3),
                words.dayPhaseTitleTemplate.format(3),
                words.phaseTitleGameFinished,
            ),
            card.phases.map { it.title },
        )
        assertTrue(card.finished, "партия доиграна — карточка обязана это знать")
        assertEquals(cardCounters(seats = 10, nights = 3, events = 9, words = words), card.counters)
    }

    /** Пустая точка на спине — фаза без выбывших. Заполненная — кто-то ушёл со стола. */
    @Test
    fun `a phase knows whether anyone left the table in it`() {
        val card = ended(tenSeatsThreeNights())

        assertEquals(listOf(SeatNo(1)), phase(card, words.phaseTitleNightTemplate.format(1)).gone)
        assertEquals(listOf(SeatNo(2)), phase(card, words.dayPhaseTitleTemplate.format(1)).gone)
        assertEquals(
            emptyList(),
            phase(card, words.dayPhaseTitleTemplate.format(2)).gone,
            "город отказался голосовать — никто не выбыл",
        )
        assertEquals(emptyList(), phase(card, words.phaseTitleSeating).gone)
    }

    /** Ночь без заявок читается как пересказ смертей; заявки — половина того, что вспоминают. */
    @Test
    fun `a night shows both the claims and what came of them`() {
        val game = game(listOf(BuiltInRoles.MAFIA, BuiltInRoles.SHERIFF) + List(4) { BuiltInRoles.CIVILIAN })
        game.commitNight(
            listOf(
                act(1, BuiltInRoles.MAFIA, target = 3),
                act(2, BuiltInRoles.SHERIFF, target = 1),
            ),
        )
        val night = phase(interrupted(game), words.phaseTitleNightTemplate.format(1))

        assertEquals(
            listOf("Мафия стреляет в Вову", "Sheriff проверяет Аню"),
            linesOf(night, words.sectionClaims),
        )
        // Клуба у этой карточки нет, значит нет и рода: разбор говорит назывной
        // конструкцией, а не мужской формой на всякий случай (см. `NightGenderTest`).
        assertEquals(listOf("Вова · Civilian · выстрел: Мафия"), linesOf(night, "Погибшие"))
        assertEquals(listOf("Sheriff, проверка — Аня: Мафия"), linesOf(night, "Проверки"))
    }

    /**
     * Одна заявка на строку, а не одна на стрелявшего: троих мафиози увела бы в три «Мафия стреляет».
     *
     * Фасад с 2026-09-02 такую ночь не принимает (фракция ходит один раз), но в архивах,
     * записанных раньше, две руки одной фракции лежат, и карточка обязана их читать. Событие
     * поэтому кладётся в ленту напрямую, минуя фасад — как оно лежит в старой записи.
     */
    @Test
    fun `one collective shot is one claim, however many hands it had`() {
        val game = game(listOf(BuiltInRoles.MAFIA, BuiltInRoles.MAFIA) + List(4) { BuiltInRoles.CIVILIAN })
        val hands = listOf(
            act(1, BuiltInRoles.MAFIA, target = 5),
            act(2, BuiltInRoles.MAFIA, target = 5),
        )
        game.apply(GameEvent.NightResolved(1, hands, NightResolver.resolve(game.state, catalog, hands)))

        assertEquals(
            listOf("Мафия стреляет в Диму"),
            linesOf(phase(interrupted(game), words.phaseTitleNightTemplate.format(1)), words.sectionClaims),
        )
    }

    @Test
    fun `a day shows the rounds it took and who was taken away`() {
        val game = game(List(5) { BuiltInRoles.CIVILIAN } + BuiltInRoles.MAFIA)
        game.commitNight(listOf(act(6, BuiltInRoles.MAFIA, target = 5)))
        game.commitVote(
            listOf(
                round(mapOf(2 to 2, 3 to 2)),
                round(mapOf(2 to 3), candidates = listOf(2, 3)),
            ),
        )
        val day = phase(interrupted(game), words.dayPhaseTitleTemplate.format(1))

        assertEquals(
            listOf(
                words.roundTemplate.format(
                    1,
                    listOf(
                        words.seatVotesTemplate.format("Боря", votes(2)),
                        words.seatVotesTemplate.format("Вова", votes(2)),
                    ).joinToString(", "),
                ),
                words.roundTemplate.format(
                    2,
                    listOf(
                        words.seatVotesTemplate.format("Боря", votes(3)),
                        words.seatVotesTemplate.format("Вова", votes(0)),
                    ).joinToString(", "),
                ),
            ),
            linesOf(day, words.sectionVoting),
        )
        assertEquals(listOf(words.eliminatedTemplate.format("Боря", "Борю")), linesOf(day, words.sectionDayOutcome))
    }

    /**
     * Task 19, Stage 3, part B tester fix (F1): an English phone reads the eliminated name in
     * the nominative. `eliminatedTemplate` used to receive the accusative alone, so a Cyrillic
     * name read "Eliminated Борю" on an English phone instead of "Eliminated Боря" — the call
     * now passes both forms, and English's own copy is the one that reads the nominative.
     */
    @Test
    fun `an English card names an eliminated seat in the nominative, not the accusative`() {
        val english = words.copy(
            dayPhaseTitleTemplate = AppSourceTree.englishString("archive_day_phase_title_template"),
            sectionDayOutcome = AppSourceTree.englishString("archive_section_day_outcome"),
            eliminatedTemplate = AppSourceTree.englishString("archive_eliminated_template"),
        )
        val game = game(List(5) { BuiltInRoles.CIVILIAN } + BuiltInRoles.MAFIA)
        game.commitNight(listOf(act(6, BuiltInRoles.MAFIA, target = 5)))
        game.commitVote(listOf(round(mapOf(2 to 5))))
        val card = gameCard(
            game.events, ArchiveOutcome.Interrupted(game.state.phase), emptyList(), english, fateWords, nightWords, factionWords,
        )
        val day = phase(card, english.dayPhaseTitleTemplate.format(1))

        assertEquals(listOf("Eliminated Боря"), linesOf(day, english.sectionDayOutcome))
    }

    /**
     * То самое различие, ради которого заведено `VoteSkipped`. Голосование, никого не уведшее,
     * и день, в который город голосовать отказался, — разные дни, и в карточке они разные.
     */
    @Test
    fun `a skipped day does not read like a vote that took nobody`() {
        val skipped = game(List(5) { BuiltInRoles.CIVILIAN } + BuiltInRoles.MAFIA, skipVoteOnMajority = true)
        skipped.commitNight(listOf(act(6, BuiltInRoles.MAFIA, target = 5)))
        skipped.skipVote(votesFor = 3)

        val voted = game(List(5) { BuiltInRoles.CIVILIAN } + BuiltInRoles.MAFIA)
        voted.commitNight(listOf(act(6, BuiltInRoles.MAFIA, target = 5)))
        voted.commitVote(listOf(round(emptyMap())))

        val skippedDay = phase(interrupted(skipped), words.dayPhaseTitleTemplate.format(1))
        val votedDay = phase(interrupted(voted), words.dayPhaseTitleTemplate.format(1))

        assertEquals(listOf(words.cityRefusedVote), skippedDay.sections.map { it.title })
        assertEquals(
            listOf(words.refusalVotesTemplate.format(votes(3))),
            linesOf(skippedDay, words.cityRefusedVote),
        )

        assertEquals(listOf(words.sectionVoting, words.sectionDayOutcome), votedDay.sections.map { it.title })
        assertEquals(listOf(words.nobodyEliminated), linesOf(votedDay, words.sectionDayOutcome))
    }

    /** Третий вид дня: голосования не было вовсе — так собран стол или так решил ведущий. */
    @Test
    fun `a day that never came to a vote says so in its own words`() {
        val game = game(List(5) { BuiltInRoles.CIVILIAN } + BuiltInRoles.MAFIA, firstDayNoVote = true)
        game.commitNight(listOf(act(6, BuiltInRoles.MAFIA, target = 5)))
        game.endDay()

        val day = phase(interrupted(game), words.dayPhaseTitleTemplate.format(1))
        assertEquals(emptyList(), day.sections.map { it.title })
        assertEquals(listOf(words.firstDayNoVoteNote), day.lines)
    }

    /**
     * Фраза одна на все экраны. Строка архива для этой же партии — «паритет на четвёртой ночи»,
     * и карточка обязана сказать ровно то же самое: своя формулировка выбросила бы причину.
     */
    @Test
    fun `the card says why the game ended in the archive's own words`() {
        val game = game(List(5) { BuiltInRoles.CIVILIAN } + BuiltInRoles.MAFIA)
        for (target in listOf(1, 2, 3)) {
            game.commitNight(listOf(act(6, BuiltInRoles.MAFIA, target = target)))
            game.endDay()
        }
        game.commitNight(listOf(act(6, BuiltInRoles.MAFIA, target = 4)))
        game.finish()

        val outcome = ArchiveOutcome.Ended(checkNotNull(game.ending()))
        val card = gameCard(game.events, outcome, emptyList(), words, fateWords, nightWords, factionWords)

        assertEquals(outcomeLine(outcome, words), card.outcome)
        assertEquals(
            words.causeParityTemplate.format(words.atNightTemplate.format(words.nightOrdinals[3])),
            card.outcome,
        )
        assertEquals(words.winnerBlack, card.winner)
    }

    /** Роли раскрыты внизу карточки — партия кончилась, скрывать нечего. */
    @Test
    fun `the card reveals every seat with its role and fate`() {
        val card = ended(tenSeatsThreeNights())

        assertEquals((1..10).toList(), card.fates.map { it.seat.value })
        assertEquals("Mafia", card.fates.first { it.seat == SeatNo(10) }.roleName)
        // Стол из гостей: рода нет ни у кого, и судьба называется без рода.
        assertEquals(fateWords.killedAtTemplate.genderless.format(1), card.fates.first { it.seat == SeatNo(1) }.fate)
        assertEquals(fateWords.votedOutAtTemplate.genderless.format(1), card.fates.first { it.seat == SeatNo(2) }.fate)
        assertEquals(fateWords.votedOutAtTemplate.genderless.format(3), card.fates.first { it.seat == SeatNo(10) }.fate)
        assertEquals(fateWords.alive.genderless, card.fates.first { it.seat == SeatNo(9) }.fate)
    }

    /**
     * Незакрытая партия открывается тоже. Она показывает то, что успело случиться, и не
     * дописывает конца: ни «Конца партии» на спине, ни победителя в шапке.
     */
    @Test
    fun `an unfinished game opens and does not pretend to be finished`() {
        val game = game(List(3) { BuiltInRoles.CIVILIAN } + BuiltInRoles.MAFIA)
        game.commitNight(listOf(act(4, BuiltInRoles.MAFIA, target = 1)))
        game.endDay()

        val card = interrupted(game)

        assertEquals(
            listOf(words.phaseTitleSeating, words.phaseTitleNightTemplate.format(1), words.dayPhaseTitleTemplate.format(1)),
            card.phases.map { it.title },
        )
        assertFalse(card.finished, "партия не доиграна — карточка не имеет права это скрывать")
        assertEquals(null, card.winner)
        assertEquals(
            words.interruptedTemplate.format(words.atNightTemplate.format(words.nightOrdinals[1])),
            card.outcome,
        )
        assertEquals(listOf(SeatNo(1)), phase(card, words.phaseTitleNightTemplate.format(1)).gone)
    }

    /** Рассадка — первая фаза, и она называет, кто где сидел: карточку читают по местам. */
    @Test
    fun `the seating phase names who sat where`() {
        val card = ended(tenSeatsThreeNights())
        val seating = card.phases.first()

        assertEquals(words.phaseTitleSeating, seating.title)
        // Рассадка — та самая фаза, где место и есть предмет разговора: номер тут остаётся.
        assertEquals(words.seatLineTemplate.format(1, "Аня"), seating.lines.first())
        assertEquals(10, seating.lines.size)
    }

    private companion object {
        val NAMES = listOf("Аня", "Боря", "Вова", "Гена", "Дима", "Женя", "Зина", "Клава", "Лена", "Мила")
    }
}
