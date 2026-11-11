package me.strlnkv.mafia.app.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaColors
import me.strlnkv.mafia.engine.Ability
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Actor
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.Passive
import me.strlnkv.mafia.engine.Reveals
import me.strlnkv.mafia.engine.Role
import me.strlnkv.mafia.engine.TargetRule

/**
 * Три примитива — весь алфавит фракций ([[signs-and-glyphs#Faction by silhouette and role by one mark]]). Разведены по сине-жёлтой оси, которую сохраняют
 * все распространённые формы цветовой аномалии: **цвет здесь подкрепление, сообщение несёт
 * силуэт.**
 */
enum class Primitive { CIRCLE, DIAMOND, TRIANGLE }

/**
 * Один модификатор поверх примитива — и больше ничего. Шестнадцать самостоятельных силуэтов
 * это шестнадцать вещей для заучивания; здесь заучиваются три, а дальше работает добавка.
 *
 * **Словарь закрыт, и каждая добавка значит во всём наборе одно и то же** ([[signs-and-glyphs#Faction by silhouette and role by one mark]]). Счётной
 * трактовки в нём нет намеренно: подпись «две точки — два голоса» учит считать, и тогда
 * точка шерифа читается как «один раз», а это неправда. Роли различает **расположение
 * и размер**, а не количество.
 */
enum class Mark {
    /** Примитив залит — базовая роль фракции: мирный, мафия, маньяк. */
    NONE,

    /** Точка выше оси — смотрит. Шериф, дон. */
    DOT,

    /** Та же точка плюс вторая, меньше и ниже, — смотрит глубже: ясновидящий. */
    DOT_DEEPER,

    /** Пара точек под осью — вес в голосовании: мэр. */
    PAIR,

    /** Залитый сегмент внизу — закрывает ночью: телохранитель. */
    SEGMENT_BOTTOM,

    /**
     * Залитый сегмент вверху — закрывает днём: заступник (круг), адвокат (ромб).
     * Единственная добавка, работающая через фракции: один смысл — одна форма по обе
     * стороны стола.
     */
    SEGMENT_TOP,

    /** Короткий штрих в правом верхнем секторе — стреляет: стрелок. */
    SPARK,

    /** Сквозной штрих наискось — отменяет: путана. */
    STRIKE,

    /** Крест вверху слева — лечит: доктор. Единственная пиктограмма набора. */
    CROSS,

    /** Контур утолщён целиком — выстрел не берёт: бессмертный. */
    HEAVY,

    /** Контур разорван — блок не берёт: тихушник. */
    BROKEN,

    /** Вложенный чужой примитив со сдвигом — двойная принадлежность: крёстный. */
    NESTED,
}

/**
 * Знак роли: примитив фракции плюс модификатор. Пара, а не картинка, — потому что
 * различимость проверяется парой: два разных знака обязаны отличаться либо примитивом,
 * либо модификатором, и тест это стережёт.
 */
@Immutable
data class RoleMark(
    val primitive: Primitive,
    val mark: Mark,
    /** Чем роль притворяется. Заполнено только у [Mark.NESTED]. */
    val disguisedAs: Primitive? = null,
)

fun primitiveOf(faction: Faction): Primitive = when (faction) {
    Faction.RED -> Primitive.CIRCLE
    Faction.BLACK -> Primitive.DIAMOND
    Faction.NEUTRAL -> Primitive.TRIANGLE
}

/**
 * Знак выводится из того, **что роль делает**, а не из её служебного имени.
 *
 * Таблица по `RoleId` совпала бы со списком §07 макетов на всех шестнадцати встроенных ролях
 * и молча выдала бы голый примитив на семнадцатой: ведущий заводит «Провидицу», и она обязана
 * получить точку — потому что смотрит, — а не остаться безымянным кругом рядом с мирным.
 *
 * Пассив старше способности: крёстный стреляет вместе со всеми, но носит он не выстрел,
 * а вложенный примитив — то единственное, чем отличается от прочей мафии.
 */
