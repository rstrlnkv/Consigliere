package me.strlnkv.mafia.app.vote

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.common.FakeTextLayout
import me.strlnkv.mafia.app.common.PhaseColumn
import me.strlnkv.mafia.app.common.PhaseWords
import me.strlnkv.mafia.app.common.SeatGridMetrics
import me.strlnkv.mafia.app.common.WakeItem
import me.strlnkv.mafia.app.common.WakeStatus
import me.strlnkv.mafia.app.common.columnStatus
import me.strlnkv.mafia.app.common.currentPhaseIndex
import me.strlnkv.mafia.app.common.phaseTitle
import me.strlnkv.mafia.app.night.NightRhythm
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.GameState
import me.strlnkv.mafia.engine.Phase
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.TableConfig
import me.strlnkv.mafia.engine.VoteResolver

/**
 * Слоты шапки голосования по отдельности: то, чего реестр `PinnedHeaderTest` показать
 * не может.
 *
 * Реестр проверяет утверждение «высота слота не зависит от шага» и требует, чтобы шаги
 * правда различались по высоте, — иначе проверка пуста. Строки счёта различаются
 * не длиной слов, а числом знаков в числах, и подделка замерщика, у которой все знаки
 * одной ширины, разницы не видит. Поэтому здесь проверяется то же правило с другой
 * стороны: **слот покрывает любую строку, какую этот стол может показать**.
 */
class VoteRhythmTest {

    private val layout = FakeTextLayout(width = 312.dp, charWidth = 10.dp, rowHeight = 24.dp)
    private val measure: (String) -> Dp = layout::height

    // Task 19, Stage 3: phaseTitle needs PhaseWords, which has no Context — read from
    // values-ru/ by key, the same shape ClubRecordTest already draws.
    private val phaseWords = PhaseWords(
        block = AppSourceTree.russianString("common_phase_block"),
        black = AppSourceTree.russianString("common_phase_black"),
        neutrals = AppSourceTree.russianString("common_phase_neutrals"),
        checks = AppSourceTree.russianString("common_phase_checks"),
        protection = AppSourceTree.russianString("common_phase_protection"),
        gunman = AppSourceTree.russianString("common_phase_gunman"),
        more = AppSourceTree.russianString("common_phase_more"),
    )

    private fun phaseTitle(decade: Int) = phaseTitle(decade, phaseWords)

