package me.strlnkv.mafia.app.night

import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.app.theme.TypeMetrics

/**
 * Ряд сегментов доски против макета 09 — **словами макета, а не пересказом**.
 *
 * Проверка читает `screens.html` и сверяет с исходником: пересказанное требование живёт
 * ровно до первой правки макета, и заметить расхождение по снимку экрана нечем — три
 * осмысленных слова читаются осмысленно в любой редакции.
 */
class BoardSegmentTest {

    private val words = testNightWords()

    // ── Три сегмента, названные макетом ──────────────────────────────────────────

    @Test
    fun `проверка правда видит макет и доску`() {
        assertTrue(mockups.length > 10_000, "макеты не прочитались")
        assertTrue("fun NightBoard(" in source, "не нашлась доска — проверять нечего")
    }

    /**
     * Сегментов три, и все три названы макетом. Порядок тоже его: доску открывают, чтобы
     * свести ночь, изредка — чтобы сверить вчерашний счёт, и совсем редко — чтобы посмотреть,
     * кто за столом.
     */
    @Test
    fun `сегменты названы и упорядочены макетом`() {
        assertTrue(
            """<div class="seg"><div class="on">Ночь</div><div>Голоса</div><div>Все места</div></div>""" in plate("doska"),
            "макет 09 перестал называть сегменты — сверьте подписи руками",
        )
        assertEquals(
            listOf(
                AppSourceTree.russianString("night_board_tab_night"),
                AppSourceTree.russianString("night_board_tab_votes"),
                AppSourceTree.russianString("night_board_tab_seats"),
            ),
            BoardTab.entries.map { it.title(words) },
            "сегменты доски разошлись с макетом 09 — подписью или порядком",
        )
    }

    /**
     * **«Все места» ушли под свой сегмент, а не остались висеть под конвейером.** Пока они
     * лежали одним списком, на столе в двенадцать мест конвейер уезжал на полтора экрана
     * вверх, а заголовок посреди списка объявлял вторую тему в списке, у которого тема одна.
     */
    @Test
    fun `список мест живёт в своём сегменте, а не заголовком посреди конвейера`() {
        assertTrue(
            """item(key = "все места")""" !in source,
            "заголовок «Все места» вернулся внутрь списка стадий",
        )
        assertTrue("BoardTab.SEATS ->" in source, "у мест больше нет своего сегмента")
    }

    // ── Ряд переносится, а не обрезается ─────────────────────────────────────────

    /**
     * **Три пилюли встают в строку — и это замер, а не расчёт на глаз.** Самая длинная
     * подпись «Все места» просит 91.9 dp вместе с полями пилюли, все три с зазорами — 236.7,
     * а внутри полей 24 dp на самом узком телефоне проекта остаётся 272.
     *
     * Меряется самая длинная строка, какую слот может показать: подписей ровно три, и все
     * три известны целиком — «самая длинная» тут не оценка.
     */
    @Test
    fun `три сегмента встают в строку даже на самом узком телефоне`() {
        assertDp(57.4f, pill("Ночь"))
        assertDp(71.4f, pill("Голоса"))
        assertDp(91.9f, pill("Все места"), "самая длинная подпись сегмента")

        assertDp(236.7f, row(), "три пилюли и два зазора")
        assertTrue(row() < inner(320f), "ряд сегментов перестал влезать даже в покое")
    }

    /**
     * При системном шрифте вдвое ряд не встаёт: 385.4 dp против 272. Раз так — он обязан
     * **переноситься**, а не обрезаться с края. `Row` в этом месте не ужимает и не переносит,
     * он рисует за пределом и молчит; то же решение и по той же причине стоит на рассадке.
     */
    @Test
    fun `ряд сегментов переносится, а не обрезается`() {
        assertDp(385.4f, row(fontScale = 2f), "три пилюли при системном шрифте вдвое")
        assertTrue(row(fontScale = 2f) > inner(320f), "замер обязан показать, что вдвое ряд не встаёт")
        assertTrue(
            pill("Все места", fontScale = 2f) < inner(320f),
            "самая длинная подпись не помещается даже одна — перенос ничего не решает",
        )

        val segment = source.substringAfter("private fun BoardSegment(").substringBefore("\n}")
        assertTrue(segment.isNotEmpty(), "не нашёлся ряд сегментов — проверка смотрит в пустоту")
        assertTrue("FlowRow(" in segment, "ряд сегментов перестал переноситься")
    }

    /**
     * Сегмент — **выбор, а не действие**, и потому он пилюлями, как весь остальной выбор
     * в приложении. Залитый сегмент макета был бы на доске второй сплошной заливкой рядом
     * с «Закончить ночь», то есть вторым главным действием (`ARCHITECTURE.md § At most one filled button on a screen`).
     */
    @Test
    fun `сегмент выбирается пилюлей, а не залитой кнопкой`() {
        val segment = source.substringAfter("private fun BoardSegment(").substringBefore("\n}")

        assertTrue("ChoicePill(" in segment, "сегмент перестал быть пилюлей")
        assertTrue("MafiaButton(" !in segment, "сегмент залился — на доске стало два главных действия")
    }

    // ── Замер ────────────────────────────────────────────────────────────────────

    /** Ширина пилюли: подпись стилем `label` плюс поля по 12 dp с каждой стороны. */
    private fun pill(text: String, fontScale: Float = 1f): Float =
        TypeMetrics.width(text, MafiaType.label, fontScale).value + 2 * PILL_PAD

    private fun row(fontScale: Float = 1f): Float =
        BoardTab.entries.sumOf { pill(it.title(words), fontScale).toDouble() }.toFloat() +
            (BoardTab.entries.size - 1) * BoardSegmentMetrics.GAP.value

    /** Что остаётся ряду внутри полей доски 24 dp. */
    private fun inner(screenWidth: Float): Float = screenWidth - 2 * SCREEN_PAD

    private fun assertDp(expected: Float, actual: Float, hint: String = "") {
        assertTrue(abs(expected - actual) < 0.1f, "$hint: ожидалось $expected dp, замер дал $actual")
    }

    /** Плита макета целиком: от её `<div class="plate" id="…">` до следующей плиты. */
    private fun plate(id: String): String {
        val from = mockups.indexOf("""<div class="plate" id="$id">""")
        assertTrue(from >= 0, "в $SCREENS не нашлась плита «$id» — проверка смотрит в пустоту")
        val to = mockups.indexOf("""<div class="plate""", from + 1).takeIf { it > from } ?: mockups.length
        return mockups.substring(from, to)
    }

    private val root: File = run {
        AppSourceTree.repoRoot()
    }

    private val mockups: String by lazy { File(root, SCREENS).readText() }

    private val source: String by lazy {
        File(root, "app/src/main/kotlin/me/strlnkv/mafia/app/night/NightBoard.kt").readText()
    }

    private companion object {
        const val SCREENS = "docs/design/screens.html"

        /** Поля пилюли (`ChoicePill.PAD`) — те же 12 dp, что у ряда форм на рассадке. */
        const val PILL_PAD = 12f

        /** Поля доски — 24 dp, и ряд сегментов стоит внутри них. */
        const val SCREEN_PAD = 24f
    }
}
