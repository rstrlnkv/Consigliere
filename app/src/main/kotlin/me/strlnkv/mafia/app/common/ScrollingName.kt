package me.strlnkv.mafia.app.common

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

/**
 * **Имя целиком или началом наружу — но не исчезает** (`ARCHITECTURE.md § A seat's name is drawn whole or start-first, and never vanishes`). Одно место на всё приложение,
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
 * Растушёванный край закрывает обе стороны: начало имени показано, а растушёвка справа
 * и означает «слово длиннее окна» — ровно так же, как растушёванный низ сетки означает
 * «ряды есть ниже».
 *
 * @param window ширина окна, в котором имя живёт.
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
        SeatNameFit.CLIPPED -> FadedName(
            name = name,
            style = style,
            color = color,
            modifier = modifier.width(window),
        )
    }
}

/**
 * Имя длиннее окна: стоит **началом наружу**, оба края растушёваны.
 *
 * Обрезки о границу тут нет: растушёвка справа и есть знак «слово длиннее окна».
 * Начало имени различают за столом в темноте, конец — нет, поэтому наружу выведено оно.
 */
@Composable
private fun FadedName(
    name: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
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
                .wrapContentWidth(align = Alignment.Start, unbounded = true),
        )
    }
}
