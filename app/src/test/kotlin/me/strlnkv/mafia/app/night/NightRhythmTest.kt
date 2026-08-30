package me.strlnkv.mafia.app.night

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.common.SeatGridMetrics
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Числа §7 закрепляются здесь, а не в глазах: ошибка в одном отступе не видна на скриншоте,
 * а видна только тем, что сетка на шаге проверки стоит на 4 dp ниже, чем на обычном.
 */
class NightRhythmTest {

    /**
     * 367 — то самое число, по которому §7а считает, помещается ли стол: 355 ритма §7
     * и 12 dp между инсетом статуса и лентой фаз.
     */
    @Test
    fun `the header and the controls add up to the number the spec sizes devices by`() {
        assertEquals(367.dp, NightRhythm.headerAndControls())
        assertEquals(12.dp, NightRhythm.TOP_GAP, "граница с системными пикселями обязана быть видимой")
    }

    /**
     * Резерв под ответ проверки — 26 dp, а не 122: вопрос и ответ занимают одну строку,
     * потому что это один ход разговора (§7а).
     */
    @Test
    fun `the check answer lives in the question slot and reserves nothing of its own`() {
        assertEquals(26.dp, NightRhythm.QUESTION_SLOT)
        assertEquals(
            NightRhythm.gridSpace(700.dp, NightRhythm.fit(700.dp, seats = 16)),
            700.dp - NightRhythm.headerAndControls(),
            "кроме шапки с кнопками, у ритма резервов нет",
        )
    }

    @Test
    fun `ten seats take three rows of four, sixteen take four`() {
        assertEquals(256.dp, NightRhythm.gridHeight(10, DRAWN))
        assertEquals(256.dp, NightRhythm.gridHeight(12, DRAWN))
        assertEquals(344.dp, NightRhythm.gridHeight(16, DRAWN))
    }

    @Test
    fun `an empty table asks for no grid at all`() {
        assertEquals(0.dp, NightRhythm.gridHeight(0, DRAWN))
    }

    /**
     * **Правило колонок и плитки живёт в одном месте.** Ритму рост сетки нужен до того, как
     * сетка измерена, и он однажды посчитал его сам: три колонки при N ≤ 9, четыре иначе,
     * плитка 96 или 80. На 360 dp это совпадало с `SeatGrid`, на любой другой ширине — нет,
     * потому что плитка вычисляется по ширине, а не задаётся.
     *
     * Сверяется не с числом, а **с тем самым путём, которым `SeatGrid` себя и строит**:
     * поля экрана, [SeatGridMetrics.tileWidth] с его полом и потолком, пропорция от колонок.
     * Именно поэтому проверка ловит возврат зашитой константы: любая пара чисел верна ровно
     * на одной ширине, а здесь их четыре.
     */
    @Test
    fun `the rhythm asks the grid for its height instead of recomputing it`() {
        for (seats in listOf(6, 9, 10, 16)) {
            for (screen in listOf(320.dp, 360.dp, 393.dp, 480.dp)) {
                assertEquals(
                    asTheGridLaysItOut(seats, screen),
                    NightRhythm.gridHeight(seats, screen),
                    "сетка на $seats местах при экране $screen",
                )
            }
        }
    }

    /**
     * И якоря, на которых держится сама [SeatGridMetrics]: если потолок плитки или пропорция
     * поедут там, проверка выше промолчит (оба читателя поедут вместе), а эти — нет.
     *
     * 360 — экран, на котором мерена §7: 72 × 80 в четыре колонки. На 480 плитка упирается
     * в потолок 96, и сетка растёт ровно до него, а не до ширины экрана.
     */
    @Test
    fun `the drawn tile is the one the spec measured, and the ceiling really is a ceiling`() {
        assertEquals(80.dp, SeatGridMetrics.proportionalHeight(SeatGridMetrics.tileWidthOnScreen(360.dp)))
        assertEquals(114.dp, SeatGridMetrics.tileWidthOnScreen(528.dp), "потолок контента, не плитки")
        assertEquals(477.33.dp.round(), NightRhythm.gridHeight(16, 480.dp).round())
        assertTrue(
            NightRhythm.gridHeight(16, 480.dp) > NightRhythm.gridHeight(16, 360.dp),
            "на широком экране сетка выше — плитка вычисляется по ширине, а не задаётся",
        )
    }

