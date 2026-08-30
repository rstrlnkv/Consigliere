package me.strlnkv.mafia.app.night

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.common.MafiaButtonSize
import me.strlnkv.mafia.app.common.mafiaButtonTextStyle
import me.strlnkv.mafia.app.theme.TypeMetrics

/**
 * **Главное действие шага не режется по правому краю** (§7).
 *
 * Ряд «← · Доска · Дальше» посчитан на 320 dp при системном масштабе 1.0 и занимал там
 * 257 из 272 — пятнадцать dp запаса. Запас съедает первый же шаг системной настройки
 * шрифта, а лишнее забирала `maxLines = 1` у той половины, которой досталась `weight(1f)`:
 * «Дальше» рисовалась как «Даль», а на 1.5 — как «Дал».
 *
 * Числа подписей здесь — **снятые на устройстве**, 320 × 480 dp, API 37, а не выведенные
 * умножением на масштаб: кривая системного масштаба нелинейна и принадлежит Compose,
 * а не платформе. Модель `TypeMetrics` линейна и годится ровно на то, для чего её тут
 * зовут, — на монотонность.
 */
class NightControlsTest {

    /** Экран приёмки: 320 dp минус поля 24 с обеих сторон. */
    private val row = 320.dp - NightRhythm.SIDE_PAD * 2

    /** Померенные на устройстве ширины подписей ряда: масштаб → «Доска» и «Дальше». */
    private val measured = mapOf(
        1.0f to (43.0f to 62.0f),
        1.15f to (49.0f to 69.5f),
        1.3f to (56.0f to 77.0f),
        1.5f to (67.0f to 88.5f),
    )

    private fun fit(scale: Float) = measured.getValue(scale).let { (board, next) ->
        NightControls.fit(row, board.dp, next.dp)
    }

    private fun assertDp(expected: Float, actual: Dp, hint: String = "") {
        assertTrue(abs(actual.value - expected) < 0.5f, "ожидалось $expected dp, получено ${actual.value} dp $hint")
    }

    // ── Ступени лестницы ─────────────────────────────────────────────────────────

    /**
     * Сама находка: нарисованный ряд помещается на 1.0 и 1.15 — и **перестаёт на 1.3**.
     * Прошлая редакция об этом не спрашивала вовсе и рисовала нарисованный ряд всегда.
     */
    @Test
    fun `нарисованный ряд перестаёт помещаться на 1_3`() {
        assertEquals(0, fit(1.0f).step, "масштаб 1.0")
        assertEquals(0, fit(1.15f).step, "масштаб 1.15")
        assertEquals(1, fit(1.3f).step, "масштаб 1.3")
        assertEquals(1, fit(1.5f).step, "масштаб 1.5")
    }

    /**
     * **На каждой выбранной ступени ряд правда помещается.** Это и есть отсутствие обрезки:
     * ступень выбрана не по вкусу, а по тому, что сумма ширин не больше отданной.
     */
    @Test
    fun `на выбранной ступени ряд не шире экрана`() {
        for ((scale, widths) in measured) {
            val (board, next) = widths
            val fit = fit(scale)
            val needs = NightControls.rowNeeds(fit, board.dp, next.dp)
            assertFalse(fit.stacked, "$scale: до второго этажа тут не доходит")
            assertTrue(
                needs <= row,
                "масштаб $scale: ряд на ступени ${fit.step} просит $needs при $row — подпись срежут",
            )
        }
    }

    /** Числа ступени 1 — те, что видно на экране: поля 12 вместо 16 и 24, зазоры 8 вместо 12. */
    @Test
    fun `тесная ступень ужимает поля, а не подписи`() {
        val tight = fit(1.5f)

        assertDp(8f, tight.gap)
        assertDp(12f, tight.boardPadding)
        assertDp(12f, tight.nextPadding)
        assertDp(267.5f, NightControls.rowNeeds(tight, 67.dp, 88.5f.dp), "и ряд встаёт в 272")
        assertDp(MafiaButtonSize.M.height.value, tight.height, "высота ряда не изменилась")
    }

    /**
     * **Второй этаж — там, где не хватает и тесной ступени.** Дальше уступать нечему:
     * следующей уступкой была бы сама подпись, а её §7 резать запрещает.
     */
    @Test
    fun `когда не хватает и тесной ступени, Дальше уходит на свой этаж`() {
        val stacked = NightControls.fit(row, board = 90.dp, next = 120.dp)

        assertEquals(2, stacked.step)
        assertTrue(stacked.stacked)
        assertDp(108f, stacked.height, "40 + 12 + 56 — ряд стал выше на 52 dp")
        assertTrue(
            stacked.height > MafiaButtonSize.M.height,
            "второй этаж обязан стоить высоты, иначе ритм о нём не узнает",
        )
    }

    /**
     * **Ступень не зависит от текущего шага ночи** — как и вся раскладка (§7).
     *
     * Соблазн посчитать шагу без выбора цели свою, короткую ступень прямой: ряд там
     * из одной кнопки и тесен не бывает. Но ступень задаёт высоту, а высота входит
     * в ритм, — и ряд, ужавшийся на «Заявки собраны», сдвинул бы сетку на 52 dp ровно
     * между последним шагом ночи и её концом.
     *
     * Проверяется тем, что спрашивать про шаг тут **нечем**: у `fit` такого параметра нет.
     */
    @Test
    fun `ступень ряда не зависит от шага ночи`() {
        val narrow = NightControls.fit(row, board = 90.dp, next = 120.dp)

        assertTrue(narrow.stacked, "на этой ширине ряд стоит в два этажа")
        assertDp(108f, narrow.height, "и высоту эту держат все шаги ночи, включая последний")
    }

    // ── Монотонность ─────────────────────────────────────────────────────────────

    /**
     * **Проверка против починки, подогнанной под один случай.** Ряд обязан просить тем
     * больше, чем крупнее шрифт, и ступень обязана расти вместе с запросом — иначе
     * «помещается» становится свойством одной подобранной пары чисел.
     */
    @Test
    fun `запрос ряда растёт с масштабом, и ступень растёт вместе с ним`() {
        val board = mafiaButtonTextStyle(MafiaButtonSize.S, filled = false)
        val next = mafiaButtonTextStyle(MafiaButtonSize.M, filled = true)
        val scales = listOf(1f, 1.15f, 1.3f, 1.5f, 2f)

        val needs = scales.map { scale ->
            val fit = NightControls.fit(
                row,
                TypeMetrics.width("Доска", board, scale),
                TypeMetrics.width("Дальше", next, scale),
            )
            NightControls.rowNeeds(
                NightControls.fit(row, 0.dp, 0.dp),
                TypeMetrics.width("Доска", board, scale),
                TypeMetrics.width("Дальше", next, scale),
            ) to fit.step
        }

        assertEquals(needs.sortedBy { it.first.value }, needs, "ширина ряда обязана расти с масштабом")
        assertEquals(needs.map { it.second }.sorted(), needs.map { it.second }, "и ступень вместе с ней")
        assertTrue(needs.last().second == 2, "на двойном масштабе ряд обязан уйти на два этажа")
    }
}