fun roleMark(role: Role): RoleMark {
    val primitive = primitiveOf(role.faction)
    return when (role.passive) {
        Passive.SHOWS_AS_RED -> RoleMark(primitive, Mark.NESTED, Primitive.CIRCLE)
        Passive.SHOWS_AS_BLACK -> RoleMark(primitive, Mark.NESTED, Primitive.DIAMOND)
        Passive.IMMUNE_TO_BLOCK -> RoleMark(primitive, Mark.BROKEN)
        Passive.SURVIVES_FIRST_ATTACK -> RoleMark(primitive, Mark.HEAVY)
        Passive.DOUBLE_VOTE -> RoleMark(primitive, Mark.PAIR)
        Passive.NONE -> RoleMark(primitive, markOf(role))
    }
}

/**
 * Способность, которой у базовой роли фракции нет. Общий выстрел мафии и одиночный выстрел
 * маньяка — это и есть их фракции, а не отличие внутри неё: залитый ромб уже сказал «стреляет
 * вместе с чёрными». У красных базовой способности нет вовсе, поэтому выстрел красного —
 * отличие, и он получает штрих.
 */
private fun isFactionBaseline(faction: Faction, ability: Ability): Boolean = when (faction) {
    Faction.BLACK -> ability.action == ActionKind.ATTACK && ability.actor == Actor.FACTION
    Faction.NEUTRAL -> ability.action == ActionKind.ATTACK && ability.actor == Actor.SOLO
    Faction.RED -> false
}

private fun markOf(role: Role): Mark {
    val ability = role.abilities.firstOrNull { !isFactionBaseline(role.faction, it) }
        ?: return Mark.NONE

    return when (ability.action) {
        ActionKind.BLOCK -> Mark.STRIKE
        // Точная роль вместо фракции — «смотрит глубже», вторая точка. У чёрных проверка одна
        // на фракцию, и разводить внутри неё нечего: дон носит ту же точку, что шериф.
        ActionKind.CHECK ->
            if (ability.reveals == Reveals.EXACT_ROLE && role.faction != Faction.BLACK) {
                Mark.DOT_DEEPER
            } else {
                Mark.DOT
            }
        // Лечит — крест; закрывает собой — сегмент внизу. Разница видна в правиле цели: доктору
        // нельзя дважды подряд одного, телохранителю можно любого, кроме себя.
        ActionKind.PROTECT_NIGHT ->
            if (ability.target == TargetRule.NOT_SAME_AS_LAST_NIGHT) Mark.CROSS else Mark.SEGMENT_BOTTOM
        // Щит днём — один смысл и одна форма по обе стороны стола: заступник в круге,
        // адвокат в ромбе. Разводит их примитив, а не добавка.
        ActionKind.PROTECT_VOTE -> Mark.SEGMENT_TOP
        ActionKind.ATTACK -> Mark.SPARK
    }
}

fun markColor(faction: Faction, colors: MafiaColors): Color = factionColor(faction, colors)

/**
 * Знак роли. **Появляется только на закрытом списке поверхностей** ([[signs-and-glyphs#Where a role sign may stand]]): карточка показа роли,
 * доска, редактор ролей (список и форма). Все они — либо в руках одного человека, либо после конца партии.
 * На плитке места знака роли нет никогда: плитка читается через плечо соседа.
 *
 * Размер по умолчанию 20 dp, а не 16: модификатор обязан остаться модификатором. На 16
 * точка и штрих съезжаются с контуром в третью фигуру, и «круг с точкой» перестаёт быть
 * кругом с точкой.
 */
@Composable
fun RoleGlyph(role: Role, modifier: Modifier = Modifier, size: Dp = 20.dp) {
    require(size >= ROLE_GLYPH_MIN) { stringResource(R.string.common_role_glyph_too_small, size.toString(), ROLE_GLYPH_MIN.toString()) }
    val colors = LocalMafiaColors.current
    val mark = roleMark(role)
    val ink = markColor(role.faction, colors)
    val shell = mark.disguisedAs?.let {
        // Контур обёртки красится тем, чем роль притворяется: крёстный проверяется красным,
        // и снаружи он красный. Внутри — свой цвет и свой примитив.
        markColor(if (it == Primitive.CIRCLE) Faction.RED else Faction.BLACK, colors)
    }

    Canvas(modifier = modifier.size(size)) {
        drawRoleMark(mark, ink, shell)
    }
}