    /**
     * Строка «отменить голосование» снимается **с экрана**, а не с одной сетки: ритм
     * считается уже по тому, что осталось. Ночь, из которой отменять нечего, при этом
     * считается ровно теми же числами §7, какими считалась всегда.
     */
    @Test
    fun `the vote undo line is taken off the screen before the rhythm is laid out`() {
        assertEquals(720.dp, NightRhythm.availableFor(720.dp, voteUndo = false))
        assertEquals(
            720.dp - NightRhythm.VOTE_UNDO - NightRhythm.GAP_INSIDE_GROUP,
            NightRhythm.availableFor(720.dp, voteUndo = true),
        )
    }

    /**
     * И **лестница уплотнения видит эту высоту**, а не узнаёт о ней после раскладки. Иначе
     * на низком экране шапка со строкой отмены наехала бы на сетку молча, а строка «стол
     * не помещается» продолжала бы уверять, что всё поместилось.
     *
     * Проверяется не число, а направление: со строкой отмены раскладка не бывает щедрее,
     * чем без неё, ни на одной высоте экрана, — и хоть на одной высоте она беднее, иначе
     * проверка была бы зелена и при полностью проигнорированной строке.
     */
    @Test
    fun `the compression ladder sees the vote undo line, it does not learn of it too late`() {
        var differed = false
        for (height in 480..900 step 4) {
            val plain = NightRhythm.fit(height.dp, seats = 12, screenWidth = DRAWN)
            val undo = NightRhythm.fit(
                NightRhythm.availableFor(height.dp, voteUndo = true),
                seats = 12,
                screenWidth = DRAWN,
            )

            assertTrue(undo.gapAroundGroup <= plain.gapAroundGroup, "зазоры на $height dp")
            assertTrue(plain.showWakeVerb || !undo.showWakeVerb, "глагол пробуждения на $height dp")
            assertTrue(plain.fits || !undo.fits, "отказ на $height dp")
            if (undo != plain) differed = true
        }
        assertTrue(differed, "строка отмены не стоила раскладке ничего ни на одной высоте — её не считают")
    }

    /** Тот же расчёт, которым живёт `SeatGrid`: поля экрана снаружи, колонки и плитка внутри. */
    private fun asTheGridLaysItOut(seats: Int, screenWidth: Dp): Dp {
        val columns = SeatGridMetrics.columns(seats)
        val tileWidth = SeatGridMetrics.tileWidth(SeatGridMetrics.contentWidth(screenWidth), columns)
        val tileHeight = SeatGridMetrics.proportionalHeight(tileWidth)
        val rows = (seats + columns - 1) / columns
        return tileHeight * rows + SeatGridMetrics.GAP * (rows - 1)
    }

    /** Плитка вычисляется делением, и хвост в сотую долю dp — не расхождение правил. */
    private fun Dp.round(): Dp = (Math.round(value * 100f) / 100f).dp

    private companion object {
        val DRAWN = NightRhythm.DRAWN_WIDTH
    }

    /**
     * **Лента закреплена на двух строках**, и высота шапки перестала зависеть от содержимого
     * редактора ролей — а вместе с ней перестал зависеть и ответ на вопрос «помещается ли».
     *
     * Колонка выше двух ролей прокручивается внутри себя: пять чёрных (мафия, дон, адвокат,
     * тихушник, крёстный) добавляли бы к шапке 54 dp, которых на этом экране нет.
     */
    @Test
    fun `the ribbon is two rows tall whatever the roster holds`() {
        assertEquals(65.dp, NightRhythm.RIBBON)
        assertEquals(2, NightRhythm.RIBBON_ROLES)
        assertEquals(NightRhythm.RIBBON_ROW * 2, NightRhythm.RIBBON_ROLES_HEIGHT)
        assertEquals(NightRhythm.RIBBON - NightRhythm.RIBBON_ROW, NightRhythm.RIBBON_SINGLE_ROW)
    }
}
