package me.strlnkv.mafia.app.common

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaSpring
import me.strlnkv.mafia.app.theme.MafiaType

/**
 * Лесенка кнопок M3 Expressive, §4: высота, паддинг, кегль и пара радиусов «покой → нажато».
 *
 * Кегли живут здесь, а не в `MafiaType`: они следуют размеру кнопки, а не тексту, и смешать
 * их с текстовой шкалой значит однажды объяснять, почему `body` вдруг стал 16 (§3).
 */
enum class MafiaButtonSize(
    val height: Dp,
    val padding: Dp,
    val fontSize: TextUnit,
    val restRadius: Dp,
    val pressedRadius: Dp,
) {
    /** Счётчики ролей ±, «отменить голос». Зона касания расширяется до 48 вызывающим. */
    XS(32.dp, 12.dp, 14.sp, 16.dp, 12.dp),

    /** Действия в строках, «отменить сведение ночи». */
    S(40.dp, 16.dp, 14.sp, 20.dp, 12.dp),

    /** Управление шагом ночи, доска, «закончить ночь», главный экран. */
    M(56.dp, 24.dp, 16.sp, 28.dp, 16.dp),

    /**
     * Кнопкой не используется: оба главных действия стали клетками сетки на главном экране.
     * Ступень объявлена, чтобы шкала была полной (§4).
     */
    L(96.dp, 48.dp, 22.sp, 48.dp, 28.dp),
}

/**
 * Морфинг формы при нажатии — то, что стоит в этом приложении вместо ripple.
 *
 * Волна ripple живёт 200–300 мс, расцветает под пальцем на такт позже нажатия и добавляет
 * **движущийся источник света** там, где весь световой бюджет посчитан. Морф меняет форму,
 * а не яркость, и приходит в тот же кадр (§1).
 *
 * **Почему это не `LocalIndication`.** Узел индикации стоит в цепочке модификаторов *после*
 * заливки, поэтому подложку кнопки он обрезать не может физически, и вдобавок не знает,
 * что именно украшает, — а §4 задаёт паре радиусов своё значение для каждого компонента.
 * Морф — работа уровня кнопки, и живёт он здесь.
 *
 * **Почему `shape` выставлен в нажатый радиус, а не в радиус покоя.** Обрезка умеет только
 * убавлять: подложка рисуется по самому «квадратному» из двух радиусов, то есть по максимуму
 * площади, а покой получается тем, что углы срезает `clip`. Наоборот не работает — из круглой
 * подложки квадратную не выточить.
 *
 * Точности ради: площадь при нажатии не падает, а слегка растёт — у M-кнопки 200 × 56 переход
 * 28 → 16 добавляет около 4 % заливки. Цена ripple была не в площади, а в том, что она движется.
 *
 * **Контур рисуется до обрезки, а не кнопкой.** Собственный `border` у `OutlinedButton` живёт
 * внутри `Surface`, то есть под `clip`, и обрезка съедала бы ему углы: на экране оставались
 * два вертикальных огрызка по бокам. Поэтому кнопке `border = null`, а линия кладётся
 * модификатором перед `clip` — тем же радиусом, что и обрезка.
 */
@Composable
private fun pressRadius(
    interactionSource: MutableInteractionSource,
    size: MafiaButtonSize,
): Dp {
    val pressed by interactionSource.collectIsPressedAsState()
    val radius by animateDpAsState(
        targetValue = if (pressed) size.pressedRadius else size.restRadius,
        // `fastEffects` (§9): 138 мс, критическое затухание. Форма — не позиция и не размер,
        // и пружина без перелёта ничего не обещает переехать: она приходит к цели и встаёт.
        animationSpec = MafiaSpring.FAST_EFFECTS.spec(),
        label = "press-morph",
    )
    return radius
}

@Composable
private fun buttonTextStyle(size: MafiaButtonSize, weight: FontWeight) =
    MafiaType.body.copy(fontSize = size.fontSize, lineHeight = size.fontSize, fontWeight = weight)

/**
 * Главное действие шага — ровно одно на экран. Единственная сплошная светлая заливка,
 * которую получает кнопка; вторая на том же экране означала бы, что главных действий два.
 *
 * Недоступная кнопка — контур `hairline` и текст `textInert`, без заливки: **мёртвый путь
 * вперёд громче красной строки** (§4). Ни красного, ни значка.
 */
@Composable
fun MafiaButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: MafiaButtonSize = MafiaButtonSize.M,
    maxLines: Int = 1,
) {
    val colors = LocalMafiaColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val radius = pressRadius(interactionSource, size)

    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(size.pressedRadius),
        border = null,
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.text,
            contentColor = colors.ground,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = colors.textInert,
        ),
        contentPadding = PaddingValues(horizontal = size.padding),
        modifier = modifier
            // Высота — минимум, а не жёсткая: при крупном системном шрифте кнопка,
            // обрезающая собственную подпись, была бы дефектом, а не аккуратностью.
            .heightIn(min = size.height)
            .then(
                if (enabled) Modifier else Modifier.border(1.dp, colors.hairline, RoundedCornerShape(radius)),
            )
            .clip(RoundedCornerShape(radius)),
    ) {
        Text(text = text, style = buttonTextStyle(size, FontWeight.SemiBold), maxLines = maxLines)
    }
}

/** Всё остальное — умолчание приложения. Контур `outline`, текста ровно столько же. */
@Composable
fun MafiaOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: MafiaButtonSize = MafiaButtonSize.M,
    maxLines: Int = 1,
) {
    val colors = LocalMafiaColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val radius = pressRadius(interactionSource, size)

    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(size.pressedRadius),
        border = null,
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = colors.text,
            disabledContentColor = colors.textInert,
        ),
        contentPadding = PaddingValues(horizontal = size.padding),
        modifier = modifier
            .heightIn(min = size.height)
            .border(1.dp, if (enabled) colors.border else colors.hairline, RoundedCornerShape(radius))
            .clip(RoundedCornerShape(radius)),
    ) {
        Text(text = text, style = buttonTextStyle(size, FontWeight.Medium), maxLines = maxLines)
    }
}
