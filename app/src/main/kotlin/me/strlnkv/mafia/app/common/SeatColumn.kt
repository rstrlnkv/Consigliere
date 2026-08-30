package me.strlnkv.mafia.app.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.theme.MafiaType

/**
 * Столбец номера места — тот, вдоль которого стоят строки доски, разбора и раскрытия ролей.
 *
 * **Ширина считается по содержимому, а не назначается числом.** Число всегда верно ровно
 * на одной ширине и одном системном масштабе: макет разбора задавал столбцу 22 dp под
 * моноширинный 17 sp, и «10» там занимает 20.4 — запас 1.6 dp, то есть столбец ломался бы
 * на масштабе 1.078, первым же шагом системной настройки. В самом приложении номер набран
 * `seatNumber` 28 sp, и там двузначное место просит 33.6 dp: назначенное макетом число
 * не помещало бы номер **уже при масштабе 1.0**.
 *
 * Столбец при этом обязан быть столбцом: у строк доски он один на весь список, иначе
 * колонка имён переезжает между местами 9 и 10, и список перестаёт читаться сверху вниз.
 * Поэтому ширина спрашивается один раз по самому широкому номеру стола, а не берётся
 * у каждой строки своя.
 */
object SeatColumn {

    /**
     * Пол ширины. 32 dp — единственное число, которое в приложении под номером стояло
     * (список рассадки), и оно остаётся полом, а не ответом: при 28 sp номер из двух знаков
     * просит 33.6, то есть пол перекрывается замером сразу. Пол нужен там, где номер
     * однозначный: столбец в 16.8 dp перестал бы читаться как столбец.
     */
    val DRAWN = 32.dp

    /** От номера до того, что стоит справа. */
    val GAP = 12.dp

    /** Ширина столбца: не меньше нарисованной и не меньше померенного самого широкого номера. */
    fun width(widest: Dp): Dp = maxOf(DRAWN, widest)

    /**
     * Самый широкий номер стола. Цифры IBM Plex Mono табличные — все одной ширины, — поэтому
     * шире тот номер, в котором знаков больше, и мерить достаточно один.
     *
     * Пустой стол даёт `«8»`: столбец существует и на пустом списке, и ширина у него должна
     * быть от знака, а не от нуля.
     */
    fun widest(seats: List<Int>): String = (seats.maxOrNull() ?: 8).toString()
}

/**
 * Ширина столбца номера для этого стола при текущем системном масштабе.
 *
 * Меряется `TextMeasurer` — тем же движком, которым номер потом и рисуется. Пересчёт
 * «кегль × масштаб × доля em» повторил бы здесь и метрики шрифта, и кривую системного
 * масштаба, которую Android вправе поменять в следующей версии, — и разошёлся бы с ними
 * молча (та же причина, что у `measuredRowsHeight`).
 */
@Composable
fun rememberSeatColumn(seats: List<Int>, style: TextStyle = MafiaType.seatNumber): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val widest = SeatColumn.widest(seats)
    return remember(measurer, density, widest, style) {
        SeatColumn.width(measuredTextWidth(measurer, density, style, widest))
    }
}
