package me.strlnkv.mafia.app.common

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.R

/**
 * **Нижний ряд экрана — одна строка: возврат знаком слева, действие словом справа.**
 *
 * Ряд собран отсюда затем, что он один на несколько экранов и разъезжаться ему нельзя:
 * палец идёт вниз вслепую, и цель обязана стоять там же, где стояла на прошлом шаге.
 * Мастер ночи выучил это первым (`NightControls`), и здесь та же геометрия — круг 56
 * под возврат, зазор 12, действие во всю оставшуюся ширину.
 *
 * **Возврат знаком, а не словом.** Слово «Назад» занимает 62 dp той ширины, которая нужна
 * подписи действия («Состав стола», «Раздать роли» — обе длиннее «Дальше»), а стрелка
 * читается без чтения и уже стоит в этом же месте на ночных экранах. Для TalkBack она
 * называется словом: `R.string.common_back` by default, [backLabel] otherwise.
 *
 * На справочных экранах возврата здесь нет — там он стрелкой в шапке ([BackArrow]).
 * Разводит их не вкус, а решение владельца: во время партии обе руки заняты, и управление
 * живёт внизу; между партиями экран листают одной рукой, и шапка привычнее.
 */
@Composable
fun BottomRow(
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    /**
     * Как знак зовётся вслух. **Обязателен, потому что знак вслух не читается:** TalkBack
     * произнёс бы «стрелка влево», а на экране исхода круга эта стрелка не «назад», а
     * «переиграть день» — другое действие с другой ценой.
     */
    backLabel: String = stringResource(R.string.common_back),
    gap: Dp = GAP,
    action: @Composable RowScope.() -> Unit,
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            MafiaOutlinedButton(
                text = BACK_GLYPH,
                onClick = onBack,
                // Ступень та же, что у действия справа: ряд, который жмут вслепую,
                // читается одной полосой, а не лесенкой из двух высот.
                size = MafiaButtonSize.M,
                modifier = Modifier
                    .width(MafiaButtonSize.M.height)
                    .semantics { contentDescription = backLabel },
            )
            Spacer(Modifier.width(gap))
        }
        action()
    }
}

/** Тот же знак, что у возврата в мастере ночи и в шапке справочных экранов. */
const val BACK_GLYPH = "←"

/** Зазор между возвратом и действием — тот же, что в нижнем ряду ночи. */
private val GAP = 12.dp
