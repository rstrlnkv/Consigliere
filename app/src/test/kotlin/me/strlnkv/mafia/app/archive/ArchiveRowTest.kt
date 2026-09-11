package me.strlnkv.mafia.app.archive

import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.common.plural
import me.strlnkv.mafia.app.common.testFactionWords
import me.strlnkv.mafia.engine.EndingCause
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.GameEnding
import me.strlnkv.mafia.engine.Phase

/**
 * Что видно в строке архива с одного взгляда.
 *
 * Два утверждения, и оба про беглое чтение. **Строку ведёт фракционный знак**: три силуэта
 * дают списку опору, которой у него не было, — вечер, где три ромба подряд, виден не читая,
 * а «победила мафия» вдоль всего списка читать приходится. И **заголовок вечера считает
 * партии**: вечер — та единица, которой ведущий помнит свою историю.
 *
 * Слова при этом никуда не делись: победитель назван подписью знака для TalkBack. Знак
 * экономит место на экране, а не смысл, — то же правило, что у знака в строке списка.
 */
class ArchiveRowTest {

    private val zone = ZoneId.of("Europe/Moscow")
    private val today = LocalDate.of(2026, 8, 30)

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

    private val factionWords = testFactionWords()


    private fun entry(outcome: ArchiveOutcome, players: Int = 10) = ArchiveEntry(
        id = "g1",
        // 30 августа 2026, 21:00 по Москве.
        startedAt = LocalDate.of(2026, 8, 30).atTime(21, 0).atZone(zone).toInstant().toEpochMilli(),
        playerCount = players,
        finished = outcome is ArchiveOutcome.Ended,
        outcome = outcome,
    )

    private val ended = ArchiveOutcome.Ended(GameEnding(Faction.BLACK, EndingCause.PARITY, Phase.Night(4)))

    private fun heading(date: LocalDate, games: Int) =
        "${eveningTitle(date, today, words)} · $games ${plural(games, words.gameOne, words.gameFew, words.gameMany)}"

    // ── Заголовок вечера ─────────────────────────────────────────────────────────

    @Test
    fun `заголовок вечера считает партии`() {
        assertEquals(heading(today, 3), eveningHeading(today, today, games = 3, words = words))
        assertEquals(heading(today.minusDays(1), 1), eveningHeading(today.minusDays(1), today, games = 1, words = words))
        assertEquals(
            heading(LocalDate.of(2026, 8, 27), 4),
            eveningHeading(LocalDate.of(2026, 8, 27), today, games = 4, words = words),
        )
        assertEquals(
            heading(LocalDate.of(2025, 8, 27), 5),
            eveningHeading(LocalDate.of(2025, 8, 27), today, games = 5, words = words),
        )
    }

    /** Одиннадцать партий за вечер — «партий», как и везде: правило склонения одно на приложение. */
    @Test
    fun `счёт партий склоняется тем же правилом, что и всюду`() {
        assertEquals(heading(today, 11), eveningHeading(today, today, games = 11, words = words))
        assertEquals(heading(today, 21), eveningHeading(today, today, games = 21, words = words))
    }

    // ── Первая строка партии ─────────────────────────────────────────────────────

    /**
     * Победителя в первой строке больше нет — его называет знак. Проверяется по всем четырём
     * исходам сразу, а не по одному: словарь `winnerText` закрыт фракциями движка, и пятый
     * победитель, просочившийся в строку, должен уронить тест, а не разъехаться молча.
     */
    @Test
    fun `первая строка называет победителя одним словом`() {
        val red = AppSourceTree.russianString("common_faction_label_red")
        val black = AppSourceTree.russianString("common_faction_label_black")
        assertEquals("$red · 21:00 · ${playersText(10, words)}", gameLine(entry(ended(Faction.RED)), zone, words, factionWords))
        assertEquals("$black · 21:00 · ${playersText(10, words)}", gameLine(entry(ended(Faction.BLACK)), zone, words, factionWords))
    }

    /**
     * У прерванной партии победителя нет вовсе, и строка не выдумывает его: она начинается
     * временем, как начиналась раньше у всех.
     */
    @Test
    fun `у прерванной партии слова победителя нет`() {
        assertEquals(
            "21:00 · ${playersText(10, words)}",
            gameLine(entry(ArchiveOutcome.Interrupted(Phase.Night(1))), zone, words, factionWords),
        )
    }


    // ── Знак победителя ──────────────────────────────────────────────────────────

    @Test
    fun `знак победителя ведёт строку архива`() {
        val screen = source("archive/ArchiveScreen.kt").readText()

        assertTrue("WinnerMark(" in screen, "строка архива осталась без знака победителя")
        assertTrue(
            "FactionGlyph(" in screen,
            "знак обязан быть тем же, что на плитках: второй экземпляр силуэтов разойдётся с первым",
        )
    }

    /**
     * Знак без подписи — знак, которого нет для TalkBack: экран прочитался бы вслух так,
     * будто победителя у партии не было вовсе.
     */
    @Test
    fun `у знака есть подпись словами`() {
        val screen = source("archive/ArchiveScreen.kt").readText()

        assertTrue("contentDescription" in screen, "знак победителя онемел для TalkBack")
        assertTrue("markLabel(" in screen, "подпись обязана приходить из словаря, а не собираться в вёрстке")
    }

    /**
     * Что скажет TalkBack на месте знака. Три исхода строки, и молчащего среди них нет:
     * слот знака у партии без победителя пуст на вид, но не на слух.
     */
    @Test
    fun `подпись знака есть у каждого исхода строки`() {
        assertEquals(words.winnerBlack, markLabel(ended, words))
        assertEquals(
            words.winnerRed,
            markLabel(ArchiveOutcome.Ended(GameEnding(Faction.RED, EndingCause.TABLE_CLEARED, Phase.Night(2))), words),
        )
        assertEquals(
            words.draw,
            markLabel(ArchiveOutcome.Ended(GameEnding(null, EndingCause.NO_ONE_ALIVE, Phase.Night(2))), words),
        )
        assertEquals(words.markUnfinished, markLabel(ArchiveOutcome.Interrupted(Phase.Night(2)), words))
        assertEquals(words.markUnreadable, markLabel(ArchiveOutcome.Unreadable(recordedByNewerBuild = true), words))
    }

    /** Словарь победителей закрыт фракциями движка плюс ничья, и цвета в нём нет. */
    @Test
    fun `победитель назван выводом, а не цветом`() {
        val colours = Regex("чёрн|черн|красн", RegexOption.IGNORE_CASE)
        val said = Faction.entries.map { winnerText(it, words) } + winnerText(null, words)

        assertEquals(4, said.toSet().size, "у каждого исхода своё слово")
        for (line in said) {
            assertFalse(colours.containsMatchIn(line), "«$line» называет цвет вместо вывода")
        }
    }

    private fun source(path: String): File = File(sourceRoot, path).also {
        assertTrue(it.isFile, "не найден ${it.path} — проверка смотрит в пустоту")
    }

    private val sourceRoot: File = AppSourceTree.root(SOURCE_PATH)

    private companion object {
        const val SOURCE_PATH = "app/src/main/kotlin/me/strlnkv/mafia/app"
    }

    /** Доигранная партия с названным победителем. */
    private fun ended(winner: Faction?) =
        ArchiveOutcome.Ended(GameEnding(winner, EndingCause.PARITY, Phase.Night(4)))
}
