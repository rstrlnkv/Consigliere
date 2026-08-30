package me.strlnkv.mafia.app.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
 * Три примитива — весь алфавит фракций (§5). Разведены по сине-жёлтой оси, которую сохраняют
 * все распространённые формы цветовой аномалии: **цвет здесь подкрепление, сообщение несёт
 * силуэт.**
 */
enum class Primitive { CIRCLE, DIAMOND, TRIANGLE }

/**
 * Один модификатор поверх примитива — и больше ничего. Шестнадцать самостоятельных силуэтов
 * это шестнадцать вещей для заучивания; здесь заучиваются три, а дальше работает добавка.
 */
enum class Mark {
    /** Примитив залит — базовая роль фракции: мирный, мафия, маньяк. */
    NONE,

    /**
     * Точка в центре — смотрит. Шериф, дон. Единственная метка, оставленная в центре: её
     * носят двое, и совпадение с выбранной радиокнопкой снимается цветом — фракционные знаки
     * всегда цветные, а системных значков приложение не рисует вовсе (§5).
     */
    DOT,

    /** Три точки треугольником — видит больше: ясновидящий называет точную роль. */
    THREE_DOTS,

    /** Крест выше и левее центра — лечит. */
    CROSS,

    /** Шеврон вверх — закрывает собой. */
    CHEVRON,

    /** Дуга сверху — щит днём, у красных. */
    ARC,

    /** Второй контур — второй слой жизни. */
    RING,

    /** Черта: один выстрел у красных, щит днём у чёрных. */
    BAR,

    /** Две точки ниже оси — два голоса. */
    TWO_DOTS,

    /** Перечёркнуто — снимает чужую заявку. */
    SLASH,

    /** Пунктир — блок его не берёт. */
    DASHED,

    /** Свой примитив внутри чужого: тот, кто проверяется не тем, кто он есть. */
    DISGUISE,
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
    /** Чем роль притворяется. Заполнено только у [Mark.DISGUISE]. */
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
 * а обёртку — то единственное, чем отличается от прочей мафии.
 */
fun roleMark(role: Role): RoleMark {
    val primitive = primitiveOf(role.faction)
    return when (role.passive) {
        Passive.SHOWS_AS_RED -> RoleMark(primitive, Mark.DISGUISE, Primitive.CIRCLE)
        Passive.SHOWS_AS_BLACK -> RoleMark(primitive, Mark.DISGUISE, Primitive.DIAMOND)
        Passive.IMMUNE_TO_BLOCK -> RoleMark(primitive, Mark.DASHED)
        Passive.SURVIVES_FIRST_ATTACK -> RoleMark(primitive, Mark.RING)
        Passive.DOUBLE_VOTE -> RoleMark(primitive, Mark.TWO_DOTS)
        Passive.NONE -> RoleMark(primitive, markOf(role))
    }
}

/**
 * Способность, которой у базовой роли фракции нет. Общий выстрел мафии и одиночный выстрел
 * маньяка — это и есть их фракции, а не отличие внутри неё: залитый ромб уже сказал «стреляет
 * вместе с чёрными». У красных базовой способности нет вовсе, поэтому выстрел красного —
 * отличие, и он получает черту.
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
        ActionKind.BLOCK -> Mark.SLASH
        // Точная роль вместо фракции — «видит больше», три точки. У чёрных проверка одна
        // на фракцию, и разводить внутри неё нечего: дон носит ту же точку, что шериф.
        ActionKind.CHECK ->
            if (ability.reveals == Reveals.EXACT_ROLE && role.faction != Faction.BLACK) Mark.THREE_DOTS else Mark.DOT
        // Лечит — крест; закрывает собой — шеврон. Разница видна в правиле цели: доктору
        // нельзя дважды подряд одного, телохранителю можно любого, кроме себя.
        ActionKind.PROTECT_NIGHT ->
            if (ability.target == TargetRule.NOT_SAME_AS_LAST_NIGHT) Mark.CROSS else Mark.CHEVRON
        // Щит днём: у красных дуга, у чёрных черта. Один и тот же приём, две стороны стола.
        ActionKind.PROTECT_VOTE -> if (role.faction == Faction.BLACK) Mark.BAR else Mark.ARC
        ActionKind.ATTACK -> Mark.BAR
    }
}

fun markColor(faction: Faction, colors: MafiaColors): Color = factionColor(faction, colors)

/**
 * Знак роли. **Появляется ровно на трёх поверхностях** (§5): карточка показа роли, доска,
 * редактор ролей. Все три — либо в руках одного человека, либо после конца партии.
 * На плитке места знака роли нет никогда: плитка читается через плечо соседа.
 *
 * Размер по умолчанию 20 dp, а не 16: модификатор обязан остаться модификатором. На 16
 * точка и штрих съезжаются с контуром в третью фигуру, и «круг с точкой» перестаёт быть
 * кругом с точкой.
 */
@Composable
fun RoleGlyph(role: Role, modifier: Modifier = Modifier, size: Dp = 20.dp) {
    val colors = LocalMafiaColors.current
    val mark = roleMark(role)
    val ink = markColor(role.faction, colors)
    val shell = mark.disguisedAs?.let {
        // Кольцо обёртки красится тем, чем роль притворяется: крёстный проверяется красным,
        // и снаружи он красный. Внутри — свой цвет и свой примитив.
        markColor(if (it == Primitive.CIRCLE) Faction.RED else Faction.BLACK, colors)
    }

    Canvas(modifier = modifier.size(size)) {
        drawRoleMark(mark, ink, shell)
    }
}

/**
 * Чернила модификатора — данными, а не вызовами рисования. Отдельный тип, потому что
 * положение метки **меряется**, а не осматривается: пятое столкновение с системным значком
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

    /** Дуга окружности в той же обводке; углы — как у `drawArc`, ноль справа, вниз положительно. */
    data class Arc(
        val cx: Float,
        val cy: Float,
        val radius: Float,
        val fromDegrees: Float,
        val sweepDegrees: Float,
    ) : MarkInk
}

