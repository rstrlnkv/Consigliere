package me.strlnkv.mafia.app

import me.strlnkv.mafia.app.common.accusativeOf
import me.strlnkv.mafia.app.common.SeatNames
import me.strlnkv.mafia.app.common.testFactionWords
import me.strlnkv.mafia.app.night.buildSections
import me.strlnkv.mafia.app.night.claimText
import me.strlnkv.mafia.app.night.testNightWords
import me.strlnkv.mafia.app.vote.VoteOutcome
import me.strlnkv.mafia.app.vote.VoteWords
import me.strlnkv.mafia.app.vote.outcomeTitle
import me.strlnkv.mafia.data.ClubPlayer
import me.strlnkv.mafia.data.Gender
import me.strlnkv.mafia.engine.AttackAbsorbed
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.CheckResult
import me.strlnkv.mafia.engine.Death
import me.strlnkv.mafia.engine.DeathCause
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.NightAction
import me.strlnkv.mafia.engine.NightOutcome
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.RevealedInfo
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.Seat
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.VoteEnd
import me.strlnkv.mafia.engine.VoteStep
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Имя вместо места, когда имя известно ([[how-the-words-are-chosen#A name stands where a seat number would]]).
 *
 * Место — координата, и сетка её уже сообщает позицией. «Шериф проверил место 7» заставляет
 * ведущего перевести номер в человека, хотя человек и есть ответ.
 *
 * Проверка двусторонняя, и это не педантизм: правило, проверенное только с одной стороны,
 * ловится обнулением. Строка, в которой никогда нет ни имени, ни номера, прошла бы половину
 * теста, а за живым столом оставила бы ведущего без цели вовсе. Поэтому:
 *
 * - есть имя → в строке имя и **нет** слова «место»;
 * - имени нет → в строке **есть** «место N», и это не ошибка: гость мог сесть без карточки,
 *   а стул мог остаться пустым.
 */
class SeatNameTest {

    private val catalog = RoleCatalog.builtIn()

    // Task 19, Stage 3, part A: words read from values-ru/ by key, the same shape
    // testRoleWords already draws.
    private val nightWords = testNightWords()
    private val factionWords = testFactionWords()

    // Task 19, Stage 3: words read from values-ru/ by key, the same shape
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
        handsCount = { n -> AppSourceTree.russianPlural("vote_hands_count", AppSourceTree.russianQuantity(n)).format(n) },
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

    private val players = listOf(
        PlayerState(SeatNo(1), "Аня", roleId = BuiltInRoles.SHERIFF),
        PlayerState(SeatNo(2), "Боря", roleId = BuiltInRoles.DOCTOR),
        PlayerState(SeatNo(3), "Вова", roleId = BuiltInRoles.MAFIA),
        PlayerState(SeatNo(4), "Лена", roleId = BuiltInRoles.CIVILIAN),
        PlayerState(SeatNo(5), "Глеб", roleId = BuiltInRoles.CIVILIAN),
    )

    private val named = SeatNames.of(
        players.map { Seat(it.seat, it.name) },
        unnamedTemplate = AppSourceTree.russianString("common_seat_unnamed"),
    )

    /**
     * Род всего стола — чтобы в строках стоял винительный падеж, ради которого тест
     * и написан. Без рода разбор переходит на назывную конструкцию с именительным
     * (см. `NightGenderTest`), и падеж проверять было бы не на чем.
     */
    private val genders = mapOf(
        SeatNo(1) to Gender.FEMALE,
        SeatNo(2) to Gender.MALE,
        SeatNo(3) to Gender.MALE,
        SeatNo(4) to Gender.FEMALE,
        SeatNo(5) to Gender.MALE,
    )

    /** Тот же стол, на котором ни одно место не назвали: все пятеро остаются номерами. */
    private val nameless = SeatNames.none(AppSourceTree.russianString("common_seat_unnamed"))

    private val outcome = NightOutcome(
        deaths = listOf(Death(SeatNo(4), DeathCause.NIGHT_ATTACK)),
        checks = listOf(CheckResult(SeatNo(1), SeatNo(3), RevealedInfo.OfFaction(Faction.BLACK))),
        blocked = setOf(SeatNo(5)),
        absorbed = listOf(AttackAbsorbed(target = SeatNo(5), by = SeatNo(2))),
        immortalitySpent = setOf(SeatNo(2)),
        voteProtected = setOf(SeatNo(3)),
    )

    private val actions = listOf(
        NightAction(SeatNo(3), BuiltInRoles.MAFIA, abilityIndex = 0, target = SeatNo(4)),
        NightAction(SeatNo(1), BuiltInRoles.SHERIFF, abilityIndex = 0, target = SeatNo(3)),
        NightAction(SeatNo(2), BuiltInRoles.DOCTOR, abilityIndex = 0, target = SeatNo(5)),
    )

    private fun breakdown(names: SeatNames): List<String> =
        buildSections(outcome, actions, players, catalog, names, genders, nightWords, factionWords).flatMap { it.lines }

    private fun claims(names: SeatNames): List<String> =
        actions.map { claimText(it.roleId, it.abilityIndex, it.target, catalog, names, nightWords, factionWords) }

    private fun voteTitles(names: SeatNames): List<String> = listOf(
        outcomeTitle(VoteOutcome.Decided(VoteStep.Decided(listOf(SeatNo(4)), VoteEnd.ELIMINATED)), emptyList(), names, voteWords),
        outcomeTitle(VoteOutcome.Decided(VoteStep.Decided(emptyList(), VoteEnd.PROTECTED)), listOf(SeatNo(3)), names, voteWords),
    )

    private fun everything(names: SeatNames): List<String> =
        breakdown(names) + claims(names) + voteTitles(names)

    @Test
    fun `где имя известно, в строке стоит имя и нет слова «место»`() {
        val lines = everything(named)

        assertTrue(lines.size >= 10, "строк набралось всего ${lines.size} — тест смотрит не туда")
        assertEquals(
            emptyList(),
            lines.filter { "мест" in it.lowercase() },
            "имя известно — координате в строке места нет ([[how-the-words-are-chosen#A name stands where a seat number would]]): $lines",
        )
        assertTrue(
            lines.all { line -> players.any { it.name in line || it.name.dropLast(1) in line } },
            "в каждой строке про место обязан стоять человек: $lines",
        )
    }

    @Test
    fun `где имени нет, в строке остаётся номер места`() {
        val lines = everything(nameless)

        assertEquals(
            emptyList(),
            lines.filterNot { "мест" in it.lowercase() },
            "имени нет — единственное честное имя стула это его номер: $lines",
        )
    }

    /** Ровно те строки, которые правило называет поимённо ([[how-the-words-are-chosen#A name stands where a seat number would]]). */
    @Test
    fun `разбор и заявки говорят именами в нужном падеже`() {
        assertEquals(
            listOf("Мафия стреляет в Лену", "Sheriff проверяет Вову", "Doctor защищает Глеба"),
            claims(named),
        )
        assertEquals(
            listOf(
                "Лена · Civilian · выстрел: Мафия",
                "Sheriff проверила Вову: Мафия",
                "Doctor закрыл Глеба",
                // Автора блокировки и защиты голосования исход не несёт, а заявки на них
                // тут нет — потому «Кто-то». Нет автора — нет и его рода, и строка сама
                // уходит в назывную конструкцию: цель встаёт в именительный падеж, но
                // именем она названа и там.
                "Кто-то, блокировка — Глеб",
                "Боря",
                "Кто-то, прикрытие на завтра — Вова",
            ),
            breakdown(named),
        )
        assertEquals(listOf("Уходит Лена", "Под защитой: Вова"), voteTitles(named))
    }

    /**
     * Вторая форма имени берётся из карточки клуба, а не выводится правилом заново.
     *
     * Правило намеренно грубое: «Пётр» оно превращает в «Пётра», а верно «Петра». Ради этой
     * одной правки поле и заведено — и если бы строки склоняли имя у себя, правка не доехала
     * бы ни до одной из них, а ведущий читал бы «проверяет Пётра» вслух за столом.
     */
    @Test
    fun `правленая руками форма имени доезжает до строки`() {
        val seats = listOf(Seat(SeatNo(1), "Аня", playerId = "a"), Seat(SeatNo(3), "Пётр", playerId = "p"))
        val club = listOf(
            ClubPlayer(id = "a", name = "Аня", accusative = "Аню", active = true),
            ClubPlayer(id = "p", name = "Пётр", accusative = "Петра", active = true),
        )

        val fromClub = SeatNames.of(seats, club, unnamedTemplate = AppSourceTree.russianString("common_seat_unnamed"))
        assertEquals("Петра", fromClub.accusative(SeatNo(3)))

        // Без карточки остаётся правило — и оно ошибается ровно так, как обещано.
        val byRule = SeatNames.of(seats, unnamedTemplate = AppSourceTree.russianString("common_seat_unnamed"))
        assertEquals("Пётра", byRule.accusative(SeatNo(3)), "правило грубое, и это его известная цена")
    }

    /**
     * Нерусское имя не склоняется вовсе, и это не придирка: клуб владельца записан латиницей,
     * и на приёмке доска читала «Мафия стреляет в Annaа», а мастер — «Дон проверил Dana».
     * Правило приписывало «а» всему, что не кончилось на «а» или «я», а у имени, написанного
     * другим алфавитом, русских падежей нет.
     */
    @Test
    fun `нерусское имя произносится как написано`() {
        val seats = listOf(
            Seat(SeatNo(1), "Anna", playerId = "a"),
            Seat(SeatNo(2), "Eve", playerId = "e"),
            Seat(SeatNo(3), "Gleb"),
        )
        // Догадка в карточке подставлена самим правилом, а не переписана сюда руками: «правил ли
        // ведущий вторую форму» решается здесь сравнением с правилом, и списанная глазами догадка
        // сделала бы проверку зелёной по другой причине, чем нужно.
        val guess = accusativeOf("Anna")
        assertEquals("Anna", guess, "правило не склоняет имя, написанное не кириллицей")

        // Догадка в карточке — не выбор ведущего: она совпадает с правилом.
        // «Ева» у Eve выбрана руками, и её строка обязана взять и склонить.
        val club = listOf(
            ClubPlayer(id = "a", name = "Anna", accusative = guess, active = true),
            ClubPlayer(id = "e", name = "Eve", accusative = "Ева", active = true),
        )
        val names = SeatNames.of(seats, club, unnamedTemplate = AppSourceTree.russianString("common_seat_unnamed"))

        assertEquals("Anna", names.accusative(SeatNo(1)), "догадка правила на латинице не повторяется")
        assertEquals("Ева", names.accusative(SeatNo(2)), "правленая руками форма права всегда")
        assertEquals("Gleb", names.accusative(SeatNo(3)), "гость на латинице тоже не склоняется")
    }

    /** Гость садится за стол без карточки клуба, и это нормальное состояние, а не пробел. */
    @Test
    fun `гость без карточки клуба назван именем, а пустой стул — номером`() {
        val names = SeatNames.of(
            listOf(Seat(SeatNo(1), "Лена"), Seat(SeatNo(2), "")),
            unnamedTemplate = AppSourceTree.russianString("common_seat_unnamed"),
        )

        assertTrue(names.named(SeatNo(1)), "гость сел под своим именем — его и надо звать")
        assertEquals("Лену", names.accusative(SeatNo(1)))

        assertTrue(!names.named(SeatNo(2)), "за пустым стулом имени нет")
        assertEquals("место 2", names.nominative(SeatNo(2)))
        assertEquals("место 2", names.accusative(SeatNo(2)), "у «места» винительный совпадает с именительным")
    }

    /**
     * **Task 19, Stage 3.** An English phone must read an English seat label, not a Russian
     * word inside an English sentence: `unnamedTemplate` carries the caller's own language,
     * and this table asks for the English one explicitly, the same way [seatUnnamedTemplate]
     * is resolved on a real screen.
     */
    @Test
    fun `an English phone names an unnamed seat in English`() {
        val names = SeatNames.of(
            listOf(Seat(SeatNo(1), "Lena"), Seat(SeatNo(2), "")),
            unnamedTemplate = AppSourceTree.englishString("common_seat_unnamed"),
        )

        assertEquals("seat 2", names.nominative(SeatNo(2)))
        assertEquals("seat 2", names.accusative(SeatNo(2)))
    }

    /**
     * **Приписка тёзки не склоняется.** Склоняют имя, «К.» остаётся «К.».
     *
     * Пока приписка стояла внутри `Seat.name`, правило винительного склоняло её вместе
     * с именем, и доска ночи говорила «Шериф проверяет Никита К.а». Найдено на телефоне
     * владельца, где за столом сидели два настоящих Никиты.
     */
    @Test
    fun `приписка тёзки не склоняется вместе с именем`() {
        val table = SeatNames.of(
            listOf(
                Seat(SeatNo(1), "Никита", mark = "К."),
                Seat(SeatNo(2), "Никита", mark = "В."),
                Seat(SeatNo(3), "Глеб"),
            ),
            unnamedTemplate = AppSourceTree.russianString("common_seat_unnamed"),
        )

        assertEquals("Никита К.", table.nominative(SeatNo(1)))
        assertEquals("Никиту К.", table.accusative(SeatNo(1)))
        assertEquals("Никиту В.", table.accusative(SeatNo(2)))
        assertEquals("Глеба", table.accusative(SeatNo(3)), "место без тёзки приписки не получает")
    }

    /** Прозвище приписки не носит: различать им и так нечего, а склонять его нечем. */
    @Test
    fun `прозвищу приписка не достаётся`() {
        val table = SeatNames.of(
            listOf(Seat(SeatNo(1), "Никита", nickname = "Шум", mark = "К.")),
            unnamedTemplate = AppSourceTree.russianString("common_seat_unnamed"),
        )

        assertEquals("Шум", table.nominative(SeatNo(1)))
        assertNull(table.accusative(SeatNo(1)), "у прозвища второй формы не бывает")
    }
}
