package me.strlnkv.mafia.app.common

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.SeatNo

/**
 * Одна плитка места — данные, а не решение. Экран, который строит список `SeatTile`,
 * решает, кто мёртв, кто недоступен и что выбрано; сама плитка §6 только рисует.
 *
 * `faction`/`roleName` независимы: значок фракции рисуется, когда он передан, точная роль —
 * только под долгим нажатием, и то в пилюле рядом, никогда печатью на самой плитке
 * (§5: «На плитке места знака роли нет никогда» — плитка читается через плечо соседа).
 *
 * **Кому его передавать, решает экран, и «всем живым» — неверный ответ.** Плитка читается
 * через плечо соседа целиком, а не только словом: синий ромб выдаёт мафию не хуже названия
 * роли. Мастер ночи и голосование не передают фракцию вовсе; раздача — только тому месту,
 * которое ведущий отмечает прямо сейчас. Открытый стол живёт на доске, в разборе ночи
 * и на конце партии.
 */
data class SeatTile(
    val seatNo: SeatNo,
    val name: String,
    val faction: Faction? = null,
    val dead: Boolean = false,
    /**
     * Допустимая цель этого шага. **Недопустимая — не мёртвая:** это живой человек,
     * который через шаг снова станет доступен, и красится он `textDim`, а не `textInert`.
     */
    val eligible: Boolean = true,
    val selected: Boolean = false,
    /** Линейка снизу — место действует на этом шаге. Цвет её независим от `faction` этого места. */
    val actingColor: Color? = null,
    val roleName: String? = null,
    /**
     * Режим голосования (§6): счёт встаёт на место, освобождённое номером, имя под ним
     * во всю ширину. Ноль рисуется прочерком, а не «0», — тогда любая цифра означает,
     * что голоса есть, и ведущий ищет глазами свет.
     */
    val count: Int? = null,
    /** Третья строка под именем: кто голосует за это место, куда уже ушла эта рука, «×2» мэра. */
    val note: String? = null,
)

/**
 * Одна геометрия сетки, три режима экрана — §6. 3 колонки при N ≤ 9, 4 иначе.
 *
 * Размер плитки **вычисляется по ширине** ([SeatGridMetrics]), а не зашит: 72 × 80 — это
 * размер на 360 dp, а не размер вообще. Ряд занимает ровно свою ширину и центрируется:
 * на широком экране растягиваться нечему — плитка упирается в потолок 96, а сетка должна
 * доставаться пальцу, а не заполнять стол.
 *
 * Список `tiles` обязан покрывать все места стола, включая мёртвые и недопустимые —
 * фильтровать его нельзя (§10, ловушка «переверстка»): форма сетки замораживается
 * на рассадке, а не пересчитывается по тому, кто сейчас может быть целью.
 */
@Composable
fun SeatGrid(
    tiles: List<SeatTile>,
    onTap: (SeatNo) -> Unit,
    modifier: Modifier = Modifier,
) {
    val columns = SeatGridMetrics.columns(tiles.size)

    BoxWithConstraints(modifier = modifier) {
        // Плитка считается по **обоим** членам §7а: по ширине сетки и по её высоте. Второй
        // член — то, из-за чего лестница уплотнения не закрывала дефицит: дефицит растёт
        // вместе с шириной, а ужимали шапку. Ужимать надо плитку.
        val tileWidth = SeatGridMetrics.tileWidth(maxWidth, maxHeight, tiles.size)
        val tileHeight = SeatGridMetrics.tileHeight(tileWidth)

        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            horizontalArrangement = Arrangement.spacedBy(SeatGridMetrics.GAP),
            verticalArrangement = Arrangement.spacedBy(SeatGridMetrics.GAP),
            modifier = Modifier
                .width(SeatGridMetrics.rowWidth(tileWidth, columns))
                .align(Alignment.TopCenter),
        ) {
            items(tiles, key = { it.seatNo.value }) { tile ->
                SeatTileView(tile = tile, width = tileWidth, height = tileHeight, onTap = onTap)
            }
        }
    }
}

