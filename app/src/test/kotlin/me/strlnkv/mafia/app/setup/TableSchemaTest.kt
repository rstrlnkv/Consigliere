package me.strlnkv.mafia.app.setup

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Геометрия вида «Стол» проверяется числами, а не глазами: схема — единственное место
 * приложения за пределами полей 24 dp, и «фишки налезли друг на друга» на телефоне видно
 * только тогда, когда уже поздно.
 */
class TableSchemaTest {

    private val shapes = TableShape.entries

    @Test
    fun `both shapes lay ten seats out with no gaps`() {
        for (shape in shapes) {
            val numbers = TableSchema.spots(shape, 10).map { it.seatNo }.sorted()
            assertEquals((1..10).toList(), numbers, "форма $shape потеряла или задвоила места")
        }
    }

    @Test
    fun `both shapes lay ten seats out with no overlaps`() {
        for (shape in shapes) {
            val spots = TableSchema.spots(shape, 10)
            for (a in spots) {
                for (b in spots) {
                    if (a.seatNo >= b.seatNo) continue
                    val apart = abs(a.x - b.x) >= TableSchema.CELL_WIDTH_DP ||
                        abs(a.y - b.y) >= TableSchema.CELL_HEIGHT_DP
                    assertTrue(apart, "форма $shape: места ${a.seatNo} и ${b.seatNo} налезают друг на друга")
                }
            }
        }
    }

    @Test
    fun `chips with their name column stay inside the schema`() {
        for (shape in shapes) {
            for (spot in TableSchema.spots(shape, 10)) {
                val left = spot.x - TableSchema.CELL_WIDTH_DP / 2
                val right = spot.x + TableSchema.CELL_WIDTH_DP / 2
                val top = spot.y - TableSchema.CELL_HEIGHT_DP / 2
                val bottom = spot.y + TableSchema.CELL_HEIGHT_DP / 2
                assertTrue(
                    left >= 0f && right <= TableSchema.WIDTH_DP &&
                        top >= 0f && bottom <= TableSchema.HEIGHT_DP,
                    "форма $shape: место ${spot.seatNo} вылезло за схему 360×470",
                )
            }
        }
    }

    /** «С торцами» — 1 сверху, 4 справа, 1 снизу, 4 слева. */
    @Test
    fun `with heads seats one at each head and four down each side`() {
        val spots = TableSchema.spots(TableShape.WITH_HEADS, 10)
        val middle = TableSchema.WIDTH_DP / 2
        val heads = spots.filter { abs(it.x - middle) < 1f }
        assertEquals(2, heads.size, "у стола с торцами ровно два торцевых места")

        val (top, bottom) = heads.sortedBy { it.y }
        assertTrue(top.y < TableSchema.HEIGHT_DP / 2, "первый торец сверху")
        assertTrue(bottom.y > TableSchema.HEIGHT_DP / 2, "второй торец снизу")

        val sides = spots - heads.toSet()
        assertEquals(4, sides.count { it.x > middle }, "справа четверо")
        assertEquals(4, sides.count { it.x < middle }, "слева четверо")
    }

    /** «Только напротив» — 5 + 5, и в голове стола не сидит никто. */
    @Test
    fun `facing only leaves both heads empty`() {
        val spots = TableSchema.spots(TableShape.FACING_ONLY, 10)
        val middle = TableSchema.WIDTH_DP / 2
        assertEquals(0, spots.count { abs(it.x - middle) < 1f }, "никто не сидит в голове стола")
        assertEquals(5, spots.count { it.x > middle }, "справа пятеро")
        assertEquals(5, spots.count { it.x < middle }, "слева пятеро")
    }

    /**
     * Номера идут по кругу, а не змейкой поперёк стола: правая сторона сверху вниз,
     * левая снизу вверх. Иначе «место 7» ведущий ищет глазами вместо того, чтобы найти.
     */
    @Test
    fun `seat numbers run around the table, not across it`() {
        val middle = TableSchema.WIDTH_DP / 2
        for (shape in shapes) {
            val spots = TableSchema.spots(shape, 10).associateBy { it.seatNo }
            for (no in 1 until 10) {
                val here = spots.getValue(no)
                val next = spots.getValue(no + 1)
                if (abs(here.x - next.x) >= 1f) continue
                if (here.x > middle) {
                    assertTrue(next.y > here.y, "форма $shape: справа ${no + 1} должно быть ниже $no")
                } else {
                    assertTrue(next.y < here.y, "форма $shape: слева ${no + 1} должно быть выше $no")
                }
            }
        }
    }

    @Test
    fun `a name that fits the column is drawn whole`() {
        assertEquals("Кирилл", TableSchema.nameUnderChip("Кирилл"))
    }

    /** «Целиком или никак»: обрезок читается хуже пустого места и врёт про длину. */
    @Test
    fun `a name too long for the column is not drawn at all`() {
        assertNull(TableSchema.nameUnderChip("Александра"), "длинному имени под фишкой остаётся номер")
    }

    @Test
    fun `an empty name is not drawn either`() {
        assertNull(TableSchema.nameUnderChip(""))
        assertNull(TableSchema.nameUnderChip("   "))
    }

    /** Отсечка стоит там, где кончается колонка 52 dp, а не на глазок. */
    @Test
    fun `the cut sits where the fifty two dp column ends`() {
        assertNotNull(TableSchema.nameUnderChip("Вячеслав"), "восемь букв ещё помещаются")
        assertNull(TableSchema.nameUnderChip("Владислав"), "девять уже нет")
    }

    /** Стол собирается не только вдесятером: восьмёрка и двенадцать тоже без дыр. */
    @Test
    fun `other table sizes lay out without gaps too`() {
        for (shape in shapes) {
            for (count in intArrayOf(6, 8, 9, 11, 12)) {
                val numbers = TableSchema.spots(shape, count).map { it.seatNo }.sorted()
                assertEquals((1..count).toList(), numbers, "форма $shape на $count местах")
            }
        }
    }
}
