package me.strlnkv.mafia.app.common

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import me.strlnkv.mafia.app.theme.LocalReduceMotion

/**
 * **Имя целиком или началом наружу — но не исчезает** (§6). Одно место на всё приложение,
 * где это правило исполняется.
 *
 * Правило одно, а окон два, и они не равны: у плитки места это `плитка − 12`
 * ([SeatNameRule.room]), у подписи под фишкой на схеме стола — вся колонка имени, 52 dp,
 * потому что шире неё ячейки начнут наезжать друг на друга. Поэтому окно приходит числом,
 * а не выводится из плитки: вывести его из плитки значило бы завести схеме стола вторую,
 * поддельную «плитку» ради того, чтобы вычитание сошлось.
 *
 * До этого имя под фишкой просто **пропадало**, если не влезало в 52 dp, — и довод
 * «обрезок читается хуже пустого места» верен ровно наполовину: пустое место не врёт
 * про длину, но и не говорит ничего в тот момент, когда ведущий зовёт по имени.
 * Маятник закрывает обе стороны: имя показано целиком, за два прохода, и ни одна буква
 * не выдумана.
 *
 * @param window ширина окна, в котором имя живёт. Маятник едет ровно на то, что в него
 *   не влезло, и мерят обе величины **одним** этим числом.
 */
@Composable
fun ScrollingName(
    name: String,
    style: TextStyle,
    color: Color,
    window: Dp,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val measured = remember(name, style, density) {
        with(density) { measurer.measure(name, style, maxLines = 1).size.width.toDp() }
    }

    when (SeatNameRule.fitInWindow(name, measured, window)) {
        SeatNameFit.HIDDEN -> Unit
        SeatNameFit.WHOLE -> Text(text = name, style = style, color = color, maxLines = 1, modifier = modifier)
        SeatNameFit.MARQUEE -> Marquee(
            name = name,
            style = style,
            color = color,
            travel = SeatNameRule.travelInWindow(measured, window),
            modifier = modifier.width(window),
        )
    }
}

/**
 * Маятник: 7 с в одну сторону, разворот, ещё 7 обратно. **Единственная петлевая анимация
 * приложения**, и живёт она на всех экранах — ночных в том числе (§9, [SeatNameRule.fit]).
 *
 * Разворот, а не прокрутка по кругу: у бегущей строки имя разрывается на склейке, и на долю
 * секунды за столом видно «драАлексан».
 *
 * **При выключенных системных анимациях петля не заводится вовсе** (§9): имя стоит началом
 * наружу, в том же окне и с той же растушёвкой обоих краёв. Это не «имя пропало» и не
 * молчаливая обрезка — растушёванный правый край и означает «слово длиннее окна», ровно так же,
 * как растушёванный низ сетки означает «ряды есть ниже». Ноль тут именно нулевой сдвиг,
 * а не мгновенный перелёт в конец: начало имени различают в темноте, конец — нет.
 *
 * Флаг читается напрямую, а не через `motionSpec`: та дверь отдаёт `FiniteAnimationSpec`,
 * а петля бесконечна по построению, и подсунуть ей пружину нечем. Проверяется это
 * реестром `ReduceMotionTest` — тем же, что стережёт два других места вне композиции.
 */
@Composable
private fun Marquee(
    name: String,
    style: TextStyle,
    color: Color,
    travel: Dp,
    modifier: Modifier = Modifier,
) {
    val travelPx = with(LocalDensity.current) { travel.toPx() }
    val shift = if (LocalReduceMotion.current) 0f else sweep(travelPx)

    Box(
        modifier = modifier
            .fillMaxWidth()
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
            modifier = Modifier
                // **Строка выкладывается во всю свою длину и стоит началом наружу.**
                //
                // Два условия, и оба пришлось назвать вслух. Без первого `Text` меряется
                // потолком родителя, то есть окном: буквы за окном не выкладываются вовсе,
                // и сдвиг увозит из окна короткую строку вместо того, чтобы провести мимо
                // глаза длинную. Без второго строка длиннее окна встаёт в него **серединой**:
                // на телефоне владельца место 1 весь вечер показывало «ndrina-Valen» —
                // ни начала, ни конца, и покой оказался в самом бесполезном месте хода.
                //
                // `wrapContentWidth(unbounded = true)` делает ровно это и называет обе вещи
                // одним выражением: мерить без потолка, ставить от начала. `requiredWidth`
                // отвечал только за первое, а выравнивание оставлял родителю — и родитель
                // ставил строку по центру.
                .wrapContentWidth(align = Alignment.Start, unbounded = true)
                .graphicsLayer { translationX = -shift },
        )
    }
}

/**
 * Сам ход маятника, отдельной функцией. Отдельной затем, что зовут её **только когда
 * движение разрешено**: петля, заведённая и придержанная нулевой длительностью, всё равно
 * тикала бы каждый кадр на каждой длинной плитке стола.
 */
@Composable
private fun sweep(travelPx: Float): Float {
    val shift by rememberInfiniteTransition(label = "seat-name").animateFloat(
        initialValue = 0f,
        targetValue = travelPx,
        animationSpec = infiniteRepeatable(
            animation = tween(SeatNameRule.SWEEP_MS, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "sweep",
    )
    return shift
}
