package me.strlnkv.mafia.app.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import me.strlnkv.mafia.app.theme.motionSpec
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
 *
 * **Выключенная пилюля остаётся на месте.** Третье состояние заведено доводом макета 04d:
 * у круглого стола выбор «с торцами / только напротив» бессмыслен, и если его прятать,
 * ведущий, вернувшийся к длинному столу, не найдёт, куда делись опции. Поэтому [enabled]
 * гасит текст до `textInert` и снимает нажатие, а места в раскладке не отдаёт.
 *
 * **[leading] — знак перед подписью, и слот нужен ровно затем, чтобы пилюля осталась одна.**
 * Макет 16 просит выбирать фракцию пилюлями со знаком: примитив стоит слева, слово рядом.
 * Вторая пилюля «как эта, но с фигурой» разошлась бы с первой молча и по одной правке
 * радиуса за раз, а рисовать примитив своим кодом запрещает §5 — фигура в приложении одна
 * (`RoleGlyph.kt`), и зовут её через `FactionGlyph`. Пилюли без знака слот не касается:
 * `null` даёт ту же раскладку, что была.
 */
@Composable
fun ChoicePill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
) {
    val colors = LocalMafiaColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val radius by animateDpAsState(
        targetValue = if (pressed) PRESSED_RADIUS else HEIGHT / 2,
        animationSpec = motionSpec(MafiaSpring.FAST_EFFECTS),
        label = "pill-morph",
    )
    val edge by animateColorAsState(
        targetValue = if (selected && enabled) colors.border else colors.hairline,
        animationSpec = motionSpec(MafiaSpring.DEFAULT_EFFECTS),
        label = "pill-edge",
    )
    val ink by animateColorAsState(
        targetValue = when {
            !enabled -> colors.textInert
            selected -> colors.text
            else -> colors.textDim
        },
        animationSpec = motionSpec(MafiaSpring.DEFAULT_EFFECTS),
        label = "pill-ink",
    )

    Box(
        modifier = modifier
            .selectable(
                selected = selected,
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .heightIn(min = TOUCH)
            .wrapContentHeight(Alignment.CenterVertically)
            .heightIn(min = HEIGHT)
            .border(1.dp, edge, RoundedCornerShape(radius))
            .clip(RoundedCornerShape(radius))
            .padding(horizontal = PAD),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            leading?.let {
                it()
                Spacer(Modifier.width(GLYPH_GAP))
            }
            Text(text = text, style = MafiaType.label, color = ink)
        }
    }
}

/** Рост пилюли — тот же 32, что у знака в строке и у ступени XS. */
private val HEIGHT: Dp = 32.dp

/** Цель касания: минимум M3, как у кнопок (§4). */
private val TOUCH: Dp = 48.dp

/** Нажатая пилюля — 12, как чип в §4. */
private val PRESSED_RADIUS: Dp = 12.dp

private val PAD: Dp = 12.dp

/** Промежуток между знаком и подписью — 7 dp по `.pill` макетов (`gap:7px`). */
private val GLYPH_GAP: Dp = 7.dp
