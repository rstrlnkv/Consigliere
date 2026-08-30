package me.strlnkv.mafia.app.night

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Стол на шестнадцать на шаге проверки не помещается ни на одном телефоне (§7а), и порядок,
 * в котором раскладка ужимается, важнее самого сжатия: **один и тот же стол на одном и том же
 * телефоне обязан выглядеть одинаково от партии к партии**, иначе выученная позиция места
 * перестаёт быть выученной.
 *
 * Числа доступной высоты — из §7а: 360 × 800 даёт ~728 dp контента, 393 × 892 — ~820,
 * 360 × 640 — всего ~568.
 */
class NightFitTest {

    private fun fit(available: Int, seats: Int, answer: Boolean = false, longestColumn: Int = 2) =
        NightRhythm.fit(available.dp, seats, answerSlot = answer, longestColumn = longestColumn)

    @Test
    fun `a table that fits is not compressed at all`() {
        val fit = fit(available = 728, seats = 10)

        assertEquals(28.dp, fit.gapAroundGroup)
        assertTrue(fit.showWakeVerb)
        assertFalse(fit.ribbonSingleRow)
        assertTrue(fit.fits)
    }

    /** Первым платят зазором вокруг группы: 28 → 20, минус 16. Реплика и лента целы. */
    @Test
    fun `the gaps around the group are the first thing paid`() {
        // 355 + 344 = 699 при обычном шаге на шестнадцати; ужать надо ровно на чуть-чуть.
        val fit = fit(available = 690, seats = 16)

        assertEquals(20.dp, fit.gapAroundGroup)
        assertTrue(fit.showWakeVerb, "верхняя строка реплики дороже зазоров")
        assertFalse(fit.ribbonSingleRow)
        assertTrue(fit.fits)
    }

    /** Вторым — верхняя строка реплики: остаётся имя группы, минус 38. */
    @Test
    fun `the wake verb goes second, and the group name stays`() {
        val fit = fit(available = 660, seats = 16)

        assertEquals(20.dp, fit.gapAroundGroup)
        assertFalse(fit.showWakeVerb)
        assertFalse(fit.ribbonSingleRow, "лента дороже верхней строки реплики")
        assertTrue(fit.fits)
    }

    /** Третьим — лента в одну строку, только текущая фаза. */
    @Test
    fun `the ribbon collapses last`() {
        val fit = fit(available = 620, seats = 16)

        assertTrue(fit.ribbonSingleRow)
        assertTrue(fit.fits)
    }

    /**
     * Ровно тот случай, ради которого раздел написан: шестнадцать на шаге проверки требуют
     * 795 dp, а самый обычный телефон даёт 728. Все три ступени вместе снимают 83 — влезает.
     */
    @Test
    fun `sixteen players on a check step fit an ordinary phone only after all three steps`() {
        assertEquals(795.dp, NightRhythm.required(seats = 16, answerSlot = true))

        val fit = fit(available = 728, seats = 16, answer = true)

        assertEquals(20.dp, fit.gapAroundGroup)
        assertFalse(fit.showWakeVerb)
        assertTrue(fit.ribbonSingleRow)
        assertTrue(fit.fits)
    }

    /** На большом экране тот же стол не ужимается ничем. */
    @Test
    fun `the same table on a taller phone keeps everything`() {
        val fit = fit(available = 820, seats = 16, answer = true)

        assertEquals(28.dp, fit.gapAroundGroup)
        assertTrue(fit.showWakeVerb)
        assertFalse(fit.ribbonSingleRow)
        assertTrue(fit.fits)
    }

    /**
     * 360 × 640 не спасают и все три ступени. Молча резать не разрешается нигде — раскладка
     * говорит `fits = false`, и экран обязан сказать об этом словами.
     */
    @Test
    fun `a short phone runs out of steps, and says so instead of cutting`() {
        val fit = fit(available = 568, seats = 16, answer = true)

        assertFalse(fit.fits)
        assertEquals(20.dp, fit.gapAroundGroup, "ужато всё, что можно ужать")
        assertFalse(fit.showWakeVerb)
        assertTrue(fit.ribbonSingleRow)
    }

    /**
     * Порядок фиксирован намеренно: раскладка обязана зависеть только от стола и экрана,
     * а не от того, какой шаг сейчас открыт. Иначе шапка перестраивалась бы посреди ночи.
     */
    @Test
    fun `the ladder is decided by the table and the screen, never by luck`() {
        repeat(3) {
            assertEquals(fit(available = 728, seats = 16, answer = true), fit(available = 728, seats = 16, answer = true))
        }
    }

