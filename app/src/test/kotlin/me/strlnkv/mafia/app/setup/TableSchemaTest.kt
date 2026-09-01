package me.strlnkv.mafia.app.setup

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.common.SeatNameFit
import me.strlnkv.mafia.app.common.SeatNameRule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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

    /**
     * **Измеренный предел каждой формы, а не желаемый.** Стол приложение допускает до 24 мест
     * (`SeatViewModel.MAX_PLAYER_COUNT`), а схема 360 × 470 с ячейкой 52 × 60 столько
     * не несёт **ни в одной** форме. Это дефект схемы, а не проверки, и он старше новых форм:
     * старая проверка его не видела, потому что смотрела ровно на десять мест.
     *
     * Пределы записаны поимённо, а не одним общим числом: у форм разная геометрия, и просевшая
     * на единицу форма должна падать сама, а не прятаться за самой слабой.
     *
     * **У квадрата 16 пережило освобождение углов — и это замер, а не совпадение.** Пока
     * в углах сидели, полезной длины у вертикальных сторон было 308 dp, у горизонтальных 204;
     * теперь 188 и 204. Стороне всё равно достаётся не больше четырёх мест, и предел остался
     * тот же. Упирается он теперь в другое: семнадцатое место сажает на верхнюю сторону
     * пятого, и шаг внутри стороны падает до 51 dp при ячейке в 52.
     *
     * **Зазор у угловой пары по-прежнему нулевой, но теперь он нулевой по двум осям сразу.**
     * Крайнее место верхней стороны отстоит от крайнего места левой ровно на ширину ячейки
     * по X **и** ровно на её высоту по Y, то есть проверка проходит по включающему `>=`
     * дважды, и каждого раза хватило бы отдельно. Раньше хватало только X: по Y эта пара
     * стояла на нуле, потому что вертикальные стороны доходили до угла.
     *
     * Потребуй здесь настоящий просвет хотя бы в 0.5 dp — предел квадрата падает с 16 до 5,
     * ровно как падал и до правки. Включающий порог — свойство всей схемы, а не квадрата.
     */
    private val carries = mapOf(
        TableShape.WITH_HEADS to 12,
        TableShape.FACING_ONLY to 14,
        TableShape.SQUARE to 16,
        TableShape.CIRCLE to 14,
    )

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
     * Здесь предел каждой формы и **меряется** — числа в [carries] держатся этой проверкой.
     */
    @Test
    fun `ни одна форма не смыкает места на столах, которые схема несёт`() {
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
     * **Схема сама отвечает, какой стол она несёт.** Экран гасит вид «Стол» по этому ответу,
     * а не по числу, переписанному в соседний файл: число, скопированное из замера, устареет
     * в тот день, когда поменяется ячейка, и никто об этом не узнает.
     *
     * Здесь ответ сверяется с пределами, измеренными в тесте выше. Пределы записаны поимённо
     * по той же причине: просевшая на единицу форма должна падать сама.
     */
    @Test
    fun `ответ схемы про «несёт» сходится с измеренным пределом`() {
        assertEquals(shapes.toSet(), carries.keys, "появилась форма без измеренного предела")

        for (shape in shapes) {
            val limit = carries.getValue(shape)
            for (seats in 4..limit) {
                assertTrue(TableSchema.carries(shape, seats), "форма $shape обязана нести $seats мест")
            }
            assertFalse(
                TableSchema.carries(shape, limit + 1),
                "форма $shape говорит, что несёт ${limit + 1} мест, а замер говорит про $limit",
            )
        }
    }

    /**
     * «Несёт» — это ровно «не смыкает и не вылезает», а не отдельное мнение схемы о себе.
     *
     * Проверка нужна затем, что вид «Стол» гасится этим ответом: подмени кто-нибудь расчёт
     * записанной таблицей чисел, экран начнёт открывать схему, на которой фишки налезают.
     */
    @Test
    fun `«несёт» значит «не смыкает и не вылезает», и ничего сверх этого`() {
        for (shape in shapes) {
            for (seats in 1..24) {
                val spots = TableSchema.spots(shape, seats)
                val apart = spots.all { a ->
                    spots.all { b ->
                        a.seatNo >= b.seatNo ||
                            abs(a.x - b.x) >= TableSchema.CELL_WIDTH_DP ||
                            abs(a.y - b.y) >= TableSchema.CELL_HEIGHT_DP
                    }
                }
                val inside = spots.all {
                    it.x - TableSchema.CELL_WIDTH_DP / 2 >= 0f &&
                        it.x + TableSchema.CELL_WIDTH_DP / 2 <= TableSchema.WIDTH_DP &&
                        it.y - TableSchema.CELL_HEIGHT_DP / 2 >= 0f &&
                        it.y + TableSchema.CELL_HEIGHT_DP / 2 <= TableSchema.HEIGHT_DP
                }
                assertEquals(
                    apart && inside,
                    TableSchema.carries(shape, seats),
                    "форма $shape на $seats местах: расчёт и ответ схемы разошлись",
                )
            }
        }
    }

    /** Стола на ноль мест не бывает, и схема не должна отвечать «несу» на пустоту. */
    @Test
    fun `стол без мест схема не несёт`() {
        for (shape in shapes) {
            assertFalse(TableSchema.carries(shape, 0), "форма $shape взялась нести стол на ноль мест")
            assertFalse(TableSchema.carries(shape, -1), "форма $shape взялась нести стол на -1 место")
        }
    }

    /**
     * **Переключатель предлагает все формы, какие схема умеет считать.** Раньше две из
     * четырёх были посчитаны и покрыты, но до экрана не доходили: квадрат и круг жили только
     * в тестах. Ценой была не одна недоступная форма — вид «Стол» гасился по двум формам
     * из четырёх, и стол на пятнадцать мест, который квадрат несёт, оставался списком.
     *
     * Порядок — часть утверждения: он же порядок сегментов и он же порядок умолчания.
     */
    @Test
    fun `переключатель предлагает все формы, которые схема умеет считать`() {
        assertEquals(shapes, TableShape.OFFERED, "форма, посчитанная схемой, обязана дойти до экрана")
        assertEquals(
            listOf(TableShape.WITH_HEADS, TableShape.FACING_ONLY, TableShape.SQUARE, TableShape.CIRCLE),
            TableShape.OFFERED,
            "сначала две длинные формы — они отвечают на один вопрос, — потом геометрия",
        )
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

    /**
     * Полукоординаты кольца квадрата, снятые с самой раскладки: по X — правая сторона,
     * по Y — нижняя. Переписывать сюда 154 значило бы завести вторую копию числа, которая
     * разойдётся с первой в день, когда поменяется ячейка или поле схемы.
     */
    private val squareRing: Pair<Float, Float> = TableSchema.spots(TableShape.SQUARE, 16).let { spots ->
        (spots.maxOf { it.x } - TableSchema.WIDTH_DP / 2) to (spots.maxOf { it.y } - TableSchema.HEIGHT_DP / 2)
    }

    /**
     * **В углах квадратного стола не сидит никто — у всех четырёх сторон.**
     *
     * Владелец сказал это словами: «режим стола квадрат не должен разводить игроков по углам
     * стола, должно быть по ширине и длине». До правки углы освобождали только горизонтальные
     * стороны, а вертикальные шли от угла до угла — то есть крайние места верхней и нижней
     * сторон стояли ровно в углу.
     *
     * «Угол пуст» здесь значит ровно то же, что «места не смыкаются» значит везде в этой
     * схеме: от каждого из четырёх углов любое место отстоит либо на ширину ячейки по X,
     * либо на её высоту по Y. Порог тот же включающий — другого в этой схеме нет.
     *
     * Проверяется по всем столам, какие форма несёт, а не по десяти местам: остаток от
     * деления на четыре гуляет по сторонам, и «кто стоит крайним» меняется с числом мест.
     */
    @Test
    fun `у квадрата в углах стола никто не сидит`() {
        val cx = TableSchema.WIDTH_DP / 2
        val cy = TableSchema.HEIGHT_DP / 2
        // Полукоордината кольца берётся из самой раскладки, а не переписывается сюда числом:
        // на его линиях места сторон и лежат. Отступ углов её не двигает — он укорачивает
        // полосу внутри стороны, а не само кольцо.
        val halfX = squareRing.first
        val halfY = squareRing.second
        val corners = listOf(
            cx - halfX to cy - halfY,
            cx + halfX to cy - halfY,
            cx + halfX to cy + halfY,
            cx - halfX to cy + halfY,
        )

        for (seats in 4..carries.getValue(TableShape.SQUARE)) {
            for (spot in TableSchema.spots(TableShape.SQUARE, seats)) {
                for ((cornerX, cornerY) in corners) {
                    val clear = abs(spot.x - cornerX) >= TableSchema.CELL_WIDTH_DP ||
                        abs(spot.y - cornerY) >= TableSchema.CELL_HEIGHT_DP
                    assertTrue(
                        clear,
                        "квадрат на $seats местах: место ${spot.seatNo} (${spot.x}, ${spot.y}) " +
                            "село в угол ($cornerX, $cornerY)",
                    )
                }
            }
        }
    }

    /**
     * Места квадрата лежат **по сторонам** — на четырёх линиях кольца и больше нигде.
     *
     * Вторая половина той же просьбы владельца: «должно быть по ширине и длине стола».
     * Без этого утверждения «в углах никто не сидит» выполнила бы и раскладка, разбросавшая
     * места как угодно внутри схемы.
     */
    @Test
    fun `места квадрата стоят по сторонам стола`() {
        val cx = TableSchema.WIDTH_DP / 2
        val cy = TableSchema.HEIGHT_DP / 2
        val (halfX, halfY) = squareRing

        for (seats in 4..carries.getValue(TableShape.SQUARE)) {
            for (spot in TableSchema.spots(TableShape.SQUARE, seats)) {
                val onVertical = abs(abs(spot.x - cx) - halfX) < 0.01f
                val onHorizontal = abs(abs(spot.y - cy) - halfY) < 0.01f
                assertTrue(
                    onVertical || onHorizontal,
                    "квадрат на $seats местах: место ${spot.seatNo} (${spot.x}, ${spot.y}) " +
                        "стоит не на стороне стола",
                )
            }
        }
    }

    // ── Столешница ───────────────────────────────────────────────────────────────

    /**
     * **Круглый стол обязан читаться кругом.** Пока круг до переключателя не доходил, под
     * ним рисовалась та же длинная полоса, что и под длинным столом; заметить это было нечем,
     * потому что до круга было не дотянуться. Здесь «круглая» значит одно: скругление равно
     * половине стороны, а стороны равны между собой.
     */
    @Test
    fun `у круга столешница круглая, у остальных форм — нет`() {
        val circle = TableSchema.surface(TableShape.CIRCLE)
        assertEquals(circle.width, circle.height, "круглая столешница обязана быть квадратной в габарите")
        assertEquals(circle.width / 2, circle.radius, "скругление в половину стороны — это и есть круг")

        for (shape in shapes - TableShape.CIRCLE) {
            val top = TableSchema.surface(shape)
            assertTrue(
                top.radius < minOf(top.width, top.height) / 2,
                "форма $shape получила круглую столешницу",
            )
        }
    }

    /** Столешница — часть схемы, а не то, что из неё торчит. */
    @Test
    fun `столешница каждой формы лежит внутри схемы`() {
        for (shape in shapes) {
            val top = TableSchema.surface(shape)
            assertTrue(top.width > 0f && top.height > 0f, "форма $shape отдала пустую столешницу")
            assertTrue(
                top.x >= 0f && top.y >= 0f &&
                    top.x + top.width <= TableSchema.WIDTH_DP &&
                    top.y + top.height <= TableSchema.HEIGHT_DP,
                "форма $shape вывела столешницу за схему 360×470",
            )
        }
    }

    /**
     * **Имя под фишкой ложится на фон, а не на линию столешницы.** Проверяется по всем столам,
     * которые форма несёт, а не по десяти местам: у круга и квадрата кольцо мест не двигается
     * от их числа, а у длинных форм двигается колонка — и именно она подходит к полосе ближе
     * всего.
     *
     * **Круглая столешница меряется кругом, а не своим габаритом.** Прямоугольник вокруг
     * круга задевает ячейку углом там, где сам круг до неё не достаёт, — и по этой мерке
     * круглый стол приходилось держать вдвое меньше кольца мест, оставляя между ними
     * 36 dp пустоты. Мерка была грубее фигуры, а платил за это рисунок.
     */
    @Test
    fun `столешница не залезает ни под одну ячейку места`() {
        for (shape in shapes) {
            val top = TableSchema.surface(shape)
            val round = top.radius >= top.width / 2 - 0.01f
            val cx = top.x + top.width / 2
            val cy = top.y + top.height / 2

            for (seats in 4..carries.getValue(shape)) {
                for (spot in TableSchema.spots(shape, seats)) {
                    val overlap = if (round) {
                        // Ближайшая точка ячейки к центру круга: расстояние по каждой оси
                        // уменьшается на половину ячейки, но не ниже нуля.
                        val dx = maxOf(0f, abs(spot.x - cx) - TableSchema.CELL_WIDTH_DP / 2)
                        val dy = maxOf(0f, abs(spot.y - cy) - TableSchema.CELL_HEIGHT_DP / 2)
                        hypot(dx, dy) < top.width / 2
                    } else {
                        val overlapX = spot.x + TableSchema.CELL_WIDTH_DP / 2 > top.x &&
                            spot.x - TableSchema.CELL_WIDTH_DP / 2 < top.x + top.width
                        val overlapY = spot.y + TableSchema.CELL_HEIGHT_DP / 2 > top.y &&
                            spot.y - TableSchema.CELL_HEIGHT_DP / 2 < top.y + top.height
                        overlapX && overlapY
                    }
                    assertFalse(
                        overlap,
                        "форма $shape на $seats местах: ячейка ${spot.seatNo} легла на столешницу",
                    )
                }
            }
        }
    }

    /**
     * **Столешница круга подходит к местам, а не жмётся в середину.**
     *
     * Найдено на телефоне: круглый стол выходил вдвое меньше кольца мест, и между ним
     * и ближайшим углом ячейки оставалось 36 dp — стол читался кружком в середине схемы,
     * а не столом, за которым сидят.
     *
     * Проверка держит просвет с двух сторон: он обязан быть (иначе имя ляжет на линию)
     * и обязан быть небольшим (иначе стол снова уедет от мест).
     */
    @Test
    fun `круглый стол стоит близко к своим местам`() {
        val top = TableSchema.surface(TableShape.CIRCLE)
        val cx = top.x + top.width / 2
        val cy = top.y + top.height / 2

        val clearances = TableSchema.spots(TableShape.CIRCLE, 10).map { spot ->
            val dx = maxOf(0f, abs(spot.x - cx) - TableSchema.CELL_WIDTH_DP / 2)
            val dy = maxOf(0f, abs(spot.y - cy) - TableSchema.CELL_HEIGHT_DP / 2)
            hypot(dx, dy) - top.width / 2
        }

        assertTrue(clearances.min() > 0f, "стол налез на ячейку: просвет ${clearances.min()}")
        assertTrue(
            clearances.min() <= 12f,
            "между столом и ближайшей ячейкой ${clearances.min()} dp — стол снова уехал в середину",
        )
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

    /**
     * **Подпись под фишкой живёт в колонке имени и не выходит за неё.** Ширина колонки —
     * это ширина ячейки: разъедься они, и `spots` начнёт ставить людей внахлёст.
     */
    @Test
    fun `окно подписи равно ячейке`() {
        assertEquals(TableSchema.CELL_WIDTH_DP, TableSchema.NAME_COLUMN_DP)
    }

    /**
     * **Длинное имя больше не пропадает под фишкой** — оно едет маятником в той же колонке.
     *
     * Прежде здесь стояло «целиком или никак», и «никак» означало место с одним номером:
     * «Александрина» просит 74 dp при 11 sp против колонки в 52. Довод «обрезок врёт про
     * длину» верен, но пустое место врёт сильнее — оно молчит ровно тогда, когда ведущий
     * ищет человека за столом глазами.
     *
     * Заодно ушёл **счёт ширины по числу букв**: коэффициент 0.56 на знак был заменой замера
     * и врал на «Шшш» против «Ilil». Теперь ширину меряет `TextMeasurer` на устройстве —
     * тем же кодом, что и на плитках мест ([SeatNameRule]).
     */
    @Test
    fun `длинному имени под фишкой достаётся маятник, а не пустота`() {
        val window = TableSchema.NAME_COLUMN_DP.dp
        assertEquals(SeatNameFit.WHOLE, SeatNameRule.fitInWindow("Кирилл", 37.dp, window))
        assertEquals(SeatNameFit.MARQUEE, SeatNameRule.fitInWindow("Александрина", 74.dp, window))
        assertEquals(SeatNameFit.HIDDEN, SeatNameRule.fitInWindow("", 0.dp, window))
        assertEquals(SeatNameFit.HIDDEN, SeatNameRule.fitInWindow("   ", 0.dp, window))
    }

    /** Маятник проезжает ровно то, что не влезло в колонку, — ни dp сверх. */
    @Test
    fun `ход маятника под фишкой считается той же колонкой`() {
        val window = TableSchema.NAME_COLUMN_DP.dp
        assertEquals(22.dp, SeatNameRule.travelInWindow(74.dp, window))
        assertEquals(0.dp, SeatNameRule.travelInWindow(37.dp, window))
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

    /**
     * **Почему круг не «несёт любое число, если уменьшать фишки».**
     *
     * Такое решение было принято и отменено этим замером. Проверка считает ту же лестницу,
     * что описана в KDoc `TableSchema.carries`, и держит её числами: пока она зелёная,
     * довод за предел 14 стоит на арифметике, а не на памяти.
     *
     * Считается по тем же точкам, что рисует схема, но своей ячейкой: сжимать ячейку внутри
     * `TableSchema` незачем — вопрос был именно «а если сжать».
     */
    @Test
    fun `уменьшение ячейки не окупает круг`() {
        fun carriesWith(seats: Int, cellWidth: Float, cellHeight: Float): Boolean {
            val spots = TableSchema.spots(TableShape.CIRCLE, seats)
            for (spot in spots) {
                if (spot.x - cellWidth / 2 < 0f || spot.x + cellWidth / 2 > TableSchema.WIDTH_DP) return false
                if (spot.y - cellHeight / 2 < 0f || spot.y + cellHeight / 2 > TableSchema.HEIGHT_DP) return false
            }
            for (i in spots.indices) {
                for (j in i + 1 until spots.size) {
                    val a = spots[i]
                    val b = spots[j]
                    if (abs(a.x - b.x) < cellWidth && abs(a.y - b.y) < cellHeight) return false
                }
            }
            return true
        }

        fun limit(scale: Float): Int = (4..SeatViewModel.MAX_PLAYER_COUNT).last { seats ->
            carriesWith(seats, TableSchema.CELL_WIDTH_DP * scale, TableSchema.CELL_HEIGHT_DP * scale)
        }

        // **Сжатие работает — и в этом вся беда.** Стол на 24 круг несёт, но только
        // с половинной ячейкой: фишка 22 dp, имя 5.5 sp. Довод за предел не в том, что
        // не помещается, а в том, чем за это платят.
        val половина = limit(0.5f)
        assertTrue(
            половина >= SeatViewModel.MAX_PLAYER_COUNT,
            "половинная ячейка перестала нести 24 — таблица в KDoc разошлась с замером",
        )
        assertTrue(
            TableSchema.CHIP_DP * 0.5f < 36f,
            "фишка половинной ячейки вдруг стала пригодной под палец — предел можно пересматривать",
        )

        // Цена шага, на котором фишка ещё остаётся фишкой: 0.8 даёт 35 dp под палец
        // и 8.8 sp под имя, а покупает всего два места.
        assertTrue(
            limit(0.8f) - limit(1f) <= 2,
            "уменьшение ячейки на пятую часть стало окупаться — лестницу надо пересчитать",
        )

        // Фишка обязана оставаться целью касания хотя бы настолько, насколько она ею
        // была: 44 dp — уже уступка §4, и уходить ниже неё схема не имеет права.
        assertTrue(
            TableSchema.CHIP_DP >= 36f,
            "фишка ушла под 36 dp — по схеме перетаскивают, а не смотрят",
        )
    }

}