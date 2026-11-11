package me.strlnkv.mafia.app.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.hypot
import kotlin.math.min
import me.strlnkv.mafia.app.R

/**
 * Семь рисунков главного экрана: шесть на клетках сетки и один в шапке.
 *
 * **Это не иконки и не знаки фракций и ролей** ([[signs-and-glyphs#Words name an action and a sign repeats it]]). Системных иконок в приложении нет ни одной, и запрет
 * держит `ButtonRegistryTest`; закрытый алфавит фракций и ролей ([[signs-and-glyphs#Faction by silhouette and role by one mark]]) здесь ни при чём: в него
 * «архив» и «статистика» не входят и входить не могут. Здесь третье: **навигация, а не
 * действие внутри экрана**. Рисунок называет клетку быстрее подписи и молчит про её
 * содержимое, а заучивать его не приходится: под каждым стоит слово.
 *
 * Рисуются они нами, вектором, а не берутся из набора, и живут в том же поле 24 × 24, что
 * знак роли ([GLYPH_FIELD]), тем же способом кладут обводку в целые пиксели
 * ([glyphStrokePx]) и тем же кодом рисуют примитивы ([drawPrimitive]). Вторая копия
 * примитивов разошлась бы с первой молча и по одной правке за раз.
 *
 * **Ползунки вместо шестерёнки** — не вкус. Шестерёнка на двадцати dp либо теряет зубья
 * и превращается в круг с лучами, то есть в переключатель яркости, либо становится кашей.
 * Два ползунка с бегунками остаются двумя ползунками и на этом размере, и ни с чем не
 * путаются.
 */
enum class MenuMark {
    /** Клуб: двое, а не один. Один человек читается как «профиль», а это список людей. */
    CLUB,

    /** Роли: три фракционных примитива кластером. Единственный рисунок из алфавита фракций и ролей ([[signs-and-glyphs#Faction by silhouette and role by one mark]]). */
    ROLES,

    /** Архив: ящик с крышкой. */
    ARCHIVE,

    /** Статистика: три столбца разной высоты. */
    STATS,

    /** Новая партия: плюс. */
    NEW_GAME,

    /** Продолжить партию: стрелка вперёд. */
    RESUME,

    /** Настройки: два ползунка с бегунками. */
    SETTINGS,
}

/**
 * Рост рисунка. Двадцать, а не девятнадцать из [[2026-08-30-visual-system]] (§4): одно число на весь набор дешевле двух,
 * а разницу в один dp не видно ни на клетке, ни в шапке.
 */
val MENU_GLYPH: Dp = 20.dp

/**
 * Ниже шестнадцати не рисуется — по той же причине, что и знак роли ([ROLE_GLYPH_MIN]):
 * обводка становится тоньше пикселя раньше, чем фигура перестаёт быть собой.
 */
val MENU_GLYPH_MIN: Dp = 16.dp

/**
 * Рисунок навигации. Цвет **передаётся, а не берётся из палитры**: на контурной клетке он
 * приглушённый, на залитой — цвет фона, на мёртвой — инертный, и решает это клетка,
 * а не рисунок.
 */
@Composable
fun MenuGlyph(mark: MenuMark, color: Color, modifier: Modifier = Modifier, size: Dp = MENU_GLYPH) {
    require(size >= MENU_GLYPH_MIN) { stringResource(R.string.common_menu_glyph_too_small, size.toString(), MENU_GLYPH_MIN.toString()) }
    Canvas(modifier = modifier.size(size)) { drawMenuMark(mark, color) }
}

// ── Поле и обводка ───────────────────────────────────────────────────────────────

/** Толщина обводки в единицах поля. Тоньше [GLYPH_STROKE] знака роли: рисунок крупнее фигуры. */
internal const val MENU_STROKE = 1.6f