// ── Поле, рамка, доли примитивов ─────────────────────────────────────────────────

/** Сторона поля знака в системе §07 макетов. */
internal const val GLYPH_FIELD = 24f

/** Центр фигуры: и по x, и по y. */
internal const val GLYPH_CENTRE = GLYPH_FIELD / 2f

/**
 * Рамка примитива внутри поля. **Рамка — контейнер, а не мера** ([[signs-and-glyphs#Primitives are equalised by emitted light]]): вписанность в общую
 * рамку не равна равенству веса, потому что круг занимает π/4 своего квадрата, ромб ровно
 * половину, а треугольник меньше. Внутри рамки каждый примитив стоит своей долей —
 * см. [CIRCLE_RADIUS] и соседей.
 */
internal const val GLYPH_FRAME = 23f

/**
 * Толщина обводки — одна на контур примитива и на все метки. Число задано в единицах поля,
 * но **на холст оно кладётся целым числом пикселей** ([glyphStrokePx]): полторы единицы
 * в отрисовке 20 dp это 1.25 dp, то есть ровно 2.5 пикселя на xhdpi, а половина пикселя
 * размазывается на три — и контурный штрих становится серым.
 */
internal const val GLYPH_STROKE = 1.5f

/** Утолщённый контур бессмертного: не метка внутри фигуры, а сама фигура толще. */
internal const val GLYPH_STROKE_HEAVY = 3.5f

/**
 * **Знак роли ниже 16 dp не рисуется.** Утверждение прошлой редакции «читается на 8 dp»
 * арифметически неверно: на 8 dp сама обводка равна половине пикселя на mdpi, и контур
 * пропадает раньше, чем метка внутри него.
 */
val ROLE_GLYPH_MIN = 16.dp

/** Обводка в целых пикселях — не тоньше одного и без половинок. */
internal fun glyphStrokePx(width: Float, unit: Float): Float =
    (width * unit).roundToInt().coerceAtLeast(1).toFloat()

/**
 * Доли рамки, дающие **равный излучаемый свет** ([[signs-and-glyphs#Primitives are equalised by emitted light]]). Это третья редакция размеров, и две
 * предыдущие ошибались по-разному, поэтому обе стоит держать рядом.
 *
 * *Первая.* Ромб строился повёрнутым на 45° квадратом в полный размер и вылезал за свои
 * границы на 41 % (√2 − 1): чёрные были **крупнее** красных. Починено заданием по диагоналям.
 *
 * *Вторая.* Вписавшись в общую рамку, ромб оказался **64 % площади круга** — чёрные стали
 * **тусклее** красных. Отсюда правило: одинаковый габарит даёт разную площадь, а глаз
 * в тёмной комнате читает площадь, а не габарит.
 *
 * *Третья и настоящая.* Уравнивать надо **не площадь, а свет**: жёлтый вдвое светлее
 * и синего, и красного, и равные площади сделали бы нейтралов самым ярким пятном экрана.
 * В рамке 10 круг d 7.56 (площадь 44.9), ромб по диагонали 9.8 (48.0), треугольник шириной
 * 7.16 (23.0) — и все трое дают 16.16 единиц света. Уровень задаёт ромб: он упирается
 * в рамку первым, круг и треугольник спускаются к нему.
 */
internal const val CIRCLE_RADIUS = 0.378f

/** Половина диагонали ромба: 9.8 в рамке 10. */
internal const val DIAMOND_REACH = 0.49f

/** Половина ширины треугольника: 7.16 в рамке 10. */
internal const val TRIANGLE_HALF_WIDTH = 0.358f

