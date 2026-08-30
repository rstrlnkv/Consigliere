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

    /** 355 — то самое число, по которому §7а считает, помещается ли стол. */
    @Test
    fun `the header and the controls add up to the number the spec sizes devices by`() {
        assertEquals(355.dp, NightRhythm.headerAndControls())
    }

    @Test
    fun `the answer slot with its gap is the ninety six of the spec`() {
        assertEquals(96.dp, NightRhythm.ANSWER_SLOT + NightRhythm.GAP_UNDER_ANSWER)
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
        assertEquals(80.dp, SeatGridMetrics.tileHeight(SeatGridMetrics.tileWidthOnScreen(360.dp)))
        assertEquals(96.dp, SeatGridMetrics.tileWidthOnScreen(480.dp))
        assertEquals(450.67.dp.round(), NightRhythm.gridHeight(16, 480.dp).round())
        assertTrue(
            NightRhythm.gridHeight(16, 480.dp) > NightRhythm.gridHeight(16, 360.dp),
            "на широком экране сетка выше — плитка вычисляется по ширине, а не задаётся",
        )
    }

    /** Тот же расчёт, которым живёт `SeatGrid`: поля экрана снаружи, колонки и плитка внутри. */
    private fun asTheGridLaysItOut(seats: Int, screenWidth: Dp): Dp {
        val columns = SeatGridMetrics.columns(seats)
        val tileWidth = SeatGridMetrics.tileWidth(screenWidth - SeatGridMetrics.SIDE * 2, columns)
        val tileHeight = SeatGridMetrics.tileHeight(tileWidth)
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
