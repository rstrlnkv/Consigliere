package me.strlnkv.mafia.app.vote

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.common.FakeTextLayout
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.VoteWarning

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

    // ── Заголовок круга ──────────────────────────────────────────────────────────

    /**
     * Заголовок перестрелки называет фазу и число, а не места. Это и есть «ограничивайте
     * в данных, а не в раскладке»: пока он перечислял места, его длина росла вместе с их
     * числом, и слот пришлось бы считать по набору, которого до дня ещё нет.
     */
    @Test
    fun `заголовок перестрелки не растёт с числом выставленных мест`() {
        val two = VoteRhythm.title(runoff = true, standing = 2)
        val five = VoteRhythm.title(runoff = true, standing = 5)

        assertEquals(two.length, five.length, "«$two» и «$five» обязаны быть одной длины")
        assertEquals("Голосуем", VoteRhythm.title(runoff = false, standing = 10))
    }

    @Test
    fun `набор заголовков покрывает и обычный круг, и любую перестрелку`() {
        val titles = VoteRhythm.titles(seats = 10)

        assertTrue(VoteRhythm.title(runoff = false, standing = 10) in titles)
        (2..10).forEach { standing ->
            assertTrue(
                VoteRhythm.title(runoff = true, standing = standing) in titles,
                "перестрелка на $standing местах выпала из набора",
            )
        }
    }

    @Test
    fun `слот заголовка один и тот же на всех кругах дня`() {
        val slots = VoteRhythm.titles(seats = 12)
            .map { title -> VoteRhythm.titleSlot(title, seats = 12, measure = measure) }
            .toSet()

        assertEquals(1, slots.size, "заголовок поехал между кругами: $slots")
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
        val slot = VoteRhythm.scoreSlot(VoteRhythm.scoreLine(0, seats, seats), seats, measure)

        for (cast in 0..seats * 2) {
            for (alive in 0..seats) {
                for (notVoted in 0..alive) {
                    val line = VoteRhythm.scoreLine(cast, alive, notVoted)
                    assertTrue(
                        measure(line) <= slot,
                        "строка «$line» просит ${measure(line)} при слоте $slot",
                    )
                    assertEquals(
                        slot,
                        VoteRhythm.scoreSlot(line, seats, measure),
                        "слот поехал на строке «$line»",
                    )
                }
            }
        }
    }

    @Test
    fun `слот счёта отказа города держит любое число поднятых рук`() {
        val seats = 10
        val slot = VoteRhythm.skipScoreSlot(VoteRhythm.skipScoreLine(0, 0, 0), seats, measure)

        for (raised in 0..seats) {
            for (alive in 0..seats) {
                val line = VoteRhythm.skipScoreLine(raised, alive, alive / 2 + 1)
                assertTrue(measure(line) <= slot, "строка «$line» просит ${measure(line)} при слоте $slot")
                assertEquals(slot, VoteRhythm.skipScoreSlot(line, seats, measure), "слот поехал на «$line»")
            }
        }
    }

    /** Цифры табличные — иначе строка счёта дёргается по горизонтали при каждом голосе. */
    @Test
    fun `числа в строке счёта набраны табличными цифрами`() {
        assertEquals("tnum", VoteRhythm.scoreStyle.fontFeatureSettings)
    }

    // ── Строка предупреждения ────────────────────────────────────────────────────

    /**
     * Пустое состояние входит в набор наравне с текстом: слот стоит и тогда, когда сказать
     * нечего. Это ровно то правило, которое на ночи знакомства применили к соседней строке
     * и не применили к этой.
     */
    @Test
    fun `слот предупреждения занят и тогда, когда предупреждать не о чем`() {
        val empty = VoteRhythm.warningSlot("", measure)
        val full = VoteRhythm.warningSlot(VoteRhythm.warningText(VoteWarning.MoreVotesThanPlayers), measure)

        assertEquals(full, empty, "место под предупреждение освободилось — сетка уедет вверх")
        assertTrue(empty > 0.dp)
    }

    @Test
    fun `у каждого предупреждения есть своя фраза, и все они в наборе`() {
        VoteWarning.entries.forEach { warning ->
            val text = VoteRhythm.warningText(warning)
            assertTrue(text.isNotBlank(), "$warning нечего сказать ведущему")
            assertTrue(text in VoteRhythm.warningTexts, "$warning выпало из набора строк слота")
        }
        assertTrue("" in VoteRhythm.warningTexts, "пустое состояние обязано входить в набор")
    }

    @Test
    fun `нет предупреждений — пустая строка, а не отсутствие слота`() {
        assertEquals("", VoteRhythm.warningText(emptyList()))
    }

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
}