@Composable
private fun SeatTileView(tile: SeatTile, width: Dp, height: Dp, onTap: (SeatNo) -> Unit) {
    val colors = LocalMafiaColors.current
    val ink = seatTileInk(seatState(tile), colors)
    var revealing by remember(tile.seatNo) { mutableStateOf(false) }

    var tileModifier = Modifier
        .fillMaxWidth()
        .height(height)
        .background(ink.fill, TILE_SHAPE)
    ink.border?.let { tileModifier = tileModifier.border(1.dp, it, TILE_SHAPE) }
    if (ink.tappable) {
        tileModifier = tileModifier.pointerInput(tile.seatNo) {
            detectTapGestures(
                onPress = {
                    tryAwaitRelease()
                    revealing = false
                },
                onLongPress = { revealing = true },
                onTap = { onTap(tile.seatNo) },
            )
        }
    }

    Box(modifier = tileModifier) {
        if (tile.faction != null && ink.glyph) {
            FactionGlyph(
                faction = tile.faction,
                color = if (ink.fill == colors.text) colors.ground else factionColor(tile.faction),
                modifier = Modifier.padding(6.dp).align(Alignment.TopStart),
            )
        }

        // Номер стоит один на оба лица плитки: он не зависит от того, идёт ночь или день,
        // и рисовать его дважды значило бы завести два места, где он может разойтись.
        SeatNumberMark(
            tile = tile,
            ink = ink,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 5.dp, end = 7.dp),
        )

        if (tile.count != null) {
            VotingFace(tile = tile, ink = ink, width = width, colors = colors)
        } else {
            NightFace(tile = tile, ink = ink, width = width)
        }

        if (ink.diagonal) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawLine(
                    color = colors.textInert.copy(alpha = SeatGridMetrics.DEAD_DIAGONAL_ALPHA),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height),
                    strokeWidth = SeatGridMetrics.DEAD_DIAGONAL.toPx(),
                )
            }
        }

        if (tile.actingColor != null && !tile.dead) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(tile.actingColor),
            )
        }

        if (revealing && tile.roleName != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .background(colors.raised, RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(text = tile.roleName, style = MafiaType.micro, color = colors.text)
            }
        }
    }
}

/**
 * Ночь, раздача, доска: **имя по центру плитки**, счёта нет.
 *
 * Номер места здесь не рисуется вовсе — он стоит в углу, один на оба лица плитки
 * ([SeatNumberMark]), зеркально знаку фракции.
 */
@Composable
private fun NightFace(tile: SeatTile, ink: SeatTileInk, width: Dp) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            SeatNameLine(name = tile.name, color = ink.name, tileWidth = width, voting = false)
            if (tile.note != null) {
                Text(text = tile.note, style = MafiaType.micro, color = ink.name, maxLines = 1)
            }
        }
    }
}

/**
 * Голосование — **та же геометрия**: счёт встаёт на место, освобождённое номером, имя под ним
 * во всю ширину плитки. Номер остаётся мелким в углу, как и ночью (§6).
 *
 * Прежнее лицо ставило номер 20 sp и счёт 22 sp одной строкой сверху, и на 320 dp эта строка
 * просила 50.4 dp при внутренних 50: плитка голосования не помещалась уже при масштабе 1.0,
 * а обрезка была молчаливой. Счёт, стоящий один, шире 33 dp не бывает и на самом узком
 * телефоне.
 */
@Composable
private fun VotingFace(tile: SeatTile, ink: SeatTileInk, width: Dp, colors: MafiaColors) {
    val count = tile.count ?: 0
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                // Прочерк, а не «0»: ноль голосов — это отсутствие, и оно не должно
                // выглядеть как число, которое можно спутать с восьмёркой в темноте.
                text = if (count > 0) count.toString() else "—",
                style = SeatTileType.count,
                color = when {
                    ink.fill == colors.text -> colors.ground
                    count > 0 -> ink.name
                    // Прочерк сообщает — значит не ниже `textDim` (§2).
                    else -> colors.textDim
                },
            )
            SeatNameLine(name = tile.name, color = ink.name, tileWidth = width, voting = true)
            if (tile.note != null) {
                Text(text = tile.note, style = MafiaType.micro, color = ink.name, maxLines = 1)
            }
        }
    }
}

/**
 * Номер места — **мелкая служебная метка в верхнем правом углу, зеркально знаку фракции**
 * (§6). Два маркера по краям, содержание посередине.
 *
 * Из речи номер не уходит — разбор ночи и лента фаз называют места, — но перестаёт быть
 * первым, что видит глаз: сетка сообщает его позицией, потому что порядок построчный
 * и он же порядок рассадки.
 */
@Composable
private fun SeatNumberMark(tile: SeatTile, ink: SeatTileInk, modifier: Modifier = Modifier) {
    Text(
        text = tile.seatNo.value.toString(),
        style = SeatTileType.number,
        color = ink.number,
        modifier = modifier,
    )
}

/**
 * Три кегля плитки — §6. Стоят здесь, а не в шкале §3: шкала описывает ступени языка
 * и цифр, а это **роли внутри одного компонента**, и берутся они от ступеней шкалы,
 * а не рядом с ними.
 */
object SeatTileType {

    /**
     * Имя: 15 sp / 600. Ступень `note` в emphasized-начертании — тот же способ, каким M3E
     * получает вторую половину своей шкалы (§3), а не одиннадцатая ступень.
     *
     * Было 13 sp / 500 подписью под цифрой. Иерархия стояла наизнанку: цифра дублировала
     * позицию в сетке, имя не дублировало ничего.
     */
    val name: TextStyle = MafiaType.note.copy(fontWeight = FontWeight.SemiBold, lineHeight = 19.sp)

    /** Номер места в углу: 13 sp моноширинного — кегль `label`, гарнитура `count`. */
    val number: TextStyle = MafiaType.count.copy(fontSize = 13.sp, lineHeight = 14.sp)