/**
 * Треугольник посажен **по центроиду, а не по рамке**: центр тяжести лежит на 12 % ниже
 * центра рамки, и в строке списка он сидел ниже соседей. Отсюда две несимметричные доли:
 * вершина выше центра на [TRIANGLE_APEX], основание ниже на [TRIANGLE_BASE].
 */
internal const val TRIANGLE_APEX = 0.427f
internal const val TRIANGLE_BASE = 0.214f

/**
 * Доля площади примитива, которую занимает залитый сегмент. Одна на все три примитива:
 * «закрывает» обязано светить одинаково и в круге, и в ромбе, иначе заступник ярче адвоката
 * ровно на разницу форм. У круга это хорда на 3.4 от центра — там же, где стоит точка
 * шерифа; у ромба и треугольника положение хорды считается из этой доли.
 */
internal const val SEGMENT_SHARE = 0.2576f

/**
 * Хорда сегмента круга в долях радиуса — численный корень уравнения площади для
 * [SEGMENT_SHARE]: аналитически оно не обращается. Число сторожится тестом, который
 * считает площадь сегмента обратно.
 */
private const val CIRCLE_SEGMENT_CHORD = 0.3908f

/**
 * Разрыв контура у тихушника — длина по контуру, в единицах поля. **5.5, а не 4:** круглый
 * колпачок удлиняет штрих на половину толщины с каждой стороны и съедал у разрыва 37 % —
 * то есть ровно то, чем тихушник и отличается от прочей мафии.
 */
internal const val CONTOUR_GAP = 5.5f

/**
 * И колпачков у разорванного контура нет вовсе. Скругление стыков остаётся: углы ромба —
 * то, чем он отличается от круга, и терять их нельзя.
 */
internal val CONTOUR_CAP: StrokeCap = StrokeCap.Butt

/**
 * Вложенный примитив крёстного: доля рамки и сдвиг от центра. **Знак приложения — ромб
 * внутри круга**, и ни один знак роли не имеет права повторить эту композицию: крёстный
 * строился ровно так же и был лаунчером на карточке роли. Его примитив уменьшен и сдвинут
 * вниз-вправо — сдвиг и есть отличие.
 */
internal const val NESTED_SCALE = 0.4259f
internal const val NESTED_SHIFT = 2.2f

/** Реальный размер примитива в поле 24 × 24. */
internal fun primitiveReach(primitive: Primitive, frame: Float): Float = when (primitive) {
    Primitive.CIRCLE -> CIRCLE_RADIUS * frame
    Primitive.DIAMOND -> DIAMOND_REACH * frame
    Primitive.TRIANGLE -> TRIANGLE_HALF_WIDTH * frame
}

/** Площадь примитива — то, из чего вместе со светлотой краски считается излучаемый свет. */
internal fun primitiveArea(primitive: Primitive, frame: Float): Float = when (primitive) {
    Primitive.CIRCLE -> (Math.PI * CIRCLE_RADIUS * CIRCLE_RADIUS).toFloat() * frame * frame
    Primitive.DIAMOND -> 2f * DIAMOND_REACH * DIAMOND_REACH * frame * frame
    Primitive.TRIANGLE -> TRIANGLE_HALF_WIDTH * (TRIANGLE_APEX + TRIANGLE_BASE) * frame * frame
}

/** Точка внутри примитива. Смещения — от центра фигуры. */
internal fun insidePrimitive(primitive: Primitive, dx: Float, dy: Float, frame: Float): Boolean =
    when (primitive) {
        Primitive.CIRCLE -> hypot(dx, dy) <= CIRCLE_RADIUS * frame
        Primitive.DIAMOND -> abs(dx) + abs(dy) <= DIAMOND_REACH * frame
        Primitive.TRIANGLE -> {
            val apex = -TRIANGLE_APEX * frame
            val base = TRIANGLE_BASE * frame
            dy in apex..base &&
                abs(dx) <= TRIANGLE_HALF_WIDTH * frame * (dy - apex) / (base - apex)
        }
    }