/**
 * Рамка одного примитива в кластере «Ролей», в единицах поля.
 *
 * Восемь из двадцати четырёх — не подгон под макет, а то, что из него следует: при таком
 * размере чернила кластера занимают 15.4 × 14.5 поля, то есть ровно столько же, сколько
 * занимают остальные шесть рисунков обводкой. Крупнее кластер был бы тяжелее их: залитая
 * фигура читается плотнее контурной той же ширины.
 */
internal const val CLUSTER_FRAME = 8f

/**
 * Воздух между соседями кластера — та же полторы единицы, что толщина обводки знака роли.
 * Одно число на оба зазора, горизонтальный и вертикальный: разные дали бы кластеру
 * направление, которого у него нет.
 */
internal const val CLUSTER_AIR = GLYPH_STROKE

// ── Чернила ──────────────────────────────────────────────────────────────────────

/**
 * Из чего состоит рисунок. Данные, а не команды отрисовки, — затем же, зачем данными
 * сделаны метки ролей ([MarkInk]): геометрию проверяют числом, а `DrawScope` в юнит-тесте
 * не заводится.
 *
 * Все координаты — в единицах поля 24 × 24 ([GLYPH_FIELD]).
 */
internal sealed interface MenuInk {

    /** Окружность контуром: голова, бегунок ползунка. */
    data class Ring(val center: Offset, val radius: Float) : MenuInk

    /**
     * Ломаная. [corner] скругляет внутренние вершины, ноль оставляет их острыми; [closed]
     * замыкает её и скругляет вершину замыкания вместе с остальными.
     */
    data class Poly(
        val points: List<Offset>,
        val corner: Float = 0f,
        val closed: Boolean = false,
    ) : MenuInk

    /** Кубическая кривая: плечи. */
    data class Curve(val from: Offset, val c1: Offset, val c2: Offset, val to: Offset) : MenuInk

    /** Залитый примитив ([[signs-and-glyphs#Faction by silhouette and role by one mark]]) — только в кластере «Ролей». */
    data class Solid(val primitive: Primitive, val center: Offset, val frame: Float) : MenuInk
}

/**
 * Чернила рисунка. Числа сняты с макета 01 [[design/screens.html]] в его же поле 24 × 24 — кроме
 * кластера «Ролей», который считается по долям ([[signs-and-glyphs#Primitives are equalised by emitted light]]), а не повторяет макетные радиусы:
 * в макете круг, ромб и треугольник нарисованы «на глаз» и излучают неодинаково.
 */
