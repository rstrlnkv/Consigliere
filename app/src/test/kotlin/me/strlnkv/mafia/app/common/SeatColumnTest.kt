package me.strlnkv.mafia.app.common

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.app.theme.TypeMetrics

/**
 * Столбец номера места — и число, которое было верно ровно на одном экране.
 *
 * Проверка дизайна назвала столбцу разбора 22 dp под моноширинный 17 sp и порог 1.078.
 * **Замер эту арифметику подтверждает и опровергает вывод**: «10» в IBM Plex Mono 500
 * при 17 sp действительно занимает 20.400 dp, запас 1.6, порог 1.0784. Но в самом
 * приложении номер набран `seatNumber` 28 sp, и там «10» занимает 33.600 — то есть
 * назначенные макетом 22 dp не помещали бы номер **уже при масштабе 1.0**, а не с 1.078.
 *
 * Числа сняты с самого файла `ibm_plex_mono_medium.ttf` ([TypeMetrics]). Начертание
 * статическое, поправок на оси у него нет: это ровно те ширины, которыми номер и рисуется.
 */
class SeatColumnTest {

    /** Тот самый кегль из макета разбора: моноширинный 17 sp. В шкале ([[light-colour-and-type#The type scale]]) его нет. */
    private val mockupNumber = MafiaType.seatNumber.copy(fontSize = 17.sp, lineHeight = 22.sp)

    // ── Замер ────────────────────────────────────────────────────────────────────

    /**
     * Перо IBM Plex Mono — ровно 0.6 em на любой знак: цифры табличные по природе, `tnum`
     * включать нечего. Поэтому шире тот номер, в котором знаков больше, и мерить достаточно
     * один — на этом и стоит [SeatColumn.widest].
     */
    @Test
    fun `моноширинные цифры дают ровно 0,6 em на знак`() {
        assertDp(10.2f, TypeMetrics.width("1", mockupNumber), "«1» 17 sp")
        assertDp(20.4f, TypeMetrics.width("10", mockupNumber), "«10» 17 sp")
        assertDp(20.4f, TypeMetrics.width("16", mockupNumber), "«16» 17 sp — ровно столько же")

        assertDp(16.8f, TypeMetrics.width("1", MafiaType.seatNumber), "«1» 28 sp")
        assertDp(33.6f, TypeMetrics.width("10", MafiaType.seatNumber), "«10» 28 sp")
        assertDp(50.4f, TypeMetrics.width("100", MafiaType.seatNumber), "три знака 28 sp")
    }

    /**
     * **Число из макета проверяется, а не берётся на слово.** 22 dp под 17 sp ломаются
     * на масштабе 1.0784 — первым же шагом системной настройки шрифта. Под 28 sp, которыми
     * номер набран на самом деле, они не годятся вовсе.
     */
    @Test
    fun `назначенные макетом 22 dp ломаются на 1,078 — и на 1,0, если кегль настоящий`() {
        val atMockupSize = TypeMetrics.width("10", mockupNumber)
        assertDp(1.6f, 22.dp - atMockupSize, "весь запас столбца")
        assertTrue(TypeMetrics.width("10", mockupNumber, fontScale = 1.07f) <= 22.dp)
        assertTrue(TypeMetrics.width("10", mockupNumber, fontScale = 1.08f) > 22.dp)

        assertTrue(
            TypeMetrics.width("10", MafiaType.seatNumber) > 22.dp,
            "при 28 sp двузначный номер не помещается в 22 dp и без всякого масштаба",
        )
    }

    // ── Правило ──────────────────────────────────────────────────────────────────

    /** Нарисованные 32 dp — пол, а не ответ: двузначный стол перекрывает их сразу. */
    @Test
    fun `нарисованное число остаётся полом и перекрывается замером`() {
        assertEquals(32.dp, SeatColumn.DRAWN)
        assertEquals(32.dp, SeatColumn.width(TypeMetrics.width("9", MafiaType.seatNumber)), "стол до девяти")
        assertDp(33.6f, SeatColumn.width(TypeMetrics.width("10", MafiaType.seatNumber)).value.dp, "стол на десять и больше")
    }

    /** Самый широкий номер стола — тот, в котором знаков больше. Пустой стол даёт один знак. */
    @Test
    fun `самый широкий номер выбирается по числу знаков`() {
        assertEquals("16", SeatColumn.widest((1..16).toList()))
        assertEquals("9", SeatColumn.widest((1..9).toList()))
        assertEquals("8", SeatColumn.widest(emptyList()), "столбец существует и на пустом списке")
        assertEquals("10", SeatColumn.widest(listOf(10, 3, 7)), "порядок ничего не решает")
    }

    /**
     * Телефон владельца стоит на системном масштабе 0.9: столбец там держит пол, а не замер.
     * Приёмка на этом телефоне ничего не покажет — и это правильный результат, а не пустой.
     */
    @Test
    fun `на масштабе 0,9 стол на шестнадцать держит пол`() {
        val measured = TypeMetrics.width("16", MafiaType.seatNumber, fontScale = 0.9f)

        assertDp(30.24f, measured)
        assertEquals(SeatColumn.DRAWN, SeatColumn.width(measured))
    }

    // ── Монотонность ─────────────────────────────────────────────────────────────

    /**
     * Крупнее системный шрифт — столбец не уже. Проверка ловит «починку» подгонкой под один
     * масштаб: столбец, посчитанный на 1.0 и закреплённый, ровно этим и ломался.
     */
    @Test
    fun `крупнее шрифт — столбец никогда не уже`() {
        listOf(9, 12, 16, 24).forEach { seats ->
            var previous = 0.dp
            var scale = 0.8f
            while (scale <= 2.0f) {
                val width = SeatColumn.width(
                    TypeMetrics.width(SeatColumn.widest((1..seats).toList()), MafiaType.seatNumber, scale),
                )
                assertTrue(width >= previous, "на столе $seats масштаб $scale дал столбец уже предыдущего")
                previous = width
                scale += 0.05f
            }
        }
    }

    /** Больше стол — столбец не уже. Девять и десять мест обязаны разойтись, и только там. */
    @Test
    fun `больше стол — столбец никогда не уже`() {
        var previous = 0.dp
        (1..24).forEach { seats ->
            val width = SeatColumn.width(
                TypeMetrics.width(SeatColumn.widest((1..seats).toList()), MafiaType.seatNumber),
            )
            assertTrue(width >= previous, "стол на $seats дал столбец уже, чем стол на ${seats - 1}")
            previous = width
        }

        val nine = SeatColumn.width(TypeMetrics.width(SeatColumn.widest((1..9).toList()), MafiaType.seatNumber))
        val ten = SeatColumn.width(TypeMetrics.width(SeatColumn.widest((1..10).toList()), MafiaType.seatNumber))
        assertTrue(ten > nine, "десятое место обязано стоить столбцу ширины")
    }

    private fun assertDp(expected: Float, actual: Dp, hint: String = "") {
        assertTrue(
            abs(actual.value - expected) < 0.5f,
            "ожидалось $expected dp, получено ${actual.value} dp $hint",
        )
    }
}