/**
 * Где лежит хорда залитого сегмента — по y, в системе поля. [top] сверху, иначе снизу.
 * Считается из [SEGMENT_SHARE], а не подбирается: сегмент обязан быть одной доли во всех
 * трёх примитивах.
 */
internal fun segmentChord(primitive: Primitive, frame: Float, top: Boolean): Float = when (primitive) {
    Primitive.CIRCLE -> {
        val away = CIRCLE_SEGMENT_CHORD * CIRCLE_RADIUS * frame
        if (top) GLYPH_CENTRE - away else GLYPH_CENTRE + away
    }

    Primitive.DIAMOND -> {
        val away = DIAMOND_REACH * frame * (1f - sqrt(2f * SEGMENT_SHARE))
        if (top) GLYPH_CENTRE - away else GLYPH_CENTRE + away
    }

    // У треугольника верх и низ несимметричны: сверху отсекается подобный треугольник,
    // снизу остаётся трапеция, и одна доля площади даёт две разные высоты.
    Primitive.TRIANGLE -> {
        val apex = GLYPH_CENTRE - TRIANGLE_APEX * frame
        val height = (TRIANGLE_APEX + TRIANGLE_BASE) * frame
        apex + height * sqrt(if (top) SEGMENT_SHARE else 1f - SEGMENT_SHARE)
    }
}

/**
 * Чернила модификатора — данными, а не вызовами рисования. Отдельный тип, потому что
 * положение метки **меряется**, а не осматривается: восьмое столкновение с системным значком
 * нашлось счётом центра метки относительно центра фигуры, и такой счёт возможен только над
 * числами. Вызовы `DrawScope` посчитать нельзя, поэтому геометрия живёт здесь, а
 * [drawRoleMark] её лишь выводит на холст.
 *
 * Система координат — 24 × 24, как в §07 макетов; центр фигуры — [GLYPH_CENTRE].
 */
internal sealed interface MarkInk {

    /** Залитый кружок. */
    data class Dot(val x: Float, val y: Float, val radius: Float) : MarkInk

    /** Ломаная в обводке [GLYPH_STROKE]: x, y, x, y… */
    data class Line(val points: List<Float>) : MarkInk {
        constructor(vararg points: Float) : this(points.toList())
    }

    /** Залитая часть самого примитива, отсечённая горизонтальной хордой. */
    data class Segment(
        val primitive: Primitive,
        val frame: Float,
        val chord: Float,
        val top: Boolean,
    ) : MarkInk
}

/**
 * **Модификатор смещён от центра либо асимметричен** ([[signs-and-glyphs#A modifier sits off centre or is asymmetric]]). Центрированная замкнутая метка
 * внутри круга — это всегда какой-нибудь системный контрол: крест по центру `add_circle`,
 * две вертикальные черты «пауза», шеврон вниз `expand_circle_down`, точка — радиокнопка,
 * кольцо в кольце `trip_origin`, три точки в ряд `more_horiz`.
 *
 * Правило проверяется **счётом**: центроид метки отстоит от центра примитива не меньше чем
 * на 2 dp в отрисовке 20 dp, либо у метки нет оси симметрии. И **счёта мало**: ясновидящий,
 * собранный столбиком из трёх точек, счёт проходил и был `more_vert` — это ловится
 * отрисовкой в увеличении, а не расчётом.
 *
 * Пусто у тех модификаторов, которые метки не рисуют вовсе, а меняют сам примитив:
 * утолщённый контур, разрыв контура, вложенная фигура. Правило про центр им нечего
 * нарушать — оно про метку внутри фигуры, а не про фигуру.
 */
