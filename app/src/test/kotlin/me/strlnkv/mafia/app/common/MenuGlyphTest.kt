package me.strlnkv.mafia.app.common

import androidx.compose.ui.geometry.Offset
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.strlnkv.mafia.app.AppSourceTree

/**
 * Рисунки главного экрана.
 *
 * Проверять здесь нужно три вещи, и ни одну из них не видно на скриншоте одного телефона:
 * что рисунок **не вылезает за поле** вместе со своей обводкой, что кластер «Ролей» стоит
 * по центру и собран из **тех же** примитивов ([[signs-and-glyphs#Primitives are equalised by emitted light]]),
 * а не из их копии, и что системных иконок в приложении по-прежнему нет ни одной.
 *
 * Последнее особенно: набор значков возвращается **одной строкой в `build.gradle.kts`**,
 * и после неё каждый следующий рисунок дешевле взять готовым, чем нарисовать. Именно этого
 * и не заводит [[signs-and-glyphs#Words name an action and a sign repeats it]].
 */
class MenuGlyphTest {

    // ── Поле ─────────────────────────────────────────────────────────────────────

    /** Пустого рисунка не бывает: `when` без ветки вернул бы пустой список молча. */
    @Test
    fun `у каждой клетки есть рисунок`() {
        MenuMark.entries.forEach { mark ->
            assertTrue(menuInk(mark).isNotEmpty(), "$mark рисуется ничем")
        }
    }

    /**
     * **Рисунок вместе с обводкой помещается в поле 24 × 24.** Не в габарит, а с запасом
     * на половину толщины: обводка ложится по центру линии, и фигура, дотянувшаяся до края
     * поля, вылезла бы за него ровно на 0.8 единицы — то есть срезалась бы `Canvas`
     * без единого слова.
     */
    @Test
    fun `рисунок с обводкой не вылезает за поле`() {
        val margin = MENU_STROKE / 2f
        MenuMark.entries.forEach { mark ->
            val box = boundsOf(mark)
            assertTrue(box.left - margin >= -TOLERANCE, "$mark вылез влево: ${box.left}")
            assertTrue(box.top - margin >= -TOLERANCE, "$mark вылез вверх: ${box.top}")
            assertTrue(box.right + margin <= GLYPH_FIELD + TOLERANCE, "$mark вылез вправо: ${box.right}")
            assertTrue(box.bottom + margin <= GLYPH_FIELD + TOLERANCE, "$mark вылез вниз: ${box.bottom}")
        }
    }

    /**
     * **Ни один рисунок не крупнее и не мельче набора.** Один, занявший всё поле рядом
     * с соседом вполовину меньше, читался бы как «главный» — а сетка называет шесть равных
     * разделов, и главное на ней сказано заливкой, а не размером рисунка.
     *
     * Равенство здесь **не габаритное, и это намеренно**. Плюс занимает 13.2 единицы, а ящик
     * архива 17.2, и так и должно быть: плотная фигура читается тяжелее разреженной той же
     * ширины, поэтому крестам и стрелкам в любом наборе дают меньше поля. Проверяется полоса,
     * в которой держится весь набор, а не совпадение чисел.
     */
    @Test
    fun `ни один рисунок не выбивается из набора размером`() {
        MenuMark.entries.forEach { mark ->
            val box = boundsOf(mark)
            assertTrue(box.width in MIN_SPAN..MAX_SPAN, "$mark занял по ширине ${box.width} из $GLYPH_FIELD")
            assertTrue(box.height in MIN_SPAN..MAX_SPAN, "$mark занял по высоте ${box.height} из $GLYPH_FIELD")
        }
    }

    // ── Кластер «Ролей» ──────────────────────────────────────────────────────────

    /** Три примитива и все три разные: кластер называет три фракции, а не три круга. */
    @Test
    fun `кластер собран из трёх разных примитивов`() {
        val cluster = roleCluster()
        assertEquals(3, cluster.size)
        assertEquals(Primitive.entries.toSet(), cluster.map { it.primitive }.toSet())
    }

