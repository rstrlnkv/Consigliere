package me.strlnkv.mafia.app.vote

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.common.FakeTextLayout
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
        assertTrue("больше половины" in VoteRhythm.SKIP_RULE, "порог не назван словами")
        assertTrue("строго" in VoteRhythm.SKIP_RULE, "без «строго» ровная половина читается как достаточная")
        assertTrue("мэр весит один" in VoteRhythm.SKIP_RULE, "правило мэра стоит только в отказе движка")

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
            phase = Phase.Vote(1),
        )

        assertFalse(VoteResolver.skipCarries(withMayor, 2), "мэр весит два — порог взяли не тем весом")
        assertTrue(VoteResolver.skipCarries(withMayor, 3))
    }

    private fun skipTable(alive: Int) = GameState(
        config = TableConfig(roster = emptyMap()),
        players = (1..alive).map { PlayerState(SeatNo(it), "И$it", roleId = BuiltInRoles.CIVILIAN) },
        phase = Phase.Vote(1),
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
}