/** Сторона поля знака в системе §07. */
internal const val GLYPH_FIELD = 24f

/** Центр фигуры: и по x, и по y. */
internal const val GLYPH_CENTRE = GLYPH_FIELD / 2f

/** Толщина обводки — одна на контур примитива и на все метки. */
internal const val GLYPH_STROKE = 1.5f

/** Половина диагонали примитива в системе 24 × 24 — из §07 макетов. */
internal const val RADIUS = 10.4f

/**
 * **Модификатор смещён от центра либо асимметричен** (§5). Центрированная симметричная метка
 * внутри круга — это всегда какой-нибудь системный контрол: крест по центру `add_circle`,
 * две вертикальные черты «пауза», шеврон вниз `expand_circle_down`, три точки в ряд
 * `more_horiz`. Знак доктора стоит в списке ролей рядом с «Завести роль», и «плюс в кружке»
 * там читается как «добавить эту роль»; знак ясновидящего живёт на карточке, которую держит
 * игрок, и «ещё» обещает меню, которого нет.
 *
 * Пусто у тех модификаторов, которые метки не рисуют вовсе, а меняют сам примитив: второй
 * контур, пунктир, вложенная фигура. Правило про центр им нечего нарушать — оно про метку
 * внутри фигуры, а не про фигуру.
 */
internal fun markInk(mark: RoleMark): List<MarkInk> = when (mark.mark) {
    Mark.NONE, Mark.RING, Mark.DASHED, Mark.DISGUISE -> emptyList()

    Mark.DOT -> listOf(MarkInk.Dot(GLYPH_CENTRE, GLYPH_CENTRE, 3.3f))

    // Треугольником, а не в ряд: три точки в ряд — `more_horiz`, универсальное «ещё».
    Mark.THREE_DOTS -> listOf(
        MarkInk.Dot(12f, 7.8f, 1.7f),
        MarkInk.Dot(8.4f, 14f, 1.7f),
        MarkInk.Dot(15.6f, 14f, 1.7f),
    )

    // Вверх-влево и короче: крест по центру — `add_circle`.
    Mark.CROSS -> listOf(
        MarkInk.Line(9.4f, 6.6f, 9.4f, 13.4f),
        MarkInk.Line(6f, 10f, 12.8f, 10f),
    )

    // Вверх, а не вниз: шеврон вниз — `expand_circle_down`.
    Mark.CHEVRON -> listOf(MarkInk.Line(7.2f, 15.4f, 12f, 10.6f, 16.8f, 15.4f))

    Mark.ARC -> listOf(MarkInk.Arc(12f, 13.4f, 5.4f, fromDegrees = 180f, sweepDegrees = 180f))

    // Две точки ниже оси, а не две вертикальные черты: те — кнопка «пауза».
    Mark.TWO_DOTS -> listOf(
        MarkInk.Dot(9.2f, 14.2f, 2.1f),
        MarkInk.Dot(14.8f, 14.2f, 2.1f),
    )

    // Черта у красных стоит вертикально, у чёрных — поперёк: вертикаль в ромбе упёрлась бы
    // в его вершины, а поперечная в круге спорила бы с дугой заступника — и была бы
    // `remove_circle` вдобавок.
    Mark.BAR -> if (mark.primitive == Primitive.DIAMOND) {
        listOf(MarkInk.Line(6.5f, 12f, 17.5f, 12f))
    } else {
        listOf(MarkInk.Line(12f, 6.5f, 12f, 17.5f))
    }

    Mark.SLASH -> listOf(MarkInk.Line(5.2f, 18.8f, 18.8f, 5.2f))
}