    /**
     * Счёт голосов: 26 sp вместо 22. Счёт встаёт на место номера **по значимости**,
     * а не только по координате, — иначе перестановка была бы перестановкой,
     * а не сменой иерархии.
     */
    val count: TextStyle = MafiaType.count.copy(fontSize = 26.sp, lineHeight = 26.sp)
}

/**
 * Имя целиком или никак ([SeatNameRule]). Ширина имени меряется, а не угадывается по числу
 * букв: «Шшш» и «Ilil» — три и четыре знака, и разница между ними больше, чем между «Ира»
 * и «Кирилл».
 */
@Composable
private fun SeatNameLine(name: String, color: Color, tileWidth: Dp, voting: Boolean) {
    if (name.isBlank()) return

    val style = SeatTileType.name
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val measured = remember(name, style, density) {
        with(density) { measurer.measure(name, style, maxLines = 1).size.width.toDp() }
    }

    when (SeatNameRule.fit(measured, tileWidth, voting)) {
        SeatNameFit.HIDDEN -> Unit
        SeatNameFit.WHOLE -> Text(text = name, style = style, color = color, maxLines = 1)
        SeatNameFit.MARQUEE -> Marquee(
            name = name,
            style = style,
            color = color,
            travel = SeatNameRule.travel(measured, tileWidth),
        )
    }
}

/**
 * Маятник: 7 с в одну сторону, разворот, ещё 7 обратно. **Единственная петлевая анимация
 * приложения**, и живёт она только на голосовании — дневной фазе. Ночью движущийся источник
 * света в тёмной комнате не окупается ничем.
 *
 * Разворот, а не прокрутка по кругу: у бегущей строки имя разрывается на склейке, и на долю
 * секунды за столом видно «драАлексан».
 */
@Composable
private fun Marquee(name: String, style: TextStyle, color: Color, travel: Dp) {
    val travelPx = with(LocalDensity.current) { travel.toPx() }
    val shift by rememberInfiniteTransition(label = "seat-name").animateFloat(
        initialValue = 0f,
        targetValue = travelPx,
        animationSpec = infiniteRepeatable(
            animation = tween(SeatNameRule.SWEEP_MS, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "sweep",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SeatNameRule.EDGE)
            .clipToBounds()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                // Растушёвка обоих краёв: имя уходит в темноту, а не обрывается о границу.
                // `DstIn` по альфе градиента — маска, а не подмешанный цвет: подмешанный
                // светился бы на инвертированной плитке.
                val feather = (SeatNameRule.FEATHER.toPx() / size.width).coerceIn(0f, 0.5f)
                drawRect(
                    brush = Brush.horizontalGradient(
                        0f to Color.Transparent,
                        feather to Color.Black,
                        1f - feather to Color.Black,
                        1f to Color.Transparent,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            },
    ) {
        Text(
            text = name,
            style = style,
            color = color,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            modifier = Modifier.graphicsLayer { translationX = -shift },
        )
    }
}

/**
 * Круг / ромб / треугольник — красные / чёрные / нейтралы, различимы на малом размере даже
 * без цвета (§5). Тот же силуэт, что у знака роли, и рисуется он тем же кодом: две почти
 * одинаковые фигуры хуже одной, потому что расходятся они молча и по одной правке за раз.
 *
 * [glyphSize] — **рамка, а не мера** (§07). Прежний код рисовал фигуру в габарит рамки,
 * и это ровно та ошибка, из-за которой ромб был вдвое тусклее круга: одинаковый габарит
 * даёт разную площадь. Внутри рамки каждый примитив стоит своей долей, и все трое излучают
 * поровну. Красная точка от этого теряет 5 % диаметра — незаметно глазу; синий ромб
 * прибавляет половину площади.
 */
@Composable
fun FactionGlyph(
    faction: Faction,
    modifier: Modifier = Modifier,
    color: Color = factionColor(faction),
    glyphSize: Dp = FACTION_GLYPH_FRAME,
) {
    Canvas(modifier = modifier.size(glyphSize)) {
        drawPrimitive(
            primitive = primitiveOf(faction),
            center = Offset(size.width / 2f, size.height / 2f),
            frame = size.minDimension,
            style = null,
            color = color,
        )
    }
}

/** Рамка значка фракции: 10 dp по §07 макетов, круг внутри неё — 7.56. */
val FACTION_GLYPH_FRAME = 10.dp

fun factionColor(faction: Faction, colors: MafiaColors): Color = when (faction) {
    Faction.RED -> colors.factionRed
    Faction.BLACK -> colors.factionBlack
    Faction.NEUTRAL -> colors.factionNeutral
}

/**
 * Та же таблица для вызова из композиции. Перегрузка, а не единственная `@Composable`-версия:
 * цвет фракции считают и вне композиции — там, где из состояния партии собирается список
 * плиток, — и `@Composable` заставила бы пометить этой аннотацией чистое преобразование данных.
 */
@Composable
@ReadOnlyComposable
fun factionColor(faction: Faction): Color = factionColor(faction, LocalMafiaColors.current)

/** Радиус 16 из shape scale. Плитка **не морфит** при нажатии: §4 требует нулевого отклика. */
private val TILE_SHAPE = RoundedCornerShape(16.dp)
