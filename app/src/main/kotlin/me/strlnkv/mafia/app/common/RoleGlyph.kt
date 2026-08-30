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

    /** Точка в центре — смотрит. Шериф, дон. */
    DOT,

    /** Три точки — видит больше: ясновидящий называет точную роль. */
    THREE_DOTS,

    /** Крест — лечит. */
    CROSS,

    /** Шеврон — закрывает собой. */
    CHEVRON,

    /** Дуга сверху — щит днём, у красных. */
    ARC,

    /** Второй контур — второй слой жизни. */
    RING,

    /** Черта: один выстрел у красных, щит днём у чёрных. */
    BAR,

    /** Две черты — два голоса. */
    TWO_BARS,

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
        Passive.DOUBLE_VOTE -> RoleMark(primitive, Mark.TWO_BARS)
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
 * Геометрия — из §07 макетов, в системе координат 24 × 24, отмасштабированной под размер.
 * Числа не округляются «по месту»: примитивы обязаны выглядеть одинаково весомо, а вес
 * фигуры на малом размере целиком держится на этих десятых.
 */
private fun DrawScope.drawRoleMark(mark: RoleMark, ink: Color, shell: Color?) {
    val unit = size.minDimension / 24f
    fun u(value: Float) = value * unit
    val center = Offset(u(12f), u(12f))
    val stroke = Stroke(width = u(1.5f), cap = StrokeCap.Round)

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
        Stroke(width = u(1.5f), pathEffect = PathEffect.dashPathEffect(floatArrayOf(u(3.2f), u(2.6f))))
    } else {
        stroke
    }
    outline(mark.primitive, RADIUS, shellStroke, ink)

    when (mark.mark) {
        Mark.NONE, Mark.DASHED, Mark.DISGUISE -> Unit

        Mark.DOT -> drawCircle(color = ink, radius = u(3.3f), center = center)

        Mark.THREE_DOTS -> for (x in listOf(7.4f, 12f, 16.6f)) {
            drawCircle(color = ink, radius = u(1.5f), center = Offset(u(x), center.y))
        }

        Mark.CROSS -> {
            drawLine(ink, Offset(u(12f), u(7f)), Offset(u(12f), u(17f)), stroke.width, StrokeCap.Round)
            drawLine(ink, Offset(u(7f), u(12f)), Offset(u(17f), u(12f)), stroke.width, StrokeCap.Round)
        }

        Mark.CHEVRON -> drawPath(
            path = Path().apply {
                moveTo(u(7.2f), u(10.4f))
                lineTo(u(12f), u(15.2f))
                lineTo(u(16.8f), u(10.4f))
            },
            color = ink,
            style = stroke,
        )

        Mark.ARC -> drawArc(
            color = ink,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(u(6.6f), u(8f)),
            size = Size(u(10.8f), u(10.8f)),
            style = stroke,
        )

        Mark.RING -> outline(mark.primitive, 5f, stroke, ink)

        // Черта у красных стоит вертикально, у чёрных — поперёк: вертикаль в ромбе упёрлась
        // бы в его вершины, а поперечная в круге спорила бы с дугой заступника.
        Mark.BAR -> if (mark.primitive == Primitive.DIAMOND) {
            drawLine(ink, Offset(u(6.5f), u(12f)), Offset(u(17.5f), u(12f)), stroke.width, StrokeCap.Round)
        } else {
            drawLine(ink, Offset(u(12f), u(6.5f)), Offset(u(12f), u(17.5f)), stroke.width, StrokeCap.Round)
        }

        Mark.TWO_BARS -> for (x in listOf(9.6f, 14.4f)) {
            drawLine(ink, Offset(u(x), u(7f)), Offset(u(x), u(17f)), stroke.width, StrokeCap.Round)
        }

        Mark.SLASH -> drawLine(
            ink,
            Offset(u(5.2f), u(18.8f)),
            Offset(u(18.8f), u(5.2f)),
            stroke.width,
            StrokeCap.Round,
        )
    }
}

/**
 * Один примитив, один радиус. Ромб рисуется путём, а не повёрнутым квадратом: квадрат со
 * стороной в диаметр после поворота на 45° вылезает за свои границы на 41 % и делает чёрных
 * заметно крупнее красных — то есть врёт про важность там, где силуэт и есть сообщение.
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

/** Половина диагонали примитива в системе 24 × 24 — из §07 макетов. */
private const val RADIUS = 10.4f