internal fun markInk(mark: RoleMark): List<MarkInk> = when (mark.mark) {
    Mark.NONE, Mark.HEAVY, Mark.BROKEN, Mark.NESTED -> emptyList()

    // Точка стоит на той же высоте, где у круга проходит хорда сегмента: одна горизонталь
    // на весь словарь, и «смотрит» не спорит с «закрывает» по месту.
    Mark.DOT -> listOf(MarkInk.Dot(GLYPH_CENTRE, DOT_Y, DOT_RADIUS))

    // Вторая точка меньше и **вбок**, а не под первой: три точки в столбик — `more_vert`,
    // а две на одной вертикали симметричны, и правило требует смещения **либо** асимметрии —
    // столбик не давал ни того, ни другого, центроид уходил от центра на 1.2 dp при пороге 2.
    Mark.DOT_DEEPER -> listOf(
        MarkInk.Dot(GLYPH_CENTRE, DOT_Y, DOT_RADIUS),
        MarkInk.Dot(15.6f, 14.4f, 1.7f),
    )

    // Пара под осью, а не две вертикальные черты: те — кнопка «пауза». Низ круга —
    // примета одного мэра: ясновидящий с него ушёл вбок. Точки разнесены и уменьшены:
    // зазор между ними был 1.10 dp, то есть один пиксель на mdpi, и сглаживание сливало
    // пару в одно широкое пятно — знак «два голоса» переставал быть парой.
    Mark.PAIR -> listOf(
        MarkInk.Dot(8.9f, 14.9f, 1.85f),
        MarkInk.Dot(15.1f, 14.9f, 1.85f),
    )

    Mark.SEGMENT_TOP -> listOf(segment(mark.primitive, top = true))
    Mark.SEGMENT_BOTTOM -> listOf(segment(mark.primitive, top = false))

    // Вверх-влево и короче: крест по центру — `add_circle`.
    Mark.CROSS -> listOf(
        MarkInk.Line(8.97f, 6.14f, 8.97f, 12.19f),
        MarkInk.Line(5.95f, 9.16f, 12f, 9.16f),
    )

    // Короткий штрих в правом верхнем секторе. Через центр он был бы `remove_circle`,
    // а в ромбе ещё и делил бы фигуру пополам.
    Mark.SPARK -> listOf(MarkInk.Line(12.76f, 11.24f, 17.3f, 6.7f))

    // Угол выбран не на глаз: диагональ 45° параллельна граням ромба и даёт три параллельные
    // полоски вместо перечёркивания, вертикаль делит ромб пополам и читается как «два».
    // Работает только крутой наклон, не совпадающий ни с гранью, ни с осью.
    Mark.STRIKE -> listOf(MarkInk.Line(8.6f, 1.2f, 15.4f, 22.8f))
}

/** Высота точки «смотрит» и радиус — из §07 макетов. */
private const val DOT_Y = 8.6f
private const val DOT_RADIUS = 2.74f

private fun segment(primitive: Primitive, top: Boolean) = MarkInk.Segment(
    primitive = primitive,
    frame = GLYPH_FRAME,
    chord = segmentChord(primitive, GLYPH_FRAME, top),
    top = top,
)

/**
 * Геометрия — из §07 макетов, в системе координат 24 × 24, отмасштабированной под размер.
 * Числа не округляются «по месту»: примитивы обязаны излучать одинаково, а вес фигуры
 * на малом размере целиком держится на этих десятых.
 */