/**
 * Геометрия — из §07 макетов, в системе координат 24 × 24, отмасштабированной под размер.
 * Числа не округляются «по месту»: примитивы обязаны выглядеть одинаково весомо, а вес
 * фигуры на малом размере целиком держится на этих десятых.
 */
private fun DrawScope.drawRoleMark(mark: RoleMark, ink: Color, shell: Color?) {
    val unit = size.minDimension / GLYPH_FIELD
    fun u(value: Float) = value * unit
    val center = Offset(u(GLYPH_CENTRE), u(GLYPH_CENTRE))
    val stroke = Stroke(width = u(GLYPH_STROKE), cap = StrokeCap.Round, join = StrokeJoin.Round)

    fun outline(primitive: Primitive, radius: Float, style: Stroke, color: Color) =
        drawPrimitive(primitive, center, u(radius), style, color)

    fun filled(primitive: Primitive, radius: Float, color: Color) =
        drawPrimitive(primitive, center, u(radius), null, color)

    if (mark.mark == Mark.DISGUISE && mark.disguisedAs != null) {
        outline(mark.disguisedAs, RADIUS, stroke, shell ?: ink)
        filled(mark.primitive, RADIUS * 0.635f, ink)
        return
    }

    if (mark.mark == Mark.NONE) {
        filled(mark.primitive, RADIUS, ink)
        return
    }

    val shellStroke = if (mark.mark == Mark.DASHED) {
        Stroke(width = u(GLYPH_STROKE), pathEffect = PathEffect.dashPathEffect(floatArrayOf(u(3.2f), u(2.6f))))
    } else {
        stroke
    }
    outline(mark.primitive, RADIUS, shellStroke, ink)

    // Второй контур — не метка внутри фигуры, а сама фигура ещё раз, поэтому он и не в [markInk].
    if (mark.mark == Mark.RING) outline(mark.primitive, 5f, stroke, ink)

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

        is MarkInk.Arc -> drawArc(
            color = ink,
            startAngle = piece.fromDegrees,
            sweepAngle = piece.sweepDegrees,
            useCenter = false,
            topLeft = Offset(u(piece.cx - piece.radius), u(piece.cy - piece.radius)),
            size = Size(u(piece.radius * 2f), u(piece.radius * 2f)),
            style = stroke,
        )
    }
}

/**
 * Один примитив, один радиус. **Ромб задаётся диагоналями, а не поворотом квадрата** (§5):
 * `M4 0 8 4 4 8 0 4Z` в рамке 8 × 8 — вписан ровно, как окружность рядом. Квадрат со стороной
 * в диаметр после поворота на 45° вылезает за свои границы на 41 % (это ровно √2 − 1) и делает
 * чёрных заметно крупнее красных — то есть врёт про важность там, где силуэт и есть сообщение.
 *
 * Отсюда же берёт свои три силуэта [FactionGlyph]: восьмидиповый значок фракции на плитке
 * и знак роли обязаны быть одной фигурой в двух размерах, а не двумя похожими.
 */
internal fun DrawScope.drawPrimitive(
    primitive: Primitive,
    center: Offset,
    radius: Float,
    style: Stroke?,
    color: Color,
) {
    when (primitive) {
        Primitive.CIRCLE ->
            if (style == null) drawCircle(color, radius, center) else drawCircle(color, radius, center, style = style)

        Primitive.DIAMOND -> {
            val path = Path().apply {
                moveTo(center.x, center.y - radius)
                lineTo(center.x + radius, center.y)
                lineTo(center.x, center.y + radius)
                lineTo(center.x - radius, center.y)
                close()
            }
            if (style == null) drawPath(path, color) else drawPath(path, color, style = style)
        }

        Primitive.TRIANGLE -> {
            // Треугольник опущен и сужен относительно вписанного: равносторонний в круге
            // выглядит крупнее круга и ромба, потому что глаз считает не площадь, а размах.
            val path = Path().apply {
                moveTo(center.x, center.y - radius * 0.942f)
                lineTo(center.x + radius * 0.99f, center.y + radius * 0.808f)
                lineTo(center.x - radius * 0.99f, center.y + radius * 0.808f)
                close()
            }
            if (style == null) drawPath(path, color) else drawPath(path, color, style = style)
        }
    }
}