internal fun menuInk(mark: MenuMark): List<MenuInk> = when (mark) {
    // Двое: голова с плечами и вторая, меньше и позади. Второй человек обрезан рамкой
    // намеренно, он и говорит «список», а не «профиль».
    MenuMark.CLUB -> listOf(
        MenuInk.Ring(Offset(9f, 9f), 3.4f),
        MenuInk.Curve(Offset(3.4f, 19.6f), Offset(3.4f, 16.5f), Offset(5.9f, 14.4f), Offset(9f, 14.4f)),
        MenuInk.Curve(Offset(9f, 14.4f), Offset(12.1f, 14.4f), Offset(14.6f, 16.5f), Offset(14.6f, 19.6f)),
        MenuInk.Ring(Offset(17f, 8f), 2.6f),
        MenuInk.Curve(Offset(15.6f, 13.2f), Offset(18.6f, 13.2f), Offset(20.6f, 15.2f), Offset(20.6f, 18.2f)),
    )

    MenuMark.ROLES -> roleCluster()

    // Крышка отдельной фигурой, ящик под ней и ручка внутри.
    MenuMark.ARCHIVE -> listOf(
        MenuInk.Poly(
            points = listOf(
                Offset(3.4f, 4.6f),
                Offset(20.6f, 4.6f),
                Offset(20.6f, 9f),
                Offset(3.4f, 9f),
            ),
            corner = 1.6f,
            closed = true,
        ),
        MenuInk.Poly(
            points = listOf(
                Offset(5.2f, 9f),
                Offset(5.2f, 20f),
                Offset(18.8f, 20f),
                Offset(18.8f, 9f),
            ),
            corner = 1.6f,
        ),
        MenuInk.Poly(listOf(Offset(10f, 13f), Offset(14f, 13f))),
    )

    MenuMark.STATS -> listOf(
        MenuInk.Poly(listOf(Offset(4.6f, 19.4f), Offset(4.6f, 13f))),
        MenuInk.Poly(listOf(Offset(11.4f, 19.4f), Offset(11.4f, 6f))),
        MenuInk.Poly(listOf(Offset(18.2f, 19.4f), Offset(18.2f, 10.4f))),
    )

    MenuMark.NEW_GAME -> listOf(
        MenuInk.Poly(listOf(Offset(12f, 5.4f), Offset(12f, 18.6f))),
        MenuInk.Poly(listOf(Offset(5.4f, 12f), Offset(18.6f, 12f))),
    )

    MenuMark.RESUME -> listOf(
        MenuInk.Poly(listOf(Offset(5f, 12f), Offset(18f, 12f))),
        MenuInk.Poly(listOf(Offset(12.6f, 6.4f), Offset(18.2f, 12f), Offset(12.6f, 17.6f))),
    )

    // Верхний ползунок с бегунком справа, нижний с бегунком слева: два одинаково
    // поставленных бегунка читались бы как знак равенства.
    MenuMark.SETTINGS -> listOf(
        MenuInk.Poly(listOf(Offset(3.5f, 8.5f), Offset(12.4f, 8.5f))),
        MenuInk.Poly(listOf(Offset(17.6f, 8.5f), Offset(20.5f, 8.5f))),
        MenuInk.Ring(Offset(15f, 8.5f), 2.6f),
        MenuInk.Poly(listOf(Offset(3.5f, 15.5f), Offset(6.4f, 15.5f))),
        MenuInk.Poly(listOf(Offset(11.6f, 15.5f), Offset(20.5f, 15.5f))),
        MenuInk.Ring(Offset(9f, 15.5f), 2.6f),
    )
}

/**
 * Кластер «Ролей»: круг и ромб сверху, треугольник снизу.
 *
 * **В ряд они не встали.** Три фигуры в строку не заполняют квадрат по высоте: рисунок
 * получается лентой, а соседние шесть — квадратами. Кластер занимает обе стороны поля.
 *
 * Считается, а не выписывается числами, по двум причинам. Первая: доли примитивов —
 * не габарит, а **равный излучаемый свет** ([[signs-and-glyphs#Primitives are equalised by emitted light]]), и круг, ромб и треугольник тянутся
 * от своего центра по-разному. Вторая, из неё же: центры рядов **не совпадают с центром
 * поля**. Ромб дотягивается дальше круга, треугольник вниз ближе, чем вверх, — и ряд,
 * поставленный по центрам, встал бы по чернилам вбок. Здесь по центру поля стоят
 * **чернила**: и у верхнего ряда по горизонтали, и у кластера целиком по вертикали.
 */
internal fun roleCluster(): List<MenuInk.Solid> {
    val frame = CLUSTER_FRAME
    val axis = GLYPH_CENTRE

    val circle = CIRCLE_RADIUS * frame
    val diamond = DIAMOND_REACH * frame
    val apex = TRIANGLE_APEX * frame
    val base = TRIANGLE_BASE * frame

    // Верхний ряд: от чернил круга до чернил ромба, с воздухом посередине.
    val pitch = circle + CLUSTER_AIR + diamond
    val skew = (circle - diamond) / 2f
    val top = axis + (diamond - (diamond + CLUSTER_AIR + apex) - base) / 2f

    return listOf(
        MenuInk.Solid(Primitive.CIRCLE, Offset(axis - pitch / 2f + skew, top), frame),
        MenuInk.Solid(Primitive.DIAMOND, Offset(axis + pitch / 2f + skew, top), frame),
        MenuInk.Solid(Primitive.TRIANGLE, Offset(axis, top + diamond + CLUSTER_AIR + apex), frame),
    )
}

// ── Отрисовка ────────────────────────────────────────────────────────────────────