private fun DrawScope.drawRoleMark(mark: RoleMark, ink: Color, shell: Color?) {
    val unit = size.minDimension / GLYPH_FIELD
    fun u(value: Float) = value * unit
    val center = Offset(u(GLYPH_CENTRE), u(GLYPH_CENTRE))
    val stroke = Stroke(
        width = glyphStrokePx(GLYPH_STROKE, unit),
        cap = StrokeCap.Round,
        join = StrokeJoin.Round,
    )
    val frame = u(GLYPH_FRAME)

    if (mark.mark == Mark.NESTED && mark.disguisedAs != null) {
        drawPrimitive(mark.disguisedAs, center, frame, stroke, shell ?: ink)
        drawPrimitive(
            primitive = mark.primitive,
            center = Offset(center.x + u(NESTED_SHIFT), center.y + u(NESTED_SHIFT)),
            frame = frame * NESTED_SCALE,
            style = null,
            color = ink,
        )
        return
    }

    if (mark.mark == Mark.NONE) {
        drawPrimitive(mark.primitive, center, frame, null, ink)
        return
    }

    when (mark.mark) {
        // Утолщение — не метка внутри фигуры, а сама фигура толще, поэтому его нет в [markInk].
        Mark.HEAVY -> drawPrimitive(
            primitive = mark.primitive,
            center = center,
            frame = frame,
            style = Stroke(
                width = glyphStrokePx(GLYPH_STROKE_HEAVY, unit),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
            color = ink,
        )

        // Разрыв пришёл на место пунктира: на 20 dp штрих 2.7 dp через промежуток 2.2 dp давал
        // 2.5 периода на грань, у каждого угла своя фаза, и угол — ровно то, чем ромб
        // отличается от круга, — выпадал в пустоту. Один разрыв от фазы не зависит.
        Mark.BROKEN -> drawPath(
            path = brokenOutline(mark.primitive, center, frame, u(CONTOUR_GAP)),
            color = ink,
            style = Stroke(width = stroke.width, cap = CONTOUR_CAP, join = StrokeJoin.Round),
        )

        else -> drawPrimitive(mark.primitive, center, frame, stroke, ink)
    }

    for (piece in markInk(mark)) when (piece) {
        is MarkInk.Dot ->
            drawCircle(color = ink, radius = u(piece.radius), center = Offset(u(piece.x), u(piece.y)))

        is MarkInk.Line -> drawPath(
            path = Path().apply {
                moveTo(u(piece.points[0]), u(piece.points[1]))
                for (i in 2 until piece.points.size step 2) lineTo(u(piece.points[i]), u(piece.points[i + 1]))
            },
            color = ink,
            style = stroke,
        )

        is MarkInk.Segment -> drawPath(
            path = segmentPath(piece.primitive, center, frame, u(piece.chord), piece.top),
            color = ink,
        )
    }
}

/**
 * Один примитив в своей доле рамки. **Ромб задаётся диагоналями, а не поворотом квадрата**
 * ([[signs-and-glyphs#Primitives are equalised by emitted light]]), и **рамка ему не мера**: доли [CIRCLE_RADIUS], [DIAMOND_REACH] и [TRIANGLE_HALF_WIDTH]
 * подобраны так, чтобы три фигуры излучали поровну.
 *
 * Отсюда же берёт свои три силуэта [FactionGlyph]: значок фракции на плитке и знак роли
 * обязаны быть одной фигурой в двух размерах, а не двумя похожими.
 */
internal fun DrawScope.drawPrimitive(
    primitive: Primitive,
    center: Offset,
    frame: Float,
    style: Stroke?,
    color: Color,
) {
    when (primitive) {
        Primitive.CIRCLE -> {
            val radius = CIRCLE_RADIUS * frame
            if (style == null) {
                drawCircle(color, radius, center)
            } else {
                drawCircle(color, radius, center, style = style)
            }
        }

        else -> {
            val path = primitivePath(primitive, center, frame)
            if (style == null) drawPath(path, color) else drawPath(path, color, style = style)
        }
    }
}

/** Ромб и треугольник — ломаными; круг сюда не попадает, у него своя команда рисования. */
private fun primitivePath(primitive: Primitive, center: Offset, frame: Float): Path =
    Path().apply {
        when (primitive) {
            Primitive.DIAMOND -> {
                val reach = DIAMOND_REACH * frame
                moveTo(center.x, center.y - reach)
                lineTo(center.x + reach, center.y)
                lineTo(center.x, center.y + reach)
                lineTo(center.x - reach, center.y)
            }

            else -> {
                val half = TRIANGLE_HALF_WIDTH * frame
                moveTo(center.x, center.y - TRIANGLE_APEX * frame)
                lineTo(center.x + half, center.y + TRIANGLE_BASE * frame)
                lineTo(center.x - half, center.y + TRIANGLE_BASE * frame)
            }
        }
        close()
    }

/** Залитый сегмент: часть примитива по одну сторону горизонтальной хорды. */
private fun segmentPath(
    primitive: Primitive,
    center: Offset,
    frame: Float,
    chord: Float,
    top: Boolean,
): Path {
    val away = chord - center.y
    return Path().apply {
        when (primitive) {
            Primitive.CIRCLE -> {
                val radius = CIRCLE_RADIUS * frame
                val half = sqrt((radius * radius - away * away).coerceAtLeast(0f))
                // Дуга идёт от левого конца хорды к правому — через верх или через низ.
                val fromLeft = Math.toDegrees(atan2(away.toDouble(), -half.toDouble())).toFloat()
                val opening = 180f - 2f * Math.toDegrees(atan2(abs(away).toDouble(), half.toDouble())).toFloat()
                arcTo(
                    rect = Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius),
                    startAngleDegrees = fromLeft,
                    sweepAngleDegrees = if (top) opening else -opening,
                    forceMoveTo = true,
                )
            }

            Primitive.DIAMOND -> {
                val reach = DIAMOND_REACH * frame
                val half = reach - abs(away)
                moveTo(center.x - half, chord)
                lineTo(center.x, if (top) center.y - reach else center.y + reach)
                lineTo(center.x + half, chord)
            }

            Primitive.TRIANGLE -> {
                val apex = center.y - TRIANGLE_APEX * frame
                val base = center.y + TRIANGLE_BASE * frame
                val full = TRIANGLE_HALF_WIDTH * frame
                val half = full * (chord - apex) / (base - apex)
                moveTo(center.x - half, chord)
                if (top) {
                    lineTo(center.x, apex)
                    lineTo(center.x + half, chord)
                } else {
                    lineTo(center.x - full, base)
                    lineTo(center.x + full, base)
                    lineTo(center.x + half, chord)
                }
            }
        }
        close()
    }
}

