package me.strlnkv.mafia.app.theme

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.launch

/**
 * Отклик на нажатие для всего приложения — вместо ripple.
 *
 * Волна ripple живёт 200–300 мс и расцветает под пальцем на такт позже нажатия: она не
 * подтверждает, а пересказывает. Хуже другое — она светится, а у приложения световой бюджет,
 * и на ширме (чёрный экран, 0 % света) `Modifier.clickable` рисовал белую волну во весь экран
 * ровно в тот момент, когда ведущий гасит телефон, потому что кто-то идёт за спиной.
 *
 * Здесь не рисуется ничего: узел не реализует `DrawModifierNode`, и это не упущение,
 * а всё содержание. Остаётся тактильный отклик — он мгновенен и не стоит ни одного фотона.
 *
 * **Морфинга формы здесь нет, и не потому, что не дописан.** `Indication` встаёт в цепочке
 * модификаторов *после* заливки (`Modifier.background(...).clickable(...)`,
 * `Material3.Surface`: `.surface(shape, color).clickable(...)`), поэтому `drawContent()`
 * на этом месте — уже только содержимое, без подложки: обрезать форму самой кнопки узел
 * индикации не может. Вдобавок у каждого компонента своя пара радиусов «покой → нажато»
 * ([[buttons-and-shapes#Each component has its own pair of radii]]; сами пары — в `MafiaButtonSize`),
 * а `LocalIndication` не знает, что именно он украшает. Морф — работа уровня компонента
 * (`Modifier`, обрезающий подложку, плюс `shape` кнопки), и приходит он вместе с кнопками, а не с темой.
 *
 * Ripple при этом гасится не только здесь: `Surface`, `IconButton`, `DropdownMenuItem`,
 * `Checkbox` и `RadioButton` в Material3 1.4 зашивают `indication = ripple()` прямо в вызов
 * и `LocalIndication` не спрашивают вовсе. Единственная дверь для них —
 * `LocalRippleConfiguration provides null`, и она открыта в `MafiaTheme`.
 *
 * Реализуется как `object`: у индикации нет свойств, [equals] и [hashCode] обязаны быть
 * стабильны, иначе Compose пересоздаёт узел на каждую перекомпозицию.
 */
object MafiaIndication : IndicationNodeFactory {

    override fun create(interactionSource: InteractionSource): DelegatableNode =
        MafiaIndicationNode(interactionSource)

    override fun equals(other: Any?): Boolean = other === MafiaIndication

    override fun hashCode(): Int = MafiaIndication::class.hashCode()
}

/**
 * Отклик даётся на [PressInteraction.Press] — на касание, а не на отпускание: подтверждать
 * надо попадание, и подтверждать в тот же кадр. `Release` и `Cancel` молчат: второй щелчок
 * на отпускании сказал бы, что произошло второе событие.
 *
 * `ContextClick` — короткий системный тик, живой с API 23, то есть на всём диапазоне
 * `minSdk 26`. Более уместные по длительности `SegmentTick` и `GestureEnd` появились
 * в API 34 и на половине телефонов вырождаются в умолчание.
 */
private class MafiaIndicationNode(
    private val interactionSource: InteractionSource,
) : Modifier.Node(), CompositionLocalConsumerModifierNode {

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                if (interaction is PressInteraction.Press) {
                    currentValueOf(LocalHapticFeedback)
                        .performHapticFeedback(HapticFeedbackType.ContextClick)
                }
            }
        }
    }
}