/**
 * Рисунок на холст. Обводка кладётся целым числом пикселей ([glyphStrokePx]) — половина
 * пикселя размазывается на три и делает контур серым.
 */
internal fun DrawScope.drawMenuMark(mark: MenuMark, color: Color) = drawInk(menuInk(mark), color)

/**
 * Отрисовка чернил — одна на все наборы: навигацию ([menuInk]) и контролы
 * ([controlInk]). Вторая копия этого цикла разошлась бы с первой молча и по одной
 * правке за раз — ровно то, от чего заведён сам [MenuInk].
 */
internal fun DrawScope.drawInk(ink: List<MenuInk>, color: Color) {
    val unit = size.minDimension / GLYPH_FIELD
    val line = Stroke(
        width = glyphStrokePx(MENU_STROKE, unit),
        cap = StrokeCap.Round,
        join = StrokeJoin.Round,
    )

    ink.forEach { piece ->
        when (piece) {
            is MenuInk.Solid -> drawPrimitive(
                primitive = piece.primitive,
                center = piece.center * unit,
                frame = piece.frame * unit,
                style = null,
                color = color,
            )

            is MenuInk.Ring -> drawCircle(color, piece.radius * unit, piece.center * unit, style = line)

            is MenuInk.Poly -> drawPath(polyPath(piece, unit), color, style = line)

            is MenuInk.Curve -> drawPath(curvePath(piece, unit), color, style = line)
        }
    }
}

private fun curvePath(curve: MenuInk.Curve, unit: Float): Path = Path().apply {
    val from = curve.from * unit
    val c1 = curve.c1 * unit
    val c2 = curve.c2 * unit
    val to = curve.to * unit
    moveTo(from.x, from.y)
    cubicTo(c1.x, c1.y, c2.x, c2.y, to.x, to.y)
}

/**
 * Ломаная со скруглёнными вершинами. Радиус урезается половиной каждого прилегающего
 * ребра: скругление, съевшее ребро целиком, вывернуло бы фигуру наизнанку — и вывернуло бы
 * молча, потому что на макете таких коротких рёбер нет, а на правке они появляются.
 */
private fun polyPath(poly: MenuInk.Poly, unit: Float): Path {
    val points = poly.points.map { it * unit }
    val radius = poly.corner * unit
    val path = Path()
    if (points.size < 2) return path

    if (!poly.closed) {
        path.moveTo(points.first().x, points.first().y)
        for (i in 1 until points.size - 1) {
            path.bend(points[i - 1], points[i], points[i + 1], radius)
        }
        path.lineTo(points.last().x, points.last().y)
        return path
    }

    val size = points.size
    val start = points[0] + direction(points[0], points[1]) * reach(radius, points[0], points[1])
    path.moveTo(start.x, start.y)
    for (step in 1..size) {
        val i = step % size
        path.bend(points[(i + size - 1) % size], points[i], points[(i + 1) % size], radius)
    }
    path.close()
    return path
}

/** Одна скруглённая вершина: подойти по ребру, срезать угол квадратичной кривой, выйти. */
private fun Path.bend(previous: Offset, corner: Offset, next: Offset, radius: Float) {
    val back = reach(radius, corner, previous)
    val forward = reach(radius, corner, next)
    val enter = corner + direction(corner, previous) * back
    val leave = corner + direction(corner, next) * forward
    lineTo(enter.x, enter.y)
    quadraticTo(corner.x, corner.y, leave.x, leave.y)
}

/** Насколько срез отходит от вершины: не дальше половины ребра. */
private fun reach(radius: Float, from: Offset, to: Offset): Float =
    min(radius, hypot(to.x - from.x, to.y - from.y) / 2f)

/** Единичный вектор от [from] к [to]; для совпавших точек — нулевой, а не бесконечный. */
private fun direction(from: Offset, to: Offset): Offset {
    val length = hypot(to.x - from.x, to.y - from.y)
    return if (length == 0f) Offset.Zero else Offset((to.x - from.x) / length, (to.y - from.y) / length)
}