/**
 * Контур с одним разрывом посередине нижней правой грани. Место выбрано так, чтобы разрыв
 * не садился на угол: угол — ровно то, чем ромб отличается от круга, и терять его нельзя.
 */
private fun brokenOutline(primitive: Primitive, center: Offset, frame: Float, gap: Float): Path {
    if (primitive == Primitive.CIRCLE) {
        val radius = CIRCLE_RADIUS * frame
        val half = Math.toDegrees((gap / 2f / radius).toDouble()).toFloat()
        return Path().apply {
            arcTo(
                rect = Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius),
                startAngleDegrees = 45f + half,
                sweepAngleDegrees = 360f - 2f * half,
                forceMoveTo = true,
            )
        }
    }

    // Вершины по кругу, и первая грань — та, что идёт вниз-вправо: её и разрывает.
    val ring = contourRing(primitive, center, frame)
    val from = ring.first()
    val to = ring[1]
    val step = gap / 2f / hypot(to.x - from.x, to.y - from.y)
    val mid = Offset((from.x + to.x) / 2f, (from.y + to.y) / 2f)
    val run = Offset((to.x - from.x) * step, (to.y - from.y) * step)

    return Path().apply {
        moveTo(mid.x + run.x, mid.y + run.y)
        for (i in 1 until ring.size) lineTo(ring[i].x, ring[i].y)
        lineTo(from.x, from.y)
        lineTo(mid.x - run.x, mid.y - run.y)
    }
}

/**
 * Вершины ломаного примитива, начиная с той, от которой грань уходит вниз-вправо.
 * Круга здесь нет: у него граней нет, и разрыв кладётся дугой.
 */
private fun contourRing(primitive: Primitive, center: Offset, frame: Float): List<Offset> =
    if (primitive == Primitive.DIAMOND) {
        val reach = DIAMOND_REACH * frame
        listOf(
            Offset(center.x + reach, center.y),
            Offset(center.x, center.y + reach),
            Offset(center.x - reach, center.y),
            Offset(center.x, center.y - reach),
        )
    } else {
        val half = TRIANGLE_HALF_WIDTH * frame
        val base = center.y + TRIANGLE_BASE * frame
        listOf(
            Offset(center.x, center.y - TRIANGLE_APEX * frame),
            Offset(center.x + half, base),
            Offset(center.x - half, base),
        )
    }
