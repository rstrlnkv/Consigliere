package me.strlnkv.mafia.app.common

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.theme.TypeMetrics

/**
 * **Номер места не встаёт под имя** (`ARCHITECTURE.md § On a seat tile the name leads and the number is a mark`).
 *
 * Номер — метка в правом верхнем углу, имя — по центру плитки, и спорить они начинают
 * там, где плитка перестаёт расти: на 320 dp при системном масштабе 1.5 плитка стоит
 * на полу касания в 48 dp, номер занимает сверху 21.5 из них, а имя, стоящее по центру,
 * начинается на 13.25 — то есть «Ann» рисуется поверх «10».
 *
 * Кегли при этом растут, а плитка нет: кривая системного масштаба нелинейна и принадлежит
 * Compose, а не платформе, — крупные ступени на ней почти не двигаются, мелкие растут
 * в полтора раза. Номер и имя стоят на самых мелких ступенях приложения.
 *
 * Числа — снятые на устройстве, 320 × 480 dp, API 37, компактная шкала.
 */
class SeatTileMarksTest {

    private fun assertDp(expected: Float, actual: Dp, hint: String = "") {
        assertTrue(abs(actual.value - expected) < 0.5f, "ожидалось $expected dp, получено ${actual.value} dp $hint")
    }

    /**
     * Сама находка: на плитке, зажатой полом касания, имя обязано отступить под номер,
     * а на нарисованной плитке — не двигаться ни на dp.
     */
    @Test
    fun `имя отступает под номер только там, где иначе встало бы на него`() {
        // 320 × 480, масштаб 1.5: плитка 48, номер занимает сверху 21.5, имя 21.5.
        assertDp(
            16.5f,
            SeatNameRule.nameTop(tileHeight = 48.dp, numberBand = 21.5f.dp, nameHeight = 21.5f.dp),
            "плитка на полу касания — имя уходит под номер",
        )
        // Нарисованный экран, 360 × 780, масштаб 1.0: плитка 80, номер 19.5, имя 19.
        assertEquals(
            0.dp,
            SeatNameRule.nameTop(tileHeight = 80.dp, numberBand = 19.5f.dp, nameHeight = 19.dp),
            "на нарисованной плитке имя стоит там же, где стояло",
        )
    }

    /**
     * **То же правило целиком: после отступа имя не залезает на номер ни на одной высоте.**
     *
     * Проверяется свойство, а не подобранная тройка чисел: верх имени обязан быть не выше
     * низа номера всюду, где они вообще спорят.
     */
    @Test
    fun `верх имени никогда не выше низа номера`() {
        for (tile in 40..96 step 2) {
            for (band in listOf(14f, 17f, 19.5f, 21.5f, 26.5f)) {
                for (name in listOf(15.5f, 17f, 19f, 21.5f, 24f)) {
                    val top = SeatNameRule.nameTop(tile.dp, band.dp, name.dp)
                    val free = tile.dp - top
                    // Имя центрируется в том, что осталось под отступом.
                    val nameTop = top + (free - name.dp) / 2
                    assertTrue(
                        nameTop >= band.dp - 0.01f.dp,
                        "плитка $tile, номер $band, имя $name: имя начинается на $nameTop — под номером",
                    )
                }
            }
        }
    }

    /**
     * **Поле под имя по ширине не тронуто.** Лечить наезд шириной значило бы отнять
     * у имени столбец номера **и на нарисованном экране тоже**: «Кирилл» перестал бы
     * помещаться на 360 dp при масштабе 1.0, где номер с именем не спорят вовсе.
     * Уступает та ось, на которой тесно.
     */
    @Test
    fun `ширина имени осталась той же, какой её задал раздел 7а`() {
        assertDp(60f, SeatNameRule.room(72.dp), "плитка 360 dp")
        assertDp(50f, SeatNameRule.room(62.dp), "плитка 320 dp")
        assertTrue(
            SeatNameRule.fits(TypeMetrics.width("Кирилл", SeatTileType.name), 72.dp),
            "«Кирилл» обязано помещаться на 360 dp — за наезд платит высота, а не ширина",
        )
    }
}