    /**
     * **Режим навигации — не мелочь, а другой экран.** Нижний инсет около 24 dp при жестах
     * и около 48 dp при трёх кнопках (§7б), и разница между режимами (24) **крупнее первого
     * шага уплотнения** (16). Значит один и тот же телефон у ведущего с тремя кнопками
     * и у ведущего с жестами — это два разных экрана, и стол на шестнадцать уплотняется
     * у одного и не уплотняется у другого.
     *
     * Отсюда правило: доступное берётся **измеренным инсетом**, а не высотой устройства.
     * Сейчас так и есть — `NightScreen` меряет `BoxWithConstraints` внутри отступа
     * по `safeDrawing`, — но вышло это побочно, а держаться должно намеренно: подставь сюда
     * высоту устройства, и оба ведущих получат раскладку одного из них. Ошибка тихая,
     * и на эмуляторе с жестами её не видно вовсе.
     */
    @Test
    fun `the navigation mode changes the layout, so the fit is measured and not assumed`() {
        // 360 × 800. Сверху полоса состояния 24 в обоих режимах, снизу — 24 или 48.
        val device = 800.dp
        val gestures = device - 24.dp - 24.dp
        val threeButton = device - 24.dp - 48.dp

        assertEquals(24.dp, gestures - threeButton, "цена трёх кнопок — 24 dp")
        assertTrue(
            gestures - threeButton > 28.dp - 20.dp,
            "если бы разница режимов была меньше первого шага уплотнения, замер был бы роскошью",
        )

        val withGestures = NightRhythm.fit(gestures, seats = 16, answerSlot = true, longestColumn = 2)
        val withButtons = NightRhythm.fit(threeButton, seats = 16, answerSlot = true, longestColumn = 2)

        assertTrue(withGestures.fits && withButtons.fits, "стол влезает в обоих режимах — платят разным")
        assertFalse(withGestures.ribbonSingleRow, "при жестах хватило двух ступеней: лента цела")
        assertTrue(withButtons.ribbonSingleRow, "при трёх кнопках пришлось ужать и ленту")
        assertTrue(
            withGestures != withButtons,
            "раскладка перестала зависеть от режима навигации — значит её считают " +
                "по высоте устройства, а не по измеренному инсету",
        )
    }

    /**
     * **Слот вмещает столько, сколько намерено.** Одна строка реплики в Golos Text при 34 sp
     * занимает 40 dp, а не заданные интерлиньяжем 38: шрифту нужно больше под выносные
     * элементы. Раньше разницу молча срезал `clipToBounds`; теперь она входит в ритм.
     */
    @Test
    fun `a measured row grows its slot instead of being cut by it`() {
        val drawn = NightRhythm.SlotRows()
        val real = NightRhythm.SlotRows(cueRow = 40.dp)

        assertEquals(76.dp, drawn.cueTwoRows)
        assertEquals(80.dp, real.cueTwoRows, "две строки по 40 — это 80, и они не срезаются до 76")
        assertEquals(355.dp, NightRhythm.headerAndControls())
        assertEquals(359.dp, NightRhythm.headerAndControls(cueSlot = real.cueTwoRows))
    }

    /** Слот никогда не меньше нарисованного: ритм задаёт пол, замер — рост. */
    @Test
    fun `a measurement smaller than the drawn slot never shrinks it`() {
        val tiny = NightRhythm.SlotRows(cueRow = 10.dp, action = 4.dp, question = 6.dp)

        assertEquals(NightRhythm.CUE_SLOT, tiny.cueTwoRows)
        assertEquals(NightRhythm.CUE_ROW, tiny.cueOneRow)
        assertEquals(NightRhythm.ACTION_SLOT, tiny.actionSlot)
        assertEquals(NightRhythm.QUESTION_SLOT, tiny.questionSlot)
    }

    /**
     * Отказ с кнопкой «не масштабировать игровые экраны» показывается ровно тогда, когда
     * кнопка правда чинит экран: при системном масштабе стол не помещается, **а без него
     * помещается**. Числа замера подставлены прямо — проверяется правило, а не кривая
     * масштабирования конкретной версии Android.
     */
    @Test
    fun `the scale is to blame only when the table fits without it`() {
        val drawn = NightRhythm.SlotRows(cueRow = 40.dp, action = 16.dp, question = 24.dp)
        val scaled = NightRhythm.SlotRows(cueRow = 60.dp, action = 24.dp, question = 36.dp)

        assertTrue(NightRhythm.fit(728.dp, 16, answerSlot = true, longestColumn = 2, rows = drawn).fits)
        assertFalse(NightRhythm.fit(728.dp, 16, answerSlot = true, longestColumn = 2, rows = scaled).fits)
    }

    /**
     * И обратный случай: короткий экран не помещает стол **и без всякого масштаба**. Кнопка
     * там ничего не чинит, и показывать её было бы враньём.
     */
    @Test
    fun `the phone is to blame when it does not fit unscaled either`() {
        val drawn = NightRhythm.SlotRows(cueRow = 40.dp, action = 16.dp, question = 24.dp)

        assertFalse(NightRhythm.fit(568.dp, 16, answerSlot = true, longestColumn = 2, rows = drawn).fits)
    }

    /** Длинная колонка ленты платит той же лестницей, а не отдельным правилом. */
    @Test
    fun `a long phase column is paid for by the same ladder`() {
        val short = fit(available = 700, seats = 16, longestColumn = 2)
        val long = fit(available = 700, seats = 16, longestColumn = 5)

        assertTrue(short.showWakeVerb)
        assertFalse(long.showWakeVerb, "лента выросла на 54 — платить пришлось дальше по лестнице")
    }
}