    // Task 19, Stage 3: every word VoteRhythm's functions need, read from values-ru/
    // by key — the same shape ClubRecordTest already draws, never a second, hand-typed copy.
    private val words = VoteWords(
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

    // ── Заголовок круга ──────────────────────────────────────────────────────────

    /**
     * Заголовок перестрелки называет фазу и число, а не места. Это и есть «ограничивайте
     * в данных, а не в раскладке»: пока он перечислял места, его длина росла вместе с их
     * числом, и слот пришлось бы считать по набору, которого до дня ещё нет.
     */
    @Test
    fun `заголовок перестрелки не растёт с числом выставленных мест`() {
        val two = VoteRhythm.title(runoff = true, standing = 2, words = words)
        val five = VoteRhythm.title(runoff = true, standing = 5, words = words)

        assertEquals(two.length, five.length, "«$two» и «$five» обязаны быть одной длины")
        assertEquals(words.voting, VoteRhythm.title(runoff = false, standing = 10, words = words))
    }

    @Test
    fun `набор заголовков покрывает и обычный круг, и любую перестрелку`() {
        val titles = VoteRhythm.titles(seats = 10, words = words)

        assertTrue(VoteRhythm.title(runoff = false, standing = 10, words = words) in titles)
        (2..10).forEach { standing ->
            assertTrue(
                VoteRhythm.title(runoff = true, standing = standing, words = words) in titles,
                "перестрелка на $standing местах выпала из набора",
            )
        }
    }

    @Test
    fun `слот заголовка один и тот же на всех кругах дня`() {
        val slots = VoteRhythm.titles(seats = 12, words = words)
            .map { title -> VoteRhythm.titleSlot(title, seats = 12, words = words, measure = measure) }
            .toSet()

        assertEquals(1, slots.size, "заголовок поехал между кругами: $slots")
    }

    // ── Лента кругов ─────────────────────────────────────────────────────────────

    /**
     * **Словарь ленты — дневной.** Разбор макета 11 и его же вёрстка спорят: разбор
     * говорит «те же круги голосования», а нарисована сверху ночная лента с ролями. Прав
     * разбор, и это проверяется здесь: в колонках дня нет ни одной ночной фазы.
     *
     * Ночные заголовки берутся не списком из головы, а тем же [phaseTitle], которым их
     * называет лента ночи: появится шестая декада — проверка её увидит.
     */
    @Test
    fun `лента дня не называет ни одной ночной фазы`() {
        val day = VoteRhythm.circles(runoff = false, raiseAllReached = false, finished = false, words = words)
        val nightTitles = (1..9).map(::phaseTitle).toSet()

        assertEquals(listOf("Круг 1", "Перестрелка", "Поднимать всех"), day.map { it.title })
        day.forEach { column ->
            assertFalse(column.title in nightTitles, "в ленте дня стоит ночная фаза «${column.title}»")
            assertTrue(column.items.isEmpty(), "у круга голосования нет ролей, которые можно показать")
        }
    }

    /**
     * Круг, до которого день дошёл, горит; пройденные потухли; предстоящие ждут — и тухнут
     * вместе с решением дня, потому что уже не понадобятся.
     */
    @Test
    fun `круги горят по одному и тухнут, когда не понадобились`() {
        fun statuses(runoff: Boolean, raiseAll: Boolean, finished: Boolean) =
            VoteRhythm.circles(runoff, raiseAll, finished, words).map { it.status }

        assertEquals(
            listOf(WakeStatus.CURRENT, WakeStatus.FUTURE, WakeStatus.FUTURE),
            statuses(runoff = false, raiseAll = false, finished = false),
            "первый круг идёт, два других ждут",
        )
        assertEquals(
            listOf(WakeStatus.PAST, WakeStatus.CURRENT, WakeStatus.FUTURE),
            statuses(runoff = true, raiseAll = false, finished = false),
            "перестрелка идёт, первый круг пройден",
        )
        assertEquals(
            listOf(WakeStatus.PAST, WakeStatus.PAST, WakeStatus.CURRENT),
            statuses(runoff = true, raiseAll = true, finished = false),
        )
        assertEquals(
            listOf(WakeStatus.CURRENT, WakeStatus.PAST, WakeStatus.PAST),
            statuses(runoff = false, raiseAll = false, finished = true),
            "день решён первым кругом — он и остаётся гореть, а неслучившиеся тухнут",
        )
    }

    /** Лента показывает, где день стоит: горящая колонка ровно одна и находится по ней. */
    @Test
    fun `лента находит текущий круг сама`() {
        assertEquals(0, currentPhaseIndex(VoteRhythm.circles(false, false, false, words)))
        assertEquals(1, currentPhaseIndex(VoteRhythm.circles(true, false, false, words)))
        assertEquals(2, currentPhaseIndex(VoteRhythm.circles(true, true, false, words)))

        VoteRhythm.circles(true, false, false, words).let { circles ->
            assertEquals(1, circles.count { it.status == WakeStatus.CURRENT }, "горящих кругов не один")
        }
    }

    /**
     * **Колонка без заданного состояния ведёт себя ровно как до правки.** Ночь поля
     * `status` не задаёт, и вывод из ролей обязан остаться прежним — иначе лента фаз
     * поменяется на экране, которого эта работа не касалась.
     */
    @Test
    fun `колонка без состояния выводит его из ролей, как и прежде`() {
        val current = PhaseColumn("Чёрные", listOf(wakeItem(WakeStatus.CURRENT)))
        val future = PhaseColumn("Проверки", listOf(wakeItem(WakeStatus.FUTURE)))
        val spent = PhaseColumn("Защита", listOf(wakeItem(WakeStatus.SPENT)))

        assertEquals(WakeStatus.CURRENT, columnStatus(current))
        assertEquals(WakeStatus.FUTURE, columnStatus(future))
        assertEquals(WakeStatus.FUTURE, columnStatus(spent), "ночь различала только текущую и остальные")
        assertEquals(1, currentPhaseIndex(listOf(future, current, spent)))
    }

    private fun wakeItem(status: WakeStatus) = WakeItem(
        faction = null,
        roleName = "Роль",
        wakeOrder = 20,
        status = status,
    )

    /**
     * Полоса ленты — заголовок с линейкой, и считает её **тот же код, что и ночью**.
     * Совпадать двум замерам мало: они обязаны быть одним замером, иначе разойдутся
     * на первой же правке ритма ленты.
     */
    @Test
    fun `полоса ленты дня считается тем же кодом, что и ночью`() {
        listOf(10.dp, 14.dp, 21.dp, 27.dp).forEach { row ->
            assertEquals(
                NightRhythm.SlotRows(ribbonHeadRow = row).ribbonHead,
                VoteRhythm.ribbonSlot(row),
                "полоса разошлась с ночной на строке $row",
            )
        }
        assertEquals(
            VoteRhythm.ribbonSlot(NightRhythm.RIBBON_HEAD_ROW),
            VoteRhythm.ribbonSlot(4.dp),
            "нарисованные 14 dp — пол полосы: ниже него замер её не опускает",
        )
        assertTrue(
            VoteRhythm.ribbonSlot(27.dp) > VoteRhythm.ribbonSlot(14.dp),
            "выросшая от системного шрифта строка обязана растить и полосу",
        )
    }

    // ── Строка отданных голосов ──────────────────────────────────────────────────

    /**
     * Слот «Отдано N из M» снят с самой широкой пары чисел стола, а не с той, что стоит
     * в нём сейчас: число меняется под пальцем ведущего с каждой поднятой рукой.
     */
    @Test
    fun `слот отданных держит любую пару чисел этого стола`() {
        val seats = 12
        val slot = VoteRhythm.castSlot(VoteRhythm.castLine(0, seats, words), seats, words, measure)

        for (cast in 0..seats) {
            for (alive in cast..seats) {
                val line = VoteRhythm.castLine(cast, alive, words)
                assertTrue(measure(line) <= slot, "строка «$line» просит ${measure(line)} при слоте $slot")
                assertEquals(slot, VoteRhythm.castSlot(line, seats, words, measure), "слот поехал на «$line»")
            }
        }
    }

    /** Те же табличные цифры и по той же причине: строка стоит вплотную к цели касания. */
    @Test
    fun `числа в строке отданных набраны табличными цифрами`() {
        assertEquals("tnum", VoteRhythm.castStyle.fontFeatureSettings)
    }

    /**
     * **Ряд снятия не ниже цели касания и не ниже своей подписи.** Первое — про палец,
     * второе — про системный шрифт: подпись, переехавшая на второй ряд, обязана растить ряд,
     * а не выезжать из него.
     */
    @Test
    fun `ряд снятия держит и палец, и выросшую подпись`() {
        assertEquals(48.dp, VoteRhythm.undoRowHeight(20.dp), "ряд ниже цели касания — по кнопке не попасть")
        assertEquals(62.dp, VoteRhythm.undoRowHeight(62.dp), "выросшая подпись обязана растить ряд")
    }

    /**
     * **Две отмены не делят ни одного слова.**
     *
     * Раньше это были «Отменить голос» и «отменить голосование»: одно действие снимает
     * последнюю руку, другое переигрывает весь день, а различить их можно было суффиксом
     * и регистром первой буквы. Боковым зрением в тёмной комнате это одна надпись.
     *
     * Проверяется не пара строк, а **правило**: пересечение слов пусто. Пара строк
     * прошла бы и в прежней редакции — «голос» и «голосование» это разные строки.
     */
    @Test
    fun `две отмены не делят ни одного слова`() {
        // Task 19, Stage 3: `UndoWords` no longer holds constants — read the same words
        // from values-ru/ by key, like the rest of this file's words.
        val undoVote = AppSourceTree.russianString("common_undo_vote")
        val undoDay = AppSourceTree.russianString("common_undo_day")
        assertEquals("снять руку", undoVote)
        assertEquals("переиграть день", undoDay)

        fun words(s: String) = s.lowercase().split(" ", "-").filter { it.length > 2 }.toSet()
        assertEquals(
            emptySet(),
            words(undoVote) intersect words(undoDay),
            "две отмены снова делят слово — в темноте их не различить",
        )
        assertEquals(
            undoVote.first().isUpperCase(),
            undoDay.first().isUpperCase(),
            "две кнопки одной семьи пишутся с разного регистра",
        )
    }

    /**
     * **Список проголосовавших не врёт про состав.**
     *
     * Плитка держала третьей строкой перечисление мест («1 · 2 · 3 · 4 · 5 · 6»), и оно
     * росло с каждой рукой: 71.6 dp в окне 76.7 при шести местах, 83.5 при семи. Обрезка
     * была молчаливой и врала не про длину, а про **состав** — плитка сказала бы
     * «за него 1·2·3·4·5·6», когда голосовали ещё и седьмой с девятым. Семь голосов
     * из десяти живых — обычный исход круга, а не край.
     *
     * Короткая форма отвечает на тот же вопрос и **не растёт**: между шестью и десятью
     * руками разница в один знак, тогда как перечисление прибавляет по 11.9 dp за место.
     */
    @Test
    fun `короткая форма списка рук не растёт со столом`() {
        val MAX_SEATS = 24
        fun seats(n: Int) = (1..n).map(::SeatNo)

        assertEquals("1 рука", VoteRhythm.handsNote(seats(1), words))
        assertEquals("2 руки", VoteRhythm.handsNote(seats(2), words))
        assertEquals("6 рук", VoteRhythm.handsNote(seats(6), words))
        assertEquals("11 рук", VoteRhythm.handsNote(seats(11), words))

        // Перечисление на самом большом столе против короткой формы — в знаках, потому
        // что обе строки идут одним кеглем и одним шрифтом.
        val listed = seats(24).joinToString(" · ") { it.value.toString() }
        assertTrue(
            VoteRhythm.handsNote(seats(24), words).length * 4 < listed.length,
            "короткая форма перестала быть короче перечисления",
        )
        // **Ограничена сверху, а не постоянна.** «24 руки» на знак длиннее «10 рук» —
        // за счёт склонения, а не за счёт числа мест: за столом любого размера строка
        // остаётся семью знаками, тогда как перечисление на двадцати четырёх местах
        // занимает восемьдесят шесть.
        val widest = (1..MAX_SEATS).maxOf { VoteRhythm.handsNote(seats(it), words).length }
        assertTrue(widest <= 7, "короткая форма выросла до $widest знаков — она перестала быть короткой")
    }

    /**
     * **Сетка листа стоит там же, где сетка круга, из которой лист открыли.**
     *
     * Лист выбора открывают нажатием по плитке, и после открытия плитки обязаны остаться
     * под тем же пальцем. Замер на телефоне владельца до правки: ряды круга на 1380 / 1698 /
     * 2016 px, ряды листа на 1523 / 1841 / 2159 — **48.1 dp вниз**, ровно высота ряда
     * «Отдано N из M», которого у листа нет. Обратное обещано на всех шести шагах ночи
     * ([[the-game-screens-on-any-phone#Pinned header slots hold the seat grid still]]), а на стыке дня с его же листом обещание не выполнялось.
     *
     * Проверяется равенство **стопок под сеткой**, а не два числа: обе рамки — `weight(1f)`,
     * и кончаются они там, где начинается то, что под ними. Пара чисел прошла бы и на
     * сегодняшних константах, а разъехались бы они на первой правке зазора.
     */
    @Test
    fun `под сеткой листа и под сеткой круга стоит одна и та же высота`() {
        for (undo in listOf(48.dp, 56.dp, 62.dp, 81.dp)) {
            val round = VoteRhythm.GAP_ABOVE_BUTTON + undo + VoteRhythm.GAP_ABOVE_BUTTON + VoteRhythm.BUTTON
            val sheet = VoteRhythm.sheetGridReserve(undo) + VoteRhythm.PICKER_BUTTON_GAP + VoteRhythm.BUTTON

            assertEquals(round, sheet, "при ряде $undo сетка листа встанет не там, где сетка круга")
        }
    }

    // ── Строка счёта ─────────────────────────────────────────────────────────────

    /**
     * Главное про строку счёта: слот снят с самой широкой строки, какую стол может
     * показать, а не с той, что стоит в нём сейчас. Проверяется перебором **всех** троек
     * чисел, какие на столе бывают, — их немного, и это дешевле любого рассуждения о том,
     * какая цифра шире.
     */
    @Test
    fun `слот счёта держит любой счёт этого стола`() {
        val seats = 10
        val slot = VoteRhythm.scoreSlot(VoteRhythm.scoreLine(0, seats, seats, words), seats, words, measure)

        for (cast in 0..seats * 2) {
            for (alive in 0..seats) {
                for (notVoted in 0..alive) {
                    val line = VoteRhythm.scoreLine(cast, alive, notVoted, words)
                    assertTrue(
                        measure(line) <= slot,
                        "строка «$line» просит ${measure(line)} при слоте $slot",
                    )
                    assertEquals(
                        slot,
                        VoteRhythm.scoreSlot(line, seats, words, measure),
                        "слот поехал на строке «$line»",
                    )
                }
            }
        }
    }

    @Test
    fun `слот счёта отказа города держит любое число поднятых рук`() {
        val seats = 10
        val slot = VoteRhythm.skipScoreSlot(VoteRhythm.skipScoreLine(0, 0, 0, words), seats, words, measure)

        for (raised in 0..seats) {
            for (alive in 0..seats) {
                val line = VoteRhythm.skipScoreLine(raised, alive, alive / 2 + 1, words)
                assertTrue(measure(line) <= slot, "строка «$line» просит ${measure(line)} при слоте $slot")
                assertEquals(slot, VoteRhythm.skipScoreSlot(line, seats, words, measure), "слот поехал на «$line»")
            }
        }
    }

    /** Цифры табличные — иначе строка счёта дёргается по горизонтали при каждом голосе. */
    @Test
    fun `числа в строке счёта набраны табличными цифрами`() {
        assertEquals("tnum", VoteRhythm.scoreStyle.fontFeatureSettings)
    }

    /**
     * Подпись под счётом обязана говорить **то же самое**, что считает движок, а не похожее.
     *
     * Слово «строго» здесь не украшение: `votesFor * 2 > alive` на четверых живых означает,
     * что двух голосов **не хватает**, — ровно половина порог не берёт. Подпись без «строго»
     * читалась бы как «половины достаточно», и ведущий узнал бы правду из отказа.
     *
     * Поэтому проверка не сверяет строку с константой, а гоняет обе границы через движок:
     * разойдутся — упадёт та сторона, которая соврала.
     */
    @Test
    fun `подпись порога говорит то же, что считает движок`() {
        assertTrue("больше половины" in words.skipRule, "порог не назван словами")
        assertTrue("строго" in words.skipRule, "без «строго» ровная половина читается как достаточная")
        assertTrue("мэр весит один" in words.skipRule, "правило мэра стоит только в отказе движка")

        val four = skipTable(alive = 4)
        assertFalse(VoteResolver.skipCarries(four, 2), "ровно половина порог не берёт — «строго» правдиво")
        assertTrue(VoteResolver.skipCarries(four, 3), "больше половины порог берёт")

        val five = skipTable(alive = 5)
        assertFalse(VoteResolver.skipCarries(five, 2))
        assertTrue(VoteResolver.skipCarries(five, 3), "на нечётном столе половина не целая, и три её проходят")
    }

    /**
     * Мэр весит два в голосовании и **один** в отказе — считаются головы. Если это перестанет
     * быть правдой, подпись начнёт врать, а сегодняшний код молча пройдёт мимо.
     */
    @Test
    fun `в отказе мэр весит одну голову, как и обещает подпись`() {
        val withMayor = GameState(
            config = TableConfig(roster = emptyMap()),
            players = listOf(PlayerState(SeatNo(1), "Мэр", roleId = BuiltInRoles.MAYOR)) +
                (2..4).map { PlayerState(SeatNo(it), "И$it", roleId = BuiltInRoles.CIVILIAN) },
            phase = Phase.Day(1),
        )

        assertFalse(VoteResolver.skipCarries(withMayor, 2), "мэр весит два — порог взяли не тем весом")
        assertTrue(VoteResolver.skipCarries(withMayor, 3))
    }

    private fun skipTable(alive: Int) = GameState(
        config = TableConfig(roster = emptyMap()),
        players = (1..alive).map { PlayerState(SeatNo(it), "И$it", roleId = BuiltInRoles.CIVILIAN) },
        phase = Phase.Day(1),
    )

    // ── Лист выбора голосующих ───────────────────────────────────────────────────

    @Test
    fun `слот заголовка листа один на всех кандидатов круга`() {
        // Гость без имени — это один номер, и заголовок у него самый короткий: слот обязан
        // держать не его, а самое длинное имя за столом.
        val names = mapOf(3 to "3 — Александра", 7 to "7 — Ян", 12 to "12")
        val titles = VoteRhythm.voterPickerTitles(names.keys.map(::SeatNo)) { seat ->
            names.getValue(seat.value)
        }

        val slots = titles.map { title -> VoteRhythm.voterPickerTitleSlot(title, titles, measure) }.toSet()

        assertEquals(1, slots.size, "заголовок листа поехал между кандидатами: $slots")
    }

    // ── Лестница уступок ([[the-game-screens-on-any-phone#A short screen is paid for in a fixed order, and refusal is not in it]]) ──

    /**
     * Замеры приёмки на устройстве, стол на шестнадцать мест.
     *
     * Числа сняты `TextMeasurer`-ом — теми же стилями, которыми экран рисуется, и той же
     * плотностью, какую строит платформа: системный масштаб идёт через `FontScaleConverter`,
     * и линейное «кегль × 1.5» дало бы другую строку счёта и другой ряд кнопок. Стоят они
     * здесь затем, чтобы модель раскладки проверялась **тем, что получилось на экране**,
     * а не сама собой.
     *
     * Пересняты целиком после ленты кругов; все прежние сошлись знак в знак, кроме строки
     * дня — про неё сказано у самого поля.
     */
    private fun slots(
        scale15: Boolean = false,
        narrow: Boolean = false,
        skipOffered: Boolean = true,
    ) = VoteRhythm.RoundSlots(
        // 48.67 стояли здесь, пока строку дня теснила кнопка ширмы: на узком экране при
        // масштабе 1.5 она вставала в два ряда. Ширмы нет, строка получила всю ширину
        // и снова встаёт в один — замер даёт цель касания и ничего сверх неё.
        dayRow = 48.dp,
        ribbon = if (scale15) 35.dp else 29.dp,
        title = if (scale15) 68.67.dp else 65.33.dp,
        titleFloor = if (scale15) 68.67.dp else 65.33.dp,
        score = if (scale15) 59.dp else 42.33.dp,
        question = if (scale15) 28.33.dp else 20.33.dp,
        undoRow = if (scale15) 62.dp else 48.dp,
        missedSkip = if (!skipOffered) 0.dp else if (scale15) 95.dp else 44.33.dp,
        button = 56.dp,
        buttonInRow = when {
            scale15 -> 89.67.dp
            narrow -> 67.33.dp
            else -> 56.dp
        },
        skipOffered = skipOffered,
    )

    private val voteFloor = 62.33.dp
    private val voteFloor15 = 81.33.dp

    private fun layout(
        available: Dp,
        screen: Dp,
        slots: VoteRhythm.RoundSlots,
        floor: Dp,
        seats: Int = 16,
    ) = VoteRhythm.layout(
        available = available,
        seats = seats,
        screenWidth = screen,
        chrome = VoteRhythm.roundLadder(slots).map { fit -> VoteRhythm.roundChrome(fit, slots) },
        tileFloor = floor,
    )

    private fun assertDp(expected: Float, actual: Dp, hint: String = "") {
        assertTrue(
            abs(actual.value - expected) < 0.5f,
            "ожидалось $expected dp, получено ${actual.value} dp $hint",
        )
    }

    /**
     * **360 × 640 при масштабе 1.0 — тот самый экран из дефекта.** Было: сетке доставалось
     * 193.7 dp при нужных 216, плитка 72 × 48, имена разрезаны краем плитки, четвёртый ряд
     * срезан. Стало: лестница доходит до последней ступени и отдаёт сетке 294.7 — четыре
     * ряда по 67.7, и плитка держит счёт, имя и подпись целиком.
     */
    @Test
    fun `на 360 x 640 стол встаёт целиком, и плитка держит своё содержимое`() {
        val fit = layout(available = 586.33.dp, screen = 360.dp, slots = slots(), floor = voteFloor)

        assertFalse(fit.strained, "стол помещается — прокручивать нечего")
        assertFalse(fit.grid.sideScroll)
        assertEquals(4, fit.grid.rows)
        assertDp(72f, fit.grid.tileWidth)
        assertDp(67.67f, fit.grid.tileHeight)
        assertTrue(fit.grid.tileHeight >= voteFloor, "плитка ниже своего содержимого — имя срежется")
        assertDp(294.67f, fit.grid.height)
    }

    /**
     * **Лента, вопрос и ряд снятия не отняли у сетки ни одного dp на обеих геометриях
     * приёмки** — и это не совпадение, а следствие того, что на обеих лестница и до них
     * стояла на последней ступени.
     *
     * Проверка утверждает **структуру**, а не два числа: последняя ступень отдаёт всё
     * добавленное, поэтому её шапка равна шапке экрана, на котором ленты нет вовсе.
     * Числа рядом — те же 294.67 и 82.67, что сетка получала до ленты; они падут вместе
     * с любой правкой ритма, а равенство выше — только вместе с порядком ступеней.
     */
    @Test
    fun `на обеих геометриях приёмки лента не забрала у сетки ни dp`() {
        listOf(slots(), slots(scale15 = true)).forEach { slots ->
            val ladder = VoteRhythm.roundLadder(slots)
            val last = ladder.last()

            assertFalse(last.showRibbon, "лента обязана быть отдана на последней ступени")
            assertFalse(last.showQuestion)
            assertFalse(last.showUndo)

            val bare = slots.copy(ribbon = 0.dp, question = 0.dp, undoRow = 0.dp)
            assertEquals(
                VoteRhythm.roundChrome(last, bare),
                VoteRhythm.roundChrome(last, slots),
                "на последней ступени добавленное обязано стоить ноль",
            )
        }

        assertDp(
            294.67f,
            layout(available = 586.33.dp, screen = 360.dp, slots = slots(), floor = voteFloor).space,
            "360 × 640 при масштабе 1.0",
        )
        assertDp(
            82.67f,
            layout(available = 428.dp, screen = 320.dp, slots = slots(scale15 = true), floor = voteFloor15).space,
            "320 × 480 при масштабе 1.5",
        )
    }

    /**
     * **Платят за ленту те экраны, у которых высота была.** На 412 × 892 стол
     * на шестнадцать мест спускается на три ступени и отдаёт вопрос круга; на десяти
     * местах — не платит ничем и показывает шапку целиком.
     *
     * Числа сняты тем же замером, что и остальные: chrome[0] = 574, chrome[3] = 526.
     */
    @Test
    fun `просторный экран платит ступенями, а не сеткой`() {
        val roomy = slots().copy(title = 78.67.dp, titleFloor = 78.67.dp, score = 50.dp, question = 24.dp)

        val full = layout(available = 810.dp, screen = 412.dp, slots = roomy, floor = voteFloor, seats = 16)
        assertEquals(3, full.step, "шестнадцать мест на 412 × 892 отдают вопрос круга и больше ничего")
        assertFalse(full.strained)
        assertEquals(4, full.grid.rows)
        assertDp(284f, full.space)

        val ten = layout(available = 810.dp, screen = 412.dp, slots = roomy, floor = voteFloor, seats = 10)
        assertEquals(0, ten.step, "стол на десять мест показывает шапку целиком: ленту, вопрос и ряд снятия")
        assertFalse(ten.strained)
        assertEquals(3, ten.grid.rows)
    }

    /**
     * **320 × 480 при масштабе 1.5 — экран, где стола не было вовсе.** Сетке доставался
     * 1 dp, и проголосовать было нельзя. Уступки кончаются и здесь, но кончаются они
     * **прокруткой, а не пропажей**: плитка стоит на своём полу, все шестнадцать мест
     * доступны, нижний край растушёван.
     */
    @Test
    fun `на 320 x 480 при крупном шрифте сетка прокручивается, а не пропадает`() {
        val fit = layout(available = 428.dp, screen = 320.dp, slots = slots(scale15 = true), floor = voteFloor15)

        assertTrue(fit.strained, "места и вправду не хватает")
        assertTrue(fit.grid.scrolls, "прокрутка без растушёвки читается как конец стола")
        assertEquals(16, fit.grid.rows * fit.grid.columns, "все места на месте — ни одно не убрано")
        assertDp(81.33f, fit.grid.tileHeight, "плитка встала на свой пол, а не на 48")
        assertTrue(fit.grid.height > fit.space, "сетка выше отданного места — потому и прокручивается")
    }

    /**
     * **Пол содержимого выше потолка пропорции — и побеждает пол.** На 320 dp пропорция
     * 80/72 даёт 68.9, а лицо голосования при масштабе 1.5 просит 81.3. Оставленный потолок
     * означал бы обрезку имени краем плитки: форма плитки — предпочтение, вместимость —
     * требование.
     */
    @Test
    fun `пол содержимого выше потолка пропорции`() {
        val proportional = me.strlnkv.mafia.app.common.SeatGridMetrics.proportionalHeight(62.dp)
        assertTrue(proportional < voteFloor15, "иначе проверка ниже ничего не проверяет: $proportional")

        val fit = layout(available = 900.dp, screen = 320.dp, slots = slots(scale15 = true), floor = voteFloor15)

        assertFalse(fit.strained, "высоты вдоволь")
        assertDp(81.33f, fit.grid.tileHeight, "потолок пропорции поднялся до пола содержимого")
    }

    /**
     * **Порядок уступок фиксирован** ([[the-game-screens-on-any-phone#A short screen is paid for in a fixed order, and refusal is not in it]]): чем больше высоты, тем дешевле раскладка,
     * и ни на одном шаге наоборот. Та же проверка, какой держится лестница мастера ночи, —
     * и та же причина: один и тот же стол на одном и том же телефоне обязан выглядеть
     * одинаково от партии к партии.
     */
    @Test
    fun `цена раскладки не растёт вместе с высотой экрана`() {
        val costs = (380..900 step 4).map { height ->
            layout(available = height.dp, screen = 360.dp, slots = slots(), floor = voteFloor)
                .cost(VoteRhythm.LADDER_STEPS)
        }

        costs.zipWithNext().forEachIndexed { index, (lower, higher) ->
            assertTrue(
                higher <= lower,
                "на ${380 + index * 4} dp раскладка стоила $lower, а на ${384 + index * 4} — $higher",
            )
        }
    }

    /**
     * **Лестница отрабатывает раньше перестройки сетки** ([[the-game-screens-on-any-phone#A short screen is paid for in a fixed order, and refusal is not in it]]): ступени шапки дешевле
     * двух строк с боковой прокруткой, и пока хоть одна ступень спасает четыре ряда,
     * сетку не перестраивают.
     */
    @Test
    fun `шапка платит раньше сетки`() {
        val ladder = VoteRhythm.roundLadder(slots())
        val chrome = ladder.map { fit -> VoteRhythm.roundChrome(fit, slots()) }
        // Высота, на которой нулевая ступень не тянет четыре ряда, а последняя тянет.
        // Плюс dp — не суеверие: ровно на границе бюджет и пол сходятся во float,
        // и «не меньше» решается младшим разрядом, а проверка тут не про него.
        val available = chrome.last() + SeatGridMetrics.gridHeight(4, voteFloor) + 1.dp

        val fit = layout(available = available, screen = 360.dp, slots = slots(), floor = voteFloor)

        assertFalse(fit.grid.sideScroll, "сетку перестроили там, где хватило бы шапки")
        assertFalse(fit.strained)
        assertEquals(4, fit.grid.rows)
        assertTrue(fit.step > 0, "шапка обязана была заплатить")
        assertTrue(
            layout(available = chrome[0] + SeatGridMetrics.gridHeight(4, voteFloor) + 1.dp, screen = 360.dp, slots = slots(), floor = voteFloor).step == 0,
            "на просторном экране лестница обязана стоять на нулевой ступени",
        )
    }

    /**
     * Ступень стоит **ровно то, что стоит убранное**. Числа тут не назначены: они выходят
     * сложением того же ритма, которым экран и рисуется.
     */
    @Test
    fun `каждая ступень стоит ровно то, что на ней отдано`() {
        val slots = slots()
        val chrome = VoteRhythm.roundLadder(slots).map { fit -> VoteRhythm.roundChrome(fit, slots) }

        assertEquals(VoteRhythm.LADDER_STEPS, chrome.size, "ступеней в лестнице не столько, сколько объявлено")
        assertDp(
            16f,
            chrome[0] - chrome[1],
            "первая ступень — два зазора по 16 вместо 8",
        )
        assertEquals(chrome[1], chrome[2], "заголовок мерен в два ряда: отдавать пол нечего")
        assertDp(
            (VoteRhythm.GAP_ABOVE_QUESTION + slots.question).value,
            chrome[2] - chrome[3],
            "третья ступень убирает вопрос круга с его зазором",
        )
        assertDp(
            (VoteRhythm.GAP_ABOVE_BUTTON + slots.button).value,
            chrome[3] - chrome[4],
            "ряд кнопок убирает ровно одну строку кнопки с её зазором",
        )
        assertDp(
            (VoteRhythm.GAP_ABOVE_BUTTON + slots.undoRow).value,
            chrome[4] - chrome[5],
            "пятая ступень убирает ряд снятия голоса с его зазором",
        )
        assertDp(
            (VoteRhythm.GAP_ABOVE_RIBBON + slots.ribbon).value,
            chrome[5] - chrome[6],
            "шестая ступень убирает ленту кругов с её зазором",
        )
        assertDp(
            (VoteRhythm.GAP_ABOVE_BUTTON + slots.missedSkip).value,
            chrome[6] - chrome[7],
            "последняя ступень отдаёт резерв под строку промаха с её зазором",
        )
    }

    /**
     * **Порядок ступеней — не набор флагов, а последовательность.** Раз отданное больше
     * не возвращается: раскладка, где вопрос вернулся после того, как ушла лента, означала бы,
     * что на соседних высотах экрана шапка выглядит по-разному без всякой причины.
     */
    @Test
    fun `ступень ничего не возвращает обратно`() {
        val ladder = VoteRhythm.roundLadder(slots())

        ladder.zipWithNext { lower, higher ->
            assertTrue(lower.showQuestion >= higher.showQuestion, "вопрос вернулся на ступени ${higher.step}")
            assertTrue(lower.showUndo >= higher.showUndo, "ряд снятия вернулся на ступени ${higher.step}")
            assertTrue(lower.showRibbon >= higher.showRibbon, "лента вернулась на ступени ${higher.step}")
            assertTrue(
                lower.reserveMissedSkip >= higher.reserveMissedSkip,
                "резерв вернулся на ступени ${higher.step}",
            )
            assertTrue(lower.buttonsInRow <= higher.buttonsInRow, "кнопки разъехались обратно на ${higher.step}")
        }
        assertEquals(
            listOf(true, true, true, false, false, false, false, false),
            ladder.map { it.showQuestion },
            "вопрос отдаётся третьей ступенью — раньше всего, что вообще убирается",
        )
        assertEquals(
            listOf(true, true, true, true, true, true, false, false),
            ladder.map { it.showRibbon },
            "лента отдаётся предпоследней: заменить её нечем",
        )
    }

    /**
     * Стол, который отказ не предлагает, не платит ни за вторую кнопку, ни за резерв под
     * строку промаха: лестница у него короче на обе ступени, и они ничего не меняют.
     */
    @Test
    fun `стол без отказа не платит за то, чего у него нет`() {
        val slots = slots(skipOffered = false)
        val chrome = VoteRhythm.roundLadder(slots).map { fit -> VoteRhythm.roundChrome(fit, slots) }

        assertEquals(chrome[3], chrome[4], "ряда кнопок из одной кнопки не бывает")
        assertEquals(chrome[6], chrome[7], "резервировать нечего — строки промаха не будет")
    }

    /**
     * У листов лестницы нет, и это не забывчивость: отдавать им нечего. Замер и прокрутка
     * им нужны ровно так же — лестница ([[the-game-screens-on-any-phone#A short screen is paid for in a fixed order, and refusal is not in it]]) стоит везде, где стоит сетка мест.
     */
    @Test
    fun `лист считает ту же сетку одной ступенью`() {
        val chrome = VoteRhythm.pickerChrome(header = 120.dp)
        val fit = VoteRhythm.layout(
            available = 586.33.dp,
            seats = 16,
            screenWidth = 360.dp,
            chrome = listOf(chrome),
            tileFloor = 48.dp,
        )

        assertEquals(0, fit.step)
        assertFalse(fit.strained)
        assertDp(72f, fit.grid.tileWidth, "геометрия листа — та же, что у круга и у ночи")
    }

    /**
     * **Одно слово об одном на весь верхний блок.**
     *
     * Замечание владельца: «слишком много слов „Голосуем", как минимум три в верхней части
     * экрана». Их и было три — заголовок, счёт, вопрос, — и три строки подряд об одном
     * сливаются в одну: ведущий перестаёт читать любую из них.
     *
     * Считается корень, а не подстрока целиком: «голосуем», «голосует» и «голосовали» —
     * одно слово для глаза, и проверка, ищущая точное совпадение, пропустила бы возврат
     * дефекта в первой же переформулировке.
     */
    @Test
    fun `корень «голос» стоит в шапке круга один раз`() {
        val шапка = listOf(
            VoteRhythm.title(runoff = false, standing = 0, words = words),
            VoteRhythm.scoreLine(6, 8, 2, words),
            words.question,
        )
        val сколько = шапка.count { "голос" in it.lowercase() }

        assertEquals(
            1,
            сколько,
            "корень «голос» в шапке $сколько раза: ${шапка.filter { "голос" in it.lowercase() }}",
        )
    }

    /**
     * **Долгое нажатие открывает карточку места, а не сразу лист фолов.**
     *
     * Жест сохранён — он один и тот же во всех фазах, — а ответ на него изменился: лист
     * фолов отвечал на «что с ним сделать», не задав вопроса, хотя вопрос ведущего шире.
     * Карточка называет место, роль и счёт фолов, и фол в ней — одно из действий.
     *
     * Проверка держится за проводку, а не за подписи: подпись можно переписать, и
     * переписанная она прошла бы мимо поиска молча.
     */
    @Test
    fun `долгое нажатие ведёт в слой действий`() {
        val экран = AppSourceTree
            .file("app/src/main/kotlin/me/strlnkv/mafia/app/vote/VoteScreen.kt")
            .readText()

        assertTrue("acting = seat" in экран, "долгое нажатие снова открывает лист фолов")
        assertTrue("actingAt = bounds" in экран, "слой перестал запоминать, над какой плиткой открыт")
        assertTrue("SeatActionLayer(" in экран, "слой действий пропал с круга")
        assertTrue(
            экран.indexOf("SeatActionLayer(") < экран.indexOf("fouling?.let"),
            "слой действий рисуется после листа фолов — лист окажется под ним",
        )
    }

    /**
     * **Карточка встаёт над своей плиткой, а не над серединой экрана.**
     *
     * Решение владельца звучало «немного выше карточки на поле», и «карточки» тут значит
     * той самой. Пока карточка стояла в центре, поднятая на рост плитки, на столе из двух
     * рядов карточка нижнего места открывалась вверху — далеко от того, про кого
     * рассказывает. Найдено на виртуалке: карточки первого и четвёртого места вставали
     * в одну и ту же точку.
     *
     * Проверка держит устройство: положение считается от прямоугольника плитки, а зазор
     * берётся у сетки, а не подбирается числом.
     */
    @Test
    fun `карточка места встаёт над своей плиткой`() {
        val экран = AppSourceTree
            .file("app/src/main/kotlin/me/strlnkv/mafia/app/vote/VoteScreen.kt")
            .readText()

        assertTrue("over: Rect" in экран, "слой перестал знать, над какой плиткой он открыт")
        assertTrue("over.top - gap - cardHeight" in экран, "карточка снова не считается от плитки")
        assertTrue("over.bottom + gap" in экран, "карточка без места сверху перестала опускаться под плитку")
        assertTrue("SeatGridMetrics.GAP" in экран, "зазор карточки перестал браться у сетки")
        assertTrue("offset(y = -CARD_RISE)" !in экран, "карточка вернулась в центр экрана")
    }

    /**
     * **Два способа собрать круг — два разных листа, и экран зовёт ровно один.**
     *
     * Поимённый спрашивает «кто», счёт — «сколько». Один лист с двумя видами показывал бы
     * на половине столов не то, а ветка внутри одного вызова записала бы половину круга
     * мимо: `setVoters` и `setVotes` пишут в разные хранилища, и смешивать их нельзя даже
     * на уровне вызова.
     */
    @Test
    fun `круг счётом собирается своим листом`() {
        val экран = AppSourceTree
            .file("app/src/main/kotlin/me/strlnkv/mafia/app/vote/VoteScreen.kt")
            .readText()

        assertTrue("if (candidate != null && ui.byCount)" in экран, "экран перестал различать способы ввода")
        assertTrue("CountPicker(" in экран, "лист ввода счётом пропал")
        assertTrue("VoterPicker(" in экран, "поимённый лист пропал")
        assertTrue("onSetVotes(candidate, votes)" in экран, "счёт пишется не своим путём")
    }

    /**
     * **Ряд снятия в режиме счёта не рисуется вовсе.** «Отдано N из M» считает поимённые
     * голоса, которых там не бывает: строка показывала «Отдано 0 из 4» рядом с «подано 2»,
     * а кнопке снятия было нечего снимать. Слот при этом нулевой — сетку это не двигает.
     */
    @Test
    fun `в режиме счёта ряда снятия нет`() {
        val screen = AppSourceTree
            .file("app/src/main/kotlin/me/strlnkv/mafia/app/vote/VoteScreen.kt")
            .readText()

        assertTrue(
            "if (!ui.byCount) UndoRow(ui = ui, height = slots.undoRow, words = words, onSetVoters = onSetVoters)" in screen,
            "ряд снятия снова рисуется в режиме счёта",
        )
        assertTrue(
            "undoRow = if (byCount) {" in screen,
            "слот ряда снятия в режиме счёта снова занимает высоту",
        )
    }

    /**
     * **В режиме счёта третьего числа нет.** Счёт про имена ничего не знает: список
     * не проголосовавших там пуст всегда, и строка печатала «молчат 0» — «все высказались»
     * ровно там, где не высказался никто. Найдено на телефоне владельца, у которого
     * «Голоса счётом» включены.
     */
    @Test
    fun `в режиме счёта строка не говорит про молчащих`() {
        assertEquals("подано 0 · живых 4", VoteRhythm.scoreLine(0, 4, null, words))
        assertEquals("подано 3 · живых 4 · молчат 1", VoteRhythm.scoreLine(3, 4, 1, words))

        val screen = AppSourceTree
            .file("app/src/main/kotlin/me/strlnkv/mafia/app/vote/VoteScreen.kt")
            .readText()
        assertTrue(
            "notVoted = if (ui.byCount) null else ui.remainingVoters.size," in screen,
            "экран снова считает молчащих в режиме счёта",
        )
    }
}
