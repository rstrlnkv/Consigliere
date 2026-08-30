package me.strlnkv.mafia.app.night

import androidx.compose.ui.unit.dp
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
        assertEquals(256.dp, NightRhythm.gridHeight(10))
        assertEquals(256.dp, NightRhythm.gridHeight(12))
        assertEquals(344.dp, NightRhythm.gridHeight(16))
    }

    /** До девяти мест сетка трёхколоночная и плитка выше — та же развилка, что в `SeatGrid`. */
    @Test
    fun `nine seats fall back to three wider columns`() {
        assertEquals(304.dp, NightRhythm.gridHeight(9))
        assertEquals(200.dp, NightRhythm.gridHeight(6))
    }

    @Test
    fun `an empty table asks for no grid at all`() {
        assertEquals(0.dp, NightRhythm.gridHeight(0))
    }

    /** Лента ровно 65 на столе из макета — заголовок и две роли в самой длинной колонке. */
    @Test
    fun `the drawn ribbon is the floor, not the ceiling`() {
        assertEquals(65.dp, NightRhythm.ribbonHeight(2))
        assertEquals(65.dp, NightRhythm.ribbonHeight(1))
        assertTrue(NightRhythm.ribbonHeight(5) > 65.dp, "пять чёрных в одной колонке обрезать нельзя")
        assertEquals(NightRhythm.ribbonHeight(2) + 18.dp, NightRhythm.ribbonHeight(3))
    }
}
