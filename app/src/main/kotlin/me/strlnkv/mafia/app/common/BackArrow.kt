package me.strlnkv.mafia.app.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType

/**
 * Возврат в шапке справочного экрана — **одна форма на все семь**.
 *
 * До этого возврат существовал на четырёх экранах из десяти и в трёх видах: словом «Назад»
 * контурной кнопкой в правом верхнем углу («О приложении», доска), словом без контура
 * («Править» рядом с ним — вообще другое действие) и никак. Шесть справочных экранов
 * выходили только системным жестом.
 *
 * **Стрелка, а не слово.** Слово «Назад» занимает 62 dp и спорит по ширине с заголовком;
 * стрелка занимает свой слот 48 и читается без чтения. Для TalkBack она называется словом —
 * подпись обязательна, как у всех рисунков-кнопок ([RowSignButton], круг настроек).
 *
 * **Своей строкой над заголовком, а не рядом с ним.** Так же устроена большая шапка
 * системы: стрелка сверху, заголовок под ней на том же поле экрана. Поставленная в одну
 * строку с заголовком, она сдвигает его вправо на свои 48 dp — и заголовок перестаёт
 * совпадать по левому краю со строками списка под ним.
 *
 * Справа она стоять не может: там живут действия экрана («Править»), и возврат рядом
 * с ними читался бы четвёртым действием.
 *
 * **Игровые экраны сюда не входят.** Там возврат — контурная кнопка в нижнем ряду, рядом
 * с «Дальше»: во время партии обе руки заняты, и решение владельца оставить их внизу
 * сильнее привычки Material. Стрелка живёт только там, где экран справочный.
 */
@Composable
fun BackArrow(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val glyph = with(LocalDensity.current) { SYSTEM_GLYPH.toSp() }
    Box(
        modifier = modifier
            .size(MafiaButtonSize.TOUCH)
            .clickable(onClick = onClick, role = Role.Button, onClickLabel = LABEL)
            .semantics { contentDescription = LABEL },
        // **Знак прижат к левому краю цели, а не отцентрован в ней.** Иначе он встаёт
        // на 15 dp правее поля экрана: 48 dp цели минус 17 dp знака, пополам. Стрелка
        // тогда не совпадает с левым краем ни заголовка, ни строк списка под ним —
        // ровно то, что ломает вёрстку. Цель касания при этом не уезжает и не худеет:
        // она те же 48 × 48, просто выступает вправо, а не влево.
        contentAlignment = Alignment.CenterStart,
    ) {
        // **Знак 24 dp — ровно системный размер стрелки возврата**, и мерян он в dp, а не в sp.
        //
        // Первая редакция взяла ступень `cue` (34 sp), и стрелка вышла вдвое крупнее той,
        // что рисует сама система в соседнем приложении: рядом с заголовком она читалась
        // не выходом, а вторым заголовком. Системная иконка — вектор 24 dp внутри цели 48;
        // здесь то же самое, только знаком.
        //
        // `24.dp.toSp()` вместо `24.sp` намеренно: системный значок от масштаба шрифта
        // не растёт, и стрелка, выросшая вместе с текстом, разъехалась бы с ним же —
        // на масштабе 2 она заняла бы половину шапки.
        Text(
            text = "←",
            style = MafiaType.cue.copy(fontSize = glyph, lineHeight = glyph),
            color = LocalMafiaColors.current.textDim,
        )
    }
}

private const val LABEL = "Назад"

/** Размер системного значка навигации: вектор 24 dp внутри цели касания 48. */
private val SYSTEM_GLYPH = 24.dp
