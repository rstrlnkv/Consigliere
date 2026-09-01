package me.strlnkv.mafia.app.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.theme.LocalMafiaColors

/**
 * Спина с точками — вертикальная нитка, вдоль которой стоят шаги.
 *
 * Один и тот же приём на двух экранах, и второй объясняет первый: на доске ночи она
 * показывает порядок разрешения внутри ночи, в карточке партии — порядок фаз всей партии.
 * Ведущий, увидевший её в архиве, узнаёт конвейер, по которому сводилась ночь.
 *
 * [filled] — **в этом шаге что-то есть**, и что именно, знает зовущий: в карточке партии
 * это выбывшие со стола, на доске ночи — заявки стадии. Общее у них то, ради чего точка
 * и заведена: пустая значит «шаг настоящий, и в нём пусто», а не «данных нет». Разница
 * между этими двумя и есть содержание спины, поэтому пустой шаг с неё не снимают —
 * он подписывает свою пустоту словами.
 */
@Composable
fun SpineItem(
    filled: Boolean,
    first: Boolean,
    last: Boolean,
    modifier: Modifier = Modifier,
    /**
     * Воздух под звеном. Отделяет его от следующего — и потому под **последним** звеном,
     * за которым ничего нет, зовущий передаёт ноль: иначе хвост звена складывается с полем
     * экрана в пустоту, которую видно, а объяснить нечем. Умолчание оставлено тем, у кого
     * за спиной идут другие блоки: карточке партии.
     */
    bottom: Dp = SPINE_TAIL,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalMafiaColors.current
    Row(modifier = modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Canvas(modifier = Modifier.width(SPINE_WIDTH).fillMaxHeight()) {
            val x = SPINE_WIDTH.toPx() / 2
            val y = DOT_CENTER.toPx()
            val radius = DOT_RADIUS.toPx()

            // Нитка не выходит за первый и последний шаг: спина — это партия, и торчащий
            // за её край хвост обещал бы фазу, которой нет.
            if (!first) drawLine(colors.hairline, Offset(x, 0f), Offset(x, y - radius), strokeWidth = LINE.toPx())
            if (!last) drawLine(colors.hairline, Offset(x, y + radius), Offset(x, size.height), strokeWidth = LINE.toPx())

            if (filled) {
                drawCircle(colors.textDim, radius = radius, center = Offset(x, y))
            } else {
                drawCircle(colors.border, radius = radius, center = Offset(x, y), style = Stroke(width = LINE.toPx()))
            }
        }

        Column(modifier = Modifier.weight(1f).padding(start = 12.dp, bottom = bottom), content = content)
    }
}

/** Воздух между звеньями спины. */
private val SPINE_TAIL = 20.dp

/** Точка стоит на высоте первой строки заголовка, а не по центру шага: шаги разной высоты. */
private val DOT_CENTER = 9.dp
private val DOT_RADIUS = 4.dp
private val SPINE_WIDTH = 20.dp
private val LINE = 1.5.dp
