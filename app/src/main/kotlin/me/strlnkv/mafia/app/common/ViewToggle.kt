package me.strlnkv.mafia.app.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.theme.LocalMafiaColors

/** Вид, в котором показывают места: списком или столом. */
enum class SeatView { LIST, TABLE }

/** Подпись вида для экранного диктора. Называет **вид**, а не действие над ним. */
fun viewLabel(view: SeatView): String = when (view) {
    SeatView.LIST -> "Список"
    SeatView.TABLE -> "Стол"
}

/**
 * Переключатель вида — знаки без слов.
 *
 * Слова «Список» и «Стол» занимали строку, которая на рассадке нужнее счётчику мест,
 * а на итоге партии — заголовку победителя. Знаки заучивать не приходится: их два,
 * они соседи, и один из них всегда выбран — то есть значение второго читается
 * из первого.
 *
 * Цель касания каждого сегмента — 48 dp (§4), рисунок 16. Выбранный сегмент залит
 * костью: это тот же способ показать состояние, что у выбранной плитки места.
 *
 * **Тоггл не растягивается по ширине.** Он `Row` в контейнере по содержимому, и на
 * экране стоит в шапке — там, где стоит и всё остальное управление видом.
 */
@Composable
fun ViewToggle(
    current: SeatView,
    onSelect: (SeatView) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMafiaColors.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(TOGGLE_RADIUS))
            .border(1.dp, colors.hairline, RoundedCornerShape(TOGGLE_RADIUS))
            .padding(2.dp),
    ) {
        SeatView.entries.forEach { view ->
            val selected = view == current
            val label = viewLabel(view)
            Box(
                modifier = Modifier
                    .size(TOGGLE_SLOT)
                    .clip(RoundedCornerShape(TOGGLE_SEGMENT_RADIUS))
                    .then(if (selected) Modifier.background(colors.text) else Modifier)
                    .clickable(onClick = { onSelect(view) }, role = Role.Button, onClickLabel = label)
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                ControlGlyph(
                    mark = if (view == SeatView.LIST) ControlMark.LIST else ControlMark.TABLE,
                    color = if (selected) colors.ground else colors.textDim,
                    size = MENU_GLYPH_MIN,
                )
            }
        }
    }
}

/** Скругление обоймы: половина роста вместе с полями. */
private val TOGGLE_RADIUS = 26.dp

/** Цель касания сегмента — 48 dp, как у любой цели касания (§4). */
private val TOGGLE_SLOT = 48.dp

/** Скругление выбранного сегмента: на два меньше обоймы, иначе заливка касается контура. */
private val TOGGLE_SEGMENT_RADIUS = 24.dp
