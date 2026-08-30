package me.strlnkv.mafia.app.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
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
 * решает, что дырка, что выбрано и что действует; сама плитка спеки §4 только рисует.
 *
 * `faction`/`roleName` независимы: значок фракции виден всегда (кроме дыры), точная роль —
 * только под долгим нажатием, и то в пилюле рядом, никогда печатью на самой плитке (§4:
 * «Название роли на плитке не печатается никогда»).
 */
data class SeatTile(
    val seatNo: SeatNo,
    val name: String,
    val faction: Faction? = null,
    val dead: Boolean = false,
    /** Недопустимая на этом шаге цель — не мертва, но тоже дыра (без диагонали, в отличие от мёртвой). */
    val eligible: Boolean = true,
    val selected: Boolean = false,
    /** Линейка снизу — место действует на этом шаге. Цвет её независим от `faction` этого места. */
    val actingColor: Color? = null,
    val roleName: String? = null,
    /**
     * Режим голосования (§4): счёт занимает правую половину плитки, цифра места ужимается
     * влево. Ноль рисуется прочерком, а не «0», — тогда любая светящаяся цифра означает,
     * что голоса есть, и ведущий ищет глазами свет.
     */
    val count: Int? = null,
    /** Третья строка под именем: кто голосует за это место, куда уже ушла эта рука, «×2» мэра. */
    val note: String? = null,
)

/**
 * Одна геометрия сетки, три режима экрана — спека §4. 3 колонки при N ≤ 9, 4 иначе.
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
    val columns = if (tiles.size <= 9) 3 else 4
    val tileHeight = if (tiles.size <= 9) 96.dp else 80.dp

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier,
    ) {
        items(tiles, key = { it.seatNo.value }) { tile ->
            SeatTileView(tile = tile, height = tileHeight, onTap = onTap)
        }
    }
}

@Composable
private fun SeatTileView(tile: SeatTile, height: Dp, onTap: (SeatNo) -> Unit) {
    val colors = LocalMafiaColors.current
    val hole = tile.dead || !tile.eligible
    var revealing by remember(tile.seatNo) { mutableStateOf(false) }

    val background = if (tile.selected) colors.text else Color.Transparent
    val numberColor = when {
        tile.selected -> colors.ground
        hole -> colors.textInert
        else -> colors.text
    }
    val nameColor = when {
        tile.selected -> colors.ground
        hole -> colors.textInert
        else -> colors.textDim
    }

    var tileModifier = Modifier
        .fillMaxWidth()
        .height(height)
        .background(background, RoundedCornerShape(8.dp))
    if (!hole && !tile.selected) {
        tileModifier = tileModifier.border(1.dp, colors.border, RoundedCornerShape(8.dp))
    }
    if (!hole) {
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
        if (tile.faction != null && !hole) {
            FactionGlyph(
                faction = tile.faction,
                color = if (tile.selected) colors.ground else factionColor(tile.faction),
                modifier = Modifier.padding(6.dp).align(Alignment.TopStart),
            )
        }

        if (tile.count != null) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tile.seatNo.value.toString(),
                        // §4, режим голосования: 20 sp вместо 28 — счёту нужна правая половина.
                        style = MafiaType.seatNumber.copy(fontSize = 20.sp, lineHeight = 22.sp),
                        color = numberColor,
                    )
                    if (tile.name.isNotBlank()) {
                        Text(text = tile.name, style = MafiaType.label, color = nameColor, maxLines = 1)
                    }
                    if (tile.note != null) {
                        Text(text = tile.note, style = MafiaType.micro, color = nameColor, maxLines = 1)
                    }
                }
                Text(
                    text = if (tile.count > 0) tile.count.toString() else "—",
                    style = MafiaType.count,
                    color = when {
                        tile.selected -> colors.ground
                        tile.count > 0 -> colors.text
                        else -> colors.textInert
                    },
                )
            }
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = tile.seatNo.value.toString(), style = MafiaType.seatNumber, color = numberColor)
                    if (tile.name.isNotBlank()) {
                        Text(text = tile.name, style = MafiaType.label, color = nameColor, maxLines = 1)
                    }
                    if (tile.note != null) {
                        Text(text = tile.note, style = MafiaType.micro, color = nameColor, maxLines = 1)
                    }
                }
            }
        }

        if (tile.dead) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawLine(
                    color = colors.textInert.copy(alpha = 0.4f),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height),
                    strokeWidth = 1.dp.toPx(),
                )
            }
        }

        if (tile.actingColor != null && !hole) {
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

/** Круг / ромб / треугольник — красные / чёрные / нейтралы, различимы на 8 dp даже без цвета (§2). */
@Composable
fun FactionGlyph(faction: Faction, modifier: Modifier = Modifier, color: Color = factionColor(faction)) {
    Canvas(modifier = modifier.height(8.dp).width(8.dp)) {
        when (faction) {
            Faction.RED -> drawCircle(color = color, radius = size.minDimension / 2)
            Faction.BLACK -> rotate(degrees = 45f) {
                drawRoundRect(color = color, size = size)
            }
            Faction.NEUTRAL -> {
                val path = Path().apply {
                    moveTo(size.width / 2, 0f)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(path, color = color)
            }
        }
    }
}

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
