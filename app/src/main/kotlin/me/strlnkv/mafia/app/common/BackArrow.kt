package me.strlnkv.mafia.app.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
 * **Слева от заголовка, а не справа.** Справа живут действия экрана («Править»), и возврат
 * рядом с ними читался бы четвёртым действием. Слева он читается выходом — тем же местом,
 * где его ждут по всей системе.
 *
 * **Игровые экраны сюда не входят.** Там возврат — контурная кнопка в нижнем ряду, рядом
 * с «Дальше»: во время партии обе руки заняты, и решение владельца оставить их внизу
 * сильнее привычки Material. Стрелка живёт только там, где экран справочный.
 */
@Composable
fun BackArrow(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(MafiaButtonSize.TOUCH)
            .clickable(onClick = onClick, role = Role.Button, onClickLabel = LABEL)
            .semantics { contentDescription = LABEL },
        contentAlignment = Alignment.Center,
    ) {
        // Тот же знак, что у возврата в мастере ночи. Системных иконок в приложении нет
        // ни одной, и заводить их ради одной стрелки незачем (§5).
        Text(text = "←", style = MafiaType.cue, color = LocalMafiaColors.current.textDim)
    }
}

private const val LABEL = "Назад"
