package me.strlnkv.mafia.app.setup

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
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

    /**
     * Три проверки выше ходят по десяти местам, и десять — не худший случай, а середина:
     * шаг между соседями зависит от числа мест **обратно**, чем больше стол, тем теснее.
     *
     * **Здесь измеренный предел каждой формы, а не желаемый.** Стол приложение допускает
     * до 24 мест (`TableSetupViewModel.MAX_PLAYER_COUNT`), а схема 360 × 470 с ячейкой
     * 52 × 60 столько не несёт **ни в одной** форме. Это дефект схемы, а не проверки, и он
     * старше новых форм: старая проверка его не видела, потому что смотрела ровно на десять.
     *
     * Пределы записаны поимённо, а не одним общим числом: у форм разная геометрия, и
     * просевшая на единицу форма должна падать сама, а не прятаться за самой слабой.
     */
    @Test
    fun `ни одна форма не смыкает места на столах, которые схема несёт`() {
        val carries = mapOf(
            TableShape.WITH_HEADS to 12,
            TableShape.FACING_ONLY to 14,
            TableShape.SQUARE to 16,
            TableShape.CIRCLE to 14,
        )
        assertEquals(shapes.toSet(), carries.keys, "появилась форма без измеренного предела")

        for (shape in shapes) {
            for (seats in 4..carries.getValue(shape)) {
                val spots = TableSchema.spots(shape, seats)
                assertEquals(seats, spots.size, "форма $shape на $seats местах отдала ${spots.size}")

                for (a in spots) {
                    for (b in spots) {
                        if (a.seatNo >= b.seatNo) continue
                        val apart = abs(a.x - b.x) >= TableSchema.CELL_WIDTH_DP ||
                            abs(a.y - b.y) >= TableSchema.CELL_HEIGHT_DP
                        assertTrue(
                            apart,
                            "форма $shape на $seats местах: ${a.seatNo} и ${b.seatNo} налезли " +
                                "(dx=${abs(a.x - b.x)}, dy=${abs(a.y - b.y)}) — а предел " +
                                "формы записан как ${carries.getValue(shape)}",
                        )
                    }
                }
            }
        }
    }

    /**
     * **Место 1 наверху по центру у всех четырёх форм, и дальше по часовой.**
     *
     * Это единственное, что делает формы сравнимыми: ведущий, переключивший схему, обязан
     * найти место 7 там же, где оно было, а не искать заново. У длинного стола наверху
     * голова, у круга и квадрата — верхняя точка периметра.
     */
    @Test
    fun `у всех форм место 1 наверху, а нумерация идёт по часовой`() {
        // Утверждение про «наверху» и «по часовой» общее; про «по центру» — нет, и это
        // не оговорка задним числом: у формы без торцов центра наверху просто не существует.
        val middle = TableSchema.WIDTH_DP / 2
        for (shape in shapes) {
            val spots = TableSchema.spots(shape, 10)
            val first = spots.first { it.seatNo == 1 }

            // По центру — только там, где у формы **есть чему** стоять по центру: голова
            // у длинного стола, верхняя точка окружности у круга. У «только напротив» торцы
            // пусты по построению, у квадрата верхняя сторона несёт ряд, а не одно место.
            if (shape == TableShape.WITH_HEADS || shape == TableShape.CIRCLE) {
                assertTrue(
                    abs(first.x - middle) < 1f,
                    "форма $shape поставила место 1 не по центру: x=${first.x}",
                )
            }
            assertTrue(first.y < TableSchema.HEIGHT_DP / 2, "форма $shape поставила место 1 не сверху")

            // По часовой: вторая половина номеров лежит слева, первая справа.
            // По часовой проверяется углом от центра, а не стороной: у квадрата место 2 ещё
            // на верхней стороне, и «справа ли оно» — вопрос не про ту фигуру.
            //
            // Отсчёт ведётся **от места 1**, а не от верхней точки схемы: у квадрата верхняя
            // сторона несёт ряд, и место 1 стоит чуть левее вершины — законно. Утверждение
            // здесь про порядок обхода, а не про то, где именно начинается верх.
            fun angleOf(spot: ChipSpot) =
                atan2(spot.y - TableSchema.HEIGHT_DP / 2, spot.x - middle).toDouble()

            val base = angleOf(first)
            val turned = spots.sortedBy { it.seatNo }.map { spot ->
                val a = angleOf(spot) - base
                if (a < -0.001) a + 2 * PI else a
            }
            assertEquals(
                turned.sorted(),
                turned,
                "форма $shape нумерует не по часовой: углы от места 1 — $turned",
            )
        }
    }

    /** У круга все места равноудалены от центра — иначе это не круг, а что-то другое. */
    @Test
    fun `круг держит места на одном радиусе`() {
        val cx = TableSchema.WIDTH_DP / 2
        val cy = TableSchema.HEIGHT_DP / 2
        val radii = TableSchema.spots(TableShape.CIRCLE, 12).map { spot ->
            hypot(spot.x - cx, spot.y - cy)
        }
        val spread = radii.max() - radii.min()
        assertTrue(spread < 0.01f, "радиусы разъехались на $spread dp — круг перестал быть кругом")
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
