package me.strlnkv.mafia.app.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.theme.LocalMafiaColors

/** Вид, в котором показывают места: списком или столом. */
enum class SeatView { LIST, TABLE }

/**
 * Подпись вида для экранного диктора. Называет **вид**, а не действие над ним.
 *
 * **Task 19, Stage 3.** [listLabel]/[tableLabel] are `R.string.common_view_list`/
 * `R.string.common_view_table` — this file has no `Context`, so [ViewToggle], its one caller,
 * resolves them and hands them in; both the setup screens and `over/GameOverScreen.kt` call
 * [ViewToggle] itself and never this function directly.
 */
fun viewLabel(view: SeatView, listLabel: String, tableLabel: String): String = when (view) {
    SeatView.LIST -> listLabel
    SeatView.TABLE -> tableLabel
}

/**
 * Переключатель вида — знаки без слов.
 *
 * Слова «Список» и «Стол» занимали строку, которая на рассадке нужнее счётчику мест,
 * а на итоге партии — заголовку победителя. Знаки заучивать не приходится: их два,
 * они соседи, и один из них всегда выбран — то есть значение второго читается
 * из первого.
 *
 * Цель касания каждого сегмента — 48 dp ([[buttons-and-shapes#The touch target is reserved outside the outline]]), рисунок 16. Выбранный сегмент залит
 * костью: это тот же способ показать состояние, что у выбранной плитки места.
 *
 * **Тоггл не растягивается по ширине.** Он `Row` в контейнере по содержимому, и на
 * экране стоит в шапке — там, где стоит и всё остальное управление видом.
 *
 * **Заливка стоит под выбранным сегментом.** Какой сегмент сейчас его, ведущий читает
 * по заливке, а не по оттенку знака: оттенок в темноте различают хуже.
 */
@Composable
fun ViewToggle(
    current: SeatView,
    onSelect: (SeatView) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMafiaColors.current
    val listLabel = stringResource(R.string.common_view_list)
    val tableLabel = stringResource(R.string.common_view_table)
    // Доля пути, а не пиксели: ширина сегмента известна раскладке, и держать её вторым
    // числом значило бы мерить дважды.
    val slide = SeatView.entries.indexOf(current).toFloat()

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(TOGGLE_RADIUS))
            .border(1.dp, colors.hairline, RoundedCornerShape(TOGGLE_RADIUS))
            .padding(2.dp),
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset(x = (slide * TOGGLE_SLOT.toPx()).roundToInt(), y = 0) }
                .size(TOGGLE_SLOT)
                .clip(RoundedCornerShape(TOGGLE_SEGMENT_RADIUS))
                .background(colors.text),
        )

        Row {
            SeatView.entries.forEach { view ->
                val label = viewLabel(view, listLabel, tableLabel)
                // Цвет знака идёт за заливкой: под ней он тёмный, вне её — приглушённый.
                val ink = if (view == current) colors.ground else colors.textDim
                Box(
                    modifier = Modifier
                        .size(TOGGLE_SLOT)
                        .clip(RoundedCornerShape(TOGGLE_SEGMENT_RADIUS))
                        .clickable(onClick = { onSelect(view) }, role = Role.Button, onClickLabel = label)
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    ControlGlyph(
                        mark = if (view == SeatView.LIST) ControlMark.LIST else ControlMark.TABLE,
                        color = ink,
                        size = MENU_GLYPH_MIN,
                    )
                }
            }
        }
    }
}

/** Скругление обоймы: половина роста вместе с полями. */
private val TOGGLE_RADIUS = 26.dp

/** Цель касания сегмента — 48 dp, как у любой цели касания ([[buttons-and-shapes#The touch target is reserved outside the outline]]). */
private val TOGGLE_SLOT = 48.dp

/** Скругление выбранного сегмента: на два меньше обоймы, иначе заливка касается контура. */
private val TOGGLE_SEGMENT_RADIUS = 24.dp