    /**
     * **Рамка у всех трёх одна.** Из этого и следует равный излучаемый свет: доли примитивов
     * ([[signs-and-glyphs#Primitives are equalised by emitted light]]) подобраны внутри общей рамки,
     * и примитив, нарисованный своей, стал бы ярче или тусклее соседей — молча, потому что габарит почти не изменится.
     */
    @Test
    fun `все три примитива кластера стоят в одной рамке`() {
        assertEquals(listOf(CLUSTER_FRAME, CLUSTER_FRAME, CLUSTER_FRAME), roleCluster().map { it.frame })
    }

    /**
     * **Кластер, а не ряд.** Три фигуры в строку не заполняют квадрат по высоте: рисунок
     * получается лентой, а соседние шесть — квадратами. Треугольник обязан стоять ниже обоих.
     */
    @Test
    fun `треугольник стоит под кругом и ромбом, а не рядом с ними`() {
        val cluster = roleCluster().associateBy { it.primitive }
        val top = cluster.getValue(Primitive.CIRCLE).center.y
        assertEquals(top, cluster.getValue(Primitive.DIAMOND).center.y, "круг и ромб стоят в один ряд")
        assertTrue(
            cluster.getValue(Primitive.TRIANGLE).center.y > top,
            "треугольник встал в ряд с остальными — кластер снова стал лентой",
        )
    }

    /**
     * **По центру стоят чернила, а не центры фигур.** Ромб дотягивается от своего центра
     * дальше круга, а треугольник вниз ближе, чем вверх; ряд, выровненный по центрам, встал бы
     * по чернилам вбок на полторы единицы — ровно столько же, сколько занимает воздух между
     * фигурами, то есть заметно.
     */
    @Test
    fun `чернила кластера стоят по центру поля`() {
        val box = boundsOf(MenuMark.ROLES)
        assertNear(GLYPH_CENTRE, (box.left + box.right) / 2f, "кластер уехал по горизонтали")
        assertNear(GLYPH_CENTRE, (box.top + box.bottom) / 2f, "кластер уехал по вертикали")

        // Габарит назван числом, а не выведен из тех же констант: иначе проверка подтверждала бы
        // формулу и молчала бы о том, что кластер вырос или сел.
        assertNear(15.388f, box.width, "ширина чернил кластера")
        assertNear(14.468f, box.height, "высота чернил кластера")
    }

    /**
     * Воздух между соседями один и тот же по обеим осям. Разный дал бы кластеру направление,
     * которого у него нет: три фракции равны, и рисунок обязан говорить то же самое.
     */
    @Test
    fun `воздух между фигурами кластера одинаков по обеим осям`() {
        val cluster = roleCluster().associateBy { it.primitive }
        val circle = cluster.getValue(Primitive.CIRCLE)
        val diamond = cluster.getValue(Primitive.DIAMOND)
        val triangle = cluster.getValue(Primitive.TRIANGLE)

        val horizontal = (diamond.center.x - primitiveReach(Primitive.DIAMOND, diamond.frame)) -
            (circle.center.x + primitiveReach(Primitive.CIRCLE, circle.frame))
        val vertical = (triangle.center.y - TRIANGLE_APEX * triangle.frame) -
            (diamond.center.y + DIAMOND_REACH * diamond.frame)

        assertNear(CLUSTER_AIR, horizontal, "воздух по горизонтали")
        assertNear(CLUSTER_AIR, vertical, "воздух по вертикали")
    }

    /**
     * Кластер — единственный рисунок из алфавита ([[signs-and-glyphs#Faction by silhouette and role by one mark]]),
     * и примитивы в нём **залитые**: контурные читались бы как знаки ролей без метки,
     * то есть как «мирный, мафия, маньяк», а клетка ведёт в каталог целиком.
     */
    @Test
    fun `примитивы кластера залитые, и больше залитых фигур в наборе нет`() {
        MenuMark.entries.forEach { mark ->
            val solids = menuInk(mark).filterIsInstance<MenuInk.Solid>()
            if (mark == MenuMark.ROLES) {
                assertEquals(3, solids.size)
            } else {
                assertEquals(emptyList(), solids, "$mark завёл залитый примитив: он достаётся только кластеру ролей ([[signs-and-glyphs#Faction by silhouette and role by one mark]])")
            }
        }
    }

    // ── Обводка ──────────────────────────────────────────────────────────────────

