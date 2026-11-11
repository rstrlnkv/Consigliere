package me.strlnkv.mafia.app.night

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree
import me.strlnkv.mafia.app.common.MafiaButtonSize
import me.strlnkv.mafia.app.common.mafiaButtonTextStyle
import me.strlnkv.mafia.app.theme.TypeMetrics

/**
 * **Главное действие шага не режется по правому краю** ([[the-game-screens-on-any-phone#Nothing is clipped in silence]]).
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

    /**
     * The row's own labels, read from `values-ru/` rather than a hand-typed copy
     * (Task 19, Stage 3, part C, tester's finding 6): changing the resource word now changes
     * the measurement too.
     */
    private val boardLabel = AppSourceTree.russianString("night_open_board_label")
    private val nextLabel = AppSourceTree.russianString("night_next")
    private val finishLabel = AppSourceTree.russianString("night_finish")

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
     * **На 320 dp ряд идёт тесной ступенью с самого начала — это плата за ровный ряд.**
     *
     * Прежде возврат и «Доска» стояли ступенью S (40 dp), «Дальше» — M (56), и на 320 dp
     * при масштабе 1.0 нарисованный ряд ещё помещался: 257 из 272. Ряд, которым пользуются
     * вслепую, читался при этом лесенкой из трёх высот — замер на телефоне владельца дал
     * 40.0, 40.0 и 56.1 dp.
     *
     * Все три кнопки встали ступенью M. Ряд от этого прибавил: возврат 48 → 56 (круг;
     * сам шаг назад — [[a-game-is-a-list-of-events]]), поля «Доски» 16 → 24, её подпись 14 → 16 sp. На 320 dp
     * запаса не осталось, и первая ступень лестницы включается сразу — та самая, что
     * ужимает **поля, а не подписи**. Обрезки нет ни на одном масштабе, и это проверяется
     * ниже; платит 320 dp, и платит тем, ради чего лестница и построена.
     */
    @Test
    fun `на 320 dp ряд идёт тесной ступенью с самого начала`() {
        assertEquals(1, fit(1.0f).step, "масштаб 1.0")
        assertEquals(1, fit(1.15f).step, "масштаб 1.15")
        assertEquals(1, fit(1.3f).step, "масштаб 1.3")
        // На полуторном шрифте 320 dp не держат ряд даже тесной ступенью, и «Дальше»
        // уходит на свой этаж. Прежде это наступало только за пределами таблицы приёмки;
        // теперь наступает на 1.5 и стоит сетке 124 dp. Стол на шестнадцать в 320 × 480
        // при этом помещается по-прежнему — за этим следит `NightFitTest`.
        assertEquals(2, fit(1.5f).step, "масштаб 1.5")
    }

    /**
     * **Три кнопки ряда одной высоты.** Ради этого и заплачено ступенью выше: полосу,
     * которую жмут вслепую, глаз читает целиком, а лесенка из трёх высот заставляет
     * целиться.
     */
    @Test
    fun `три кнопки нижнего ряда одной высоты`() {
        assertEquals(MafiaButtonSize.M.height, NightControls.BACK_WIDTH, "возврат перестал быть кругом")
        assertEquals(
            MafiaButtonSize.M.height + NightControls.GAP + MafiaButtonSize.M.height,
            NightControls.STACKED_HEIGHT,
            "на двух этажах кнопки снова разной высоты",
        )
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
            // На 1.5 ряд уходит на второй этаж — это ступень лестницы, а не отказ:
            // проверяется всё то же, что и на первых двух, — что он **помещается**.
            if (scale < 1.5f) assertFalse(fit.stacked, "$scale: до второго этажа тут не доходит")
            // У двухэтажной ступени ширины ряда нет: «Дальше» стоит во всю ширину под
            // возвратом и «Доской», и мерить их одной суммой бессмысленно.
            if (!fit.stacked) {
                assertTrue(
                    needs <= row,
                    "масштаб $scale: ряд на ступени ${fit.step} просит $needs при $row — подпись срежут",
                )
            }
        }
    }

    /**
     * Числа ступени 1 — те, что видно на экране: поля 12 вместо 24, зазоры 8 вместо 12.
     *
     * Берётся масштаб 1.3: на 1.5 ряд уходит уже на вторую ступень, и тесную там не увидеть.
     */
    @Test
    fun `тесная ступень ужимает поля, а не подписи`() {
        val tight = fit(1.3f)

        assertDp(8f, tight.gap)  // зазор ужимается, поля тоже — см. ниже
        assertDp(12f, tight.boardPadding)
        assertDp(12f, tight.nextPadding)
        // Ширины подписей берутся **того же масштаба**, что и ступень: 56 и 77 на 1.3.
        // Прежняя редакция брала ступень с 1.3, а ширины с 1.5 — и сходилась только
        // потому, что у обеих был запас. Возврат вырос на 8 dp, запас кончился, и подмена
        // вылезла числом.
        assertDp(253.0f, NightControls.rowNeeds(tight, 56.dp, 77.dp), "и ряд встаёт в 272")
        assertDp(MafiaButtonSize.M.height.value, tight.height, "высота ряда не изменилась")
    }

    /**
     * **Второй этаж — там, где не хватает и тесной ступени.** Дальше уступать нечему:
     * следующей уступкой была бы сама подпись, а резать её запрещает [[the-game-screens-on-any-phone#Nothing is clipped in silence]].
     */
    @Test
    fun `когда не хватает и тесной ступени, Дальше уходит на свой этаж`() {
        val stacked = NightControls.fit(row, board = 90.dp, next = 120.dp)

        assertEquals(2, stacked.step)
        assertTrue(stacked.stacked)
        assertDp(124f, stacked.height, "56 + 12 + 56 — оба этажа ступенью M")
        assertTrue(
            stacked.height > MafiaButtonSize.M.height,
            "второй этаж обязан стоить высоты, иначе ритм о нём не узнает",
        )
    }

    /**
     * **Ступень не зависит от текущего шага ночи** — как и вся раскладка ([[the-game-screens-on-any-phone#Pinned header slots hold the seat grid still]]).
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
        assertDp(124f, narrow.height, "и высоту эту держат все шаги ночи, включая последний")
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
                TypeMetrics.width(boardLabel, board, scale),
                TypeMetrics.width(nextLabel, next, scale),
            )
            NightControls.rowNeeds(
                NightControls.fit(row, 0.dp, 0.dp),
                TypeMetrics.width(boardLabel, board, scale),
                TypeMetrics.width(nextLabel, next, scale),
            ) to fit.step
        }

        assertEquals(needs.sortedBy { it.first.value }, needs, "ширина ряда обязана расти с масштабом")
        assertEquals(needs.map { it.second }.sorted(), needs.map { it.second }, "и ступень вместе с ней")
        assertTrue(needs.last().second == 2, "на двойном масштабе ряд обязан уйти на два этажа")
    }

    /**
     * **Ночь заканчивают на мастере, и ряд посчитан под самую широкую подпись** ([[what-the-room-decides#The board is a journal, and the night is ended from its last step]]).
     *
     * «Закончить» — девять знаков против шести у «Дальше», и на M это разница в 40 dp
     * по замеру. Ступень, посчитанная по «Дальше», обрезала бы «Закончить» ровно на
     * последнем шаге ночи — то есть на единственном шаге, где эта кнопка и нужна.
     *
     * Проверка держится за ширины, а не за текст экрана: обрезка случается там, где ряд
     * просит больше, чем ему дали, и поймать её можно только счётом.
     */
    @Test
    fun `ряд считает по самой широкой подписи заливки`() {
        val board = mafiaButtonTextStyle(MafiaButtonSize.M, filled = false)
        val filled = mafiaButtonTextStyle(MafiaButtonSize.M, filled = true)

        for (scale in listOf(1f, 1.3f, 1.5f)) {
            val nextWidth = TypeMetrics.width(nextLabel, filled, scale)
            val finishWidth = TypeMetrics.width(finishLabel, filled, scale)
            assertTrue(finishWidth > nextWidth, "«Закончить» перестало быть шире «Дальше» — замер сломан")

            val boardWidth = TypeMetrics.width(boardLabel, board, scale)
            val fit = NightControls.fit(row, boardWidth, maxOf(nextWidth, finishWidth))
            assertTrue(
                fit.stacked || NightControls.rowNeeds(fit, boardWidth, finishWidth) <= row,
                "на масштабе $scale ряд с «Закончить» не помещается в $row: ступень ${fit.step}",
            )
        }
    }

    /**
     * **Мастер знает про конец ночи, а доска — нет.**
     *
     * Решение владельца: «это же просто журнал действий игроков». Смотреть и фиксировать —
     * разные дела, и кнопка, стоявшая в журнале, стоила двух касаний за каждую ночь вечера.
     */
    @Test
    fun `«Закончить» стоит на мастере, а не в журнале`() {
        val wizard = AppSourceTree.file(
            "app/src/main/kotlin/me/strlnkv/mafia/app/night/NightScreen.kt",
        ).readText()

        assertTrue("onClick = onFinishNight" in wizard, "the night wizard lost the end-of-night call")
        // Task 19, Stage 3, part C: the caption moved to a resource — the source now calls
        // `words.finish`, and the short word itself is checked against the resource's own value.
        assertTrue("text = words.finish" in wizard, "подпись кнопки больше не читает `words.finish`")
        // Task 19, Stage 3, part C, tester's finding 10: pinning the Russian word itself broke
        // on a legal rewording and never tested the actual argument — that at 320 dp
        // the row still has room for whatever `night_finish` reads today.
        val board = mafiaButtonTextStyle(MafiaButtonSize.M, filled = false)
        val filled = mafiaButtonTextStyle(MafiaButtonSize.M, filled = true)
        val boardWidth = TypeMetrics.width(boardLabel, board, 1f)
        val finishWidth = TypeMetrics.width(finishLabel, filled, 1f)
        val fit = NightControls.fit(row, boardWidth, finishWidth)
        assertTrue(
            !fit.stacked,
            "today's «$finishLabel» pushed the row to a second floor at scale 1.0 — the tight " +
                "single row that is relied on ([[what-the-room-decides#The board is a journal, and the night is ended from its last step]]) is gone",
        )
        assertTrue(
            NightControls.rowNeeds(fit, boardWidth, finishWidth) <= row,
            "the row with today's «$finishLabel» does not fit $row",
        )
    }
}
