package me.strlnkv.mafia.app.common

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaSpring
import me.strlnkv.mafia.app.theme.MafiaType

/**
 * Выбор одного из двух — пилюлей, а не залитой кнопкой.
 *
 * **Почему это не кнопка лесенки.** §4 раздаёт ступени действиям, а выбор — не действие.
 * Сплошную светлую заливку §2 отдаёт ровно двум вещам: выбранной плитке места и главной
 * кнопке шага. Выбранный сегмент, залитый костяным, был третьей — и стоил ровно того,
 * что §4 запрещает: на рассадке он спорил с «Дальше», в карточке игрока с «Готово»,
 * то есть на каждом из двух экранов залитых оказывалось две.
 *
 * Макеты рисуют такой выбор парой пилюль (`screens.html`, «С торцами · Только напротив»):
 * выбранная — контур `border` и текст `text`, невыбранная — контур `hairline` и текст
 * `textDim`. Разница читается с одного взгляда и не стоит ни одного лишнего фотона.
 *
 * Морф при нажатии тот же, что у кнопок, и радиусы те же, что §4 даёт чипу: full → 12.
 * Полный радиус берётся половиной высоты — так он остаётся полным и когда пилюля выросла
 * на крупном системном шрифте.
 *
 * Цель касания — 48 dp невидимыми полями, рисунок остаётся ростом [HEIGHT]: то же
 * разведение рисунка и пальца, что у лесенки кнопок.
 */
@Composable
fun ChoicePill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMafiaColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val radius by animateDpAsState(
        targetValue = if (pressed) PRESSED_RADIUS else HEIGHT / 2,
        animationSpec = MafiaSpring.FAST_EFFECTS.spec(),
        label = "pill-morph",
    )

    Box(
        modifier = modifier
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .heightIn(min = TOUCH)
            .wrapContentHeight(Alignment.CenterVertically)
            .heightIn(min = HEIGHT)
            .border(1.dp, if (selected) colors.border else colors.hairline, RoundedCornerShape(radius))
            .clip(RoundedCornerShape(radius))
            .padding(horizontal = PAD),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MafiaType.label,
            color = if (selected) colors.text else colors.textDim,
        )
    }
}

/** Рост пилюли — тот же 32, что у знака в строке и у ступени XS. */
private val HEIGHT: Dp = 32.dp

/** Цель касания: минимум M3, как у кнопок (§4). */
private val TOUCH: Dp = 48.dp

/** Нажатая пилюля — 12, как чип в §4. */
private val PRESSED_RADIUS: Dp = 12.dp

private val PAD: Dp = 12.dp