    /**
     * Обводка кладётся целым числом пикселей на всех плотностях, на которых рисунок живёт.
     * Половина пикселя размазывается на три, и контурная линия становится серой — на скриншоте
     * это видно только рядом с той же линией, положенной верно.
     */
    @Test
    fun `обводка ложится целым числом пикселей`() {
        listOf(1f, 1.5f, 2f, 2.625f, 3f, 3.5f, 4f).forEach { density ->
            val unit = MENU_GLYPH.value * density / GLYPH_FIELD
            val stroke = glyphStrokePx(MENU_STROKE, unit)
            assertEquals(stroke, stroke.toInt().toFloat(), "на плотности $density обводка вышла дробной")
            assertTrue(stroke >= 1f, "на плотности $density обводка тоньше пикселя")
        }
    }

    // ── Иконок по-прежнему нет ───────────────────────────────────────────────────

    /**
     * **Набор значков в приложение не приехал.** Проверяется и текст сборки, и импорты:
     * зависимость и импорт — два разных шага к одному и тому же, и первый из них не видно
     * ни в одном диффе экрана.
     */
    @Test
    fun `набора системных значков в приложении нет`() {
        val builds = listOf("app/build.gradle.kts", "gradle/libs.versions.toml")
            .map { root.resolve(it) }
            .filter { it.isFile }
        assertTrue(builds.isNotEmpty(), "не найдены файлы сборки — проверка смотрит в пустоту")
        builds.forEach { file ->
            assertTrue(
                "material-icons" !in file.readText(),
                "${file.name} завёл набор значков: после этой строки каждый следующий рисунок " +
                    "дешевле взять готовым, чем нарисовать ([[signs-and-glyphs#Words name an action and a sign repeats it]])",
            )
        }

        val offenders = sources
            .filter { "androidx.compose.material.icons" in it.readText() }
            .map { it.name }
        assertEquals(emptyList(), offenders, "системные значки приехали в: $offenders")
    }

    // ── Разбор ───────────────────────────────────────────────────────────────────

    private data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        val width: Float get() = right - left
        val height: Float get() = bottom - top
    }

    /**
     * Габарит чернил рисунка. У кривой берутся её опорные точки: они лежат снаружи самой
     * кривой, то есть оценка идёт в сторону запаса, а не срезанной линии.
     */
    private fun boundsOf(mark: MenuMark): Box {
        val corners = menuInk(mark).flatMap { ink ->
            when (ink) {
                is MenuInk.Ring -> spread(ink.center, ink.radius, ink.radius)
                is MenuInk.Poly -> ink.points
                is MenuInk.Curve -> listOf(ink.from, ink.c1, ink.c2, ink.to)
                is MenuInk.Solid -> when (ink.primitive) {
                    Primitive.TRIANGLE -> listOf(
                        Offset(ink.center.x - TRIANGLE_HALF_WIDTH * ink.frame, ink.center.y - TRIANGLE_APEX * ink.frame),
                        Offset(ink.center.x + TRIANGLE_HALF_WIDTH * ink.frame, ink.center.y + TRIANGLE_BASE * ink.frame),
                    )

                    else -> {
                        val reach = primitiveReach(ink.primitive, ink.frame)
                        spread(ink.center, reach, reach)
                    }
                }
            }
        }
        return Box(
            left = corners.minOf { it.x },
            top = corners.minOf { it.y },
            right = corners.maxOf { it.x },
            bottom = corners.maxOf { it.y },
        )
    }

    private fun spread(center: Offset, dx: Float, dy: Float): List<Offset> =
        listOf(Offset(center.x - dx, center.y - dy), Offset(center.x + dx, center.y + dy))

    private fun assertNear(expected: Float, actual: Float, hint: String) {
        assertTrue(abs(actual - expected) < TOLERANCE, "$hint: ожидалось $expected, получено $actual")
    }

    private val root: File = run {
        AppSourceTree.repoRoot()
    }

    private val sources: List<File> = root.resolve(SOURCE_PATH)
        .walkTopDown()
        .filter { it.isFile && it.extension == "kt" }
        .toList()

    private companion object {
        const val SOURCE_PATH = "app/src/main/kotlin/me/strlnkv/mafia/app"
        const val TOLERANCE = 0.01f

        /** Полоса, в которой держится весь набор: от половины поля до трёх четвертей. */
        const val MIN_SPAN = 11f
        const val MAX_SPAN = 18f
    }
}
