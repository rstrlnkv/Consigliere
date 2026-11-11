package me.strlnkv.mafia.app.common

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.strlnkv.mafia.app.theme.MafiaType

/**
 * Две шкалы игрового экрана — [[the-game-screens-on-any-phone#Type and slots shrink together below one measured height]].
 *
 * Кегли, выбранные для 800 dp высоты, на 640 крупны не по замыслу, а по инерции: они
 * съедают ту самую высоту, которой не хватает сетке. Ниже **640 dp доступной высоты**
 * включается компактная шкала, и вместе с кеглями сжимаются слоты, которые по ним посчитаны.
 *
 * | | Обычная | Компактная |
 * |---|---:|---:|
 * | Реплика | 34 / слот 76 | 28 / слот 64 |
 * | Подпись действия | 13 / слот 18 | 12 / слот 16 |
 * | Вопрос | 20 / слот 26 | 17 / слот 22 |
 * | Имя на плитке | 15 | 13 |
 * | Номер места | 13 | 11 |
 *
 * **Переключается по измеренной высоте, а не по модели устройства** — по той же величине,
 * которой считается всё остальное: режим навигации меняет доступное на 24 dp,
 * и модель устройства про это не знает. Системный масштаб шрифта применяется поверх шкалы,
 * а не вместо неё.
 *
 * Ступеней ровно две. Плавная шкала выглядела бы аккуратнее и была бы хуже: один и тот же
 * стол на одном и том же телефоне обязан выглядеть одинаково от партии к партии, а плавная
 * шкала делает кегль функцией высоты клавиатуры, полосы навигации и всего остального,
 * что двигает доступное на пару dp.
 */
enum class GameTypeScale {
    FULL,
    COMPACT,
    ;

    /** Реплика мастера: 34 → 28, ряд 38 → 32. */
    val cue: TextStyle
        get() = when (this) {
            FULL -> MafiaType.cue
            COMPACT -> MafiaType.cue.copy(fontSize = 28.sp, lineHeight = 32.sp)
        }

    /**
     * Подпись действия: 13 → 12.
     *
     * **13, а не 18.** Рабочая бумага [[2026-08-30-visual-system]] пишет в этой строке «18 / слот 18», и восемнадцать там —
     * слот, а не кегль: подпись набрана ступенью `label`, и ею же была набрана всегда.
     */
    val label: TextStyle
        get() = when (this) {
            FULL -> MafiaType.label
            COMPACT -> MafiaType.label.copy(fontSize = 12.sp, lineHeight = 16.sp)
        }

    /** Вопрос — и ответ проверки в той же строке: 20 → 17, слот 26 → 22. */
    val question: TextStyle
        get() = when (this) {
            FULL -> MafiaType.question
            COMPACT -> MafiaType.question.copy(fontSize = 17.sp, lineHeight = 22.sp)
        }

    companion object {

        /**
         * Порог. Стоит числом ровно потому, что он **сравнивается с замером**: меряется
         * доступная высота, а не кегль и не диагональ.
         */
        val THRESHOLD = 640.dp

        /** [available] — высота за вычетом системных инсетов, та же, которой живёт [[the-game-screens-on-any-phone#Type and slots shrink together below one measured height]]. */
        fun forAvailableHeight(available: Dp): GameTypeScale =
            if (available < THRESHOLD) COMPACT else FULL
    }
}

/**
 * Шкала текущего игрового экрана.
 *
 * `CompositionLocal`, а не параметр: плитку рисует `SeatGrid`, и он стоит на трёх экранах
 * под тремя разными раскладками. Протаскивать шкалу параметром через каждый из них значило
 * бы завести три места, где её можно забыть, — а забытая шкала видна не как ошибка,
 * а как «шрифт почему-то крупный».
 */
val LocalGameTypeScale = staticCompositionLocalOf { GameTypeScale.FULL }
