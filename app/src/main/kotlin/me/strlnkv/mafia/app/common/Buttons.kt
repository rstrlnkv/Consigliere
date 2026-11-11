package me.strlnkv.mafia.app.common

import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType

/**
 * Лесенка кнопок M3 Expressive ([[buttons-and-shapes#The button ladder]]): высота, паддинг, кегль и пара радиусов «покой → нажато».
 *
 * Кегли живут здесь, а не в `MafiaType`: они следуют размеру кнопки, а не тексту, и смешать
 * их с текстовой шкалой значит однажды объяснять, почему `body` вдруг стал 16.
 *
 * **[height] — это высота рисунка, а не занятого места.** Ступени ниже [TOUCH] занимают
 * 48 dp под палец и рисуются своим ростом: см. `touchTarget`. Пока это не было разведено,
 * лесенка ниже 48 была объявлением, а не фактом — замер на эмуляторе показал у XS контур
 * ростом 48.0 dp вместо 32.
 */
enum class MafiaButtonSize(
    val height: Dp,
    val padding: Dp,
    val fontSize: TextUnit,
    val restRadius: Dp,
    val pressedRadius: Dp,
) {
    /** Счётчики ролей ±, «отменить голос». Рисуется на 32, места под палец занимает [TOUCH]. */
    XS(32.dp, 12.dp, 14.sp, 16.dp, 12.dp),

    /** Действия в строках, «отменить сведение». */
    S(40.dp, 16.dp, 14.sp, 20.dp, 12.dp),

    /** Управление шагом ночи, доска, «закончить ночь», главный экран. */
    M(56.dp, 24.dp, 16.sp, 28.dp, 16.dp),

    /** Вопрос о поднятии города на голосовании: «Да» и «Нет» ростом 96. */
    L(96.dp, 48.dp, 22.sp, 48.dp, 28.dp),
    ;

    companion object {
        /**
         * Цель касания: 48 dp, минимум M3 ([[buttons-and-shapes#The touch target is reserved outside the outline]]). Отдельно от [height] потому, что это
         * **разные вещи** — рисунок и палец. Кнопка XS рисуется на 32, а касание берёт
         * 48 невидимыми полями; соседние кнопки разносит вызывающий, чтобы расширенные
         * зоны не перекрывались.
         */
        val TOUCH: Dp = 48.dp

        /**
         * Поля подписи по вертикали. На всех ступенях текст с ними всё равно ниже своей
         * высоты — 14 sp плюс 16 это 30 при XS в 32, — поэтому в покое они не двигают
         * ничего. Работают они там, где кнопка перерастает ступень: при крупном системном
         * шрифте подпись не упирается в собственный контур.
         *
         * Публичны затем, что по ним считает вместимость главного экрана `MainMenuFitTest`.
         */
        val TEXT_PAD: Dp = 8.dp
    }
}

/**
 * Резерв под цель касания — и **только резерв**: рисунок остаётся ростом своей ступени.
 *
 * Material делает это сам, но делает не так: его `minimumInteractiveComponentSize` стоит
 * внутри `Surface`, то есть **под** нашим контуром и обрезкой. Из-за этого у ступеней ниже
 * 48 контур рисовался по 48: «Доска» ростом S выходила 48 вместо 40, а у залитой кнопки
 * обрезка морфа переставала совпадать с заливкой — заливку рисует `Surface` по своим 40,
 * а `clip` резал по 48, и углы срезались мимо.
 *
 * Поэтому enforcement Material гасится (`LocalMinimumInteractiveComponentSize provides 0.dp`),
 * а те же 48 резервируются здесь — **снаружи** контура. `wrapContentHeight` оставляет
 * рисунку его собственную высоту и ставит его по центру резерва.
 *
 * Само расширение касания при этом никуда не девается и от этого модификатора не зависит:
 * узел меньше `ViewConfiguration.minimumTouchTargetSize` Compose добивает до 48 на входе
 * указателя. Резерв нужен затем, чтобы этим 48 было где поместиться.
 */
private fun Modifier.touchTarget(): Modifier =
    heightIn(min = MafiaButtonSize.TOUCH).wrapContentHeight(Alignment.CenterVertically)

/**
 * Морфинг формы при нажатии — то, что стоит в этом приложении вместо ripple.
 *
 * Волна ripple живёт 200–300 мс, расцветает под пальцем на такт позже нажатия и добавляет
 * **движущийся источник света** там, где весь световой бюджет посчитан. Морф меняет форму,
 * а не яркость, и приходит в тот же кадр ([[the-interface#Ripple is extinguished whole]]).
 *
 * **Почему это не `LocalIndication`.** Узел индикации стоит в цепочке модификаторов *после*
 * заливки, поэтому подложку кнопки он обрезать не может физически, и вдобавок не знает,
 * что именно украшает, — а пара радиусов своя у каждого компонента ([[buttons-and-shapes#Each component has its own pair of radii]]).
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
    val radius = if (pressed) size.pressedRadius else size.restRadius
    return radius
}

/**
 * Подпись ступени.
 *
 * Не `@Composable` и не приватна затем, что по ней **меряют**: помещается ли меню главного
 * экрана, считает `MainMenuFitTest` по этому самому стилю. Число, посчитанное по другому,
 * разошлось бы с экраном и врало бы молча.
 */
fun mafiaButtonTextStyle(size: MafiaButtonSize, filled: Boolean): TextStyle = MafiaType.body.copy(
    fontSize = size.fontSize,
    lineHeight = size.fontSize,
    fontWeight = if (filled) FontWeight.SemiBold else FontWeight.Medium,
)

/**
 * Главное действие шага — ровно одно на экран. Единственная сплошная светлая заливка,
 * которую получает кнопка; вторая на том же экране означала бы, что главных действий два.
 *
 * Недоступная кнопка — контур `hairline` и текст `textInert`, без заливки: **мёртвый путь
 * вперёд громче красной строки** ([[buttons-and-shapes#A dead button instead of an error]]). Ни красного, ни значка.
 */
@Composable
fun MafiaButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: MafiaButtonSize = MafiaButtonSize.M,
    maxLines: Int = 1,
    /**
     * Поля подписи по горизонтали. Умолчание — паддинг ступени ([[buttons-and-shapes#The button ladder]]); мастер ночи ужимает
     * его до соседней ступени, когда ряд из трёх кнопок не встаёт в ширину экрана
     * (`NightControls`). **Ужимается то, что не текст:** обрезанная подпись главного
     * действия — та самая молчаливая обрезка ([[the-game-screens-on-any-phone#Nothing is clipped in silence]]).
     */
    padding: Dp = size.padding,
) {
    val colors = LocalMafiaColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val radius = pressRadius(interactionSource, size)

    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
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
            contentPadding = PaddingValues(horizontal = padding, vertical = MafiaButtonSize.TEXT_PAD),
            modifier = modifier
                .touchTarget()
                // Высота — минимум, а не жёсткая: при крупном системном шрифте кнопка,
                // обрезающая собственную подпись, была бы дефектом, а не аккуратностью.
                .heightIn(min = size.height)
                .then(
                    if (enabled) Modifier else Modifier.border(1.dp, colors.hairline, RoundedCornerShape(radius)),
                )
                .clip(RoundedCornerShape(radius)),
        ) {
            Text(
                text = text,
                style = mafiaButtonTextStyle(size, filled = true),
                maxLines = maxLines,
                textAlign = TextAlign.Center,
            )
        }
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
    /** Та же уступка, что у залитой кнопки: ужимается поле, а не подпись. */
    padding: Dp = size.padding,
) {
    val colors = LocalMafiaColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val radius = pressRadius(interactionSource, size)

    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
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
            contentPadding = PaddingValues(horizontal = padding, vertical = MafiaButtonSize.TEXT_PAD),
            modifier = modifier
                .touchTarget()
                .heightIn(min = size.height)
                .border(1.dp, if (enabled) colors.border else colors.hairline, RoundedCornerShape(radius))
                .clip(RoundedCornerShape(radius)),
        ) {
            Text(
                text = text,
                style = mafiaButtonTextStyle(size, filled = false),
                maxLines = maxLines,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * Плавающая кнопка — **по одной на экран-список**: в клубе игроков и в списке ролей.
 *
 * Живёт она здесь, а не в `club/`, по той же причине, по которой здесь живут остальные
 * ступени: `FloatingActionButton` Material приезжает одной строкой импорта и приносит с собой
 * чужие радиусы, чужую заливку и тень. Звать её вправе только экраны-списки, и `ButtonRegistryTest`
 * знает какие ([[buttons-and-shapes#The floating button starts a new record]]).
 *
 * **Тени нет, и это не забытый параметр.** В Material тень рисуется осветлением подложки,
 * то есть стоит фотонов; световой бюджет ([[light-colour-and-type#Light is the budget]]) конечен, и платить его за подъём кнопки, которая
 * и так стоит поверх списка, нечем. `shadowElevation = 0` берётся вместе с `tonalElevation`:
 * `FloatingActionButtonDefaults.elevation` задаёт обе величины одним числом.
 *
 * **Радиус не морфит.** У FAB одно число — 16, — а не пара «покой → нажато», и вторая
 * величина здесь была бы выдуманной. Отклик на нажатие остаётся тактильным: ripple гасит
 * `MafiaTheme` (`LocalRippleConfiguration provides null`), а `MafiaIndication` отвечает
 * щелчком в тот же кадр.
 *
 * Подпись [label] обязательна и называет действие словами: знак «+» экономит место
 * на экране, а не смысл — то же правило, что у знака в строке списка.
 */
@Composable
fun MafiaFab(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalMafiaColors.current

    // **Кнопка появляется кадром, вместе со списком, и движения у неё нет.**
    //
    // Она плавает поверх списка и не принадлежит потоку строк, но ни въезда,
    // ни роста ей не положено: приложение не пишет ни строки анимации,
    // а движение между справочными экранами рисует система
    // ([[motion-spec#The state of it]]). Оба места, где стоит кнопка, —
    // экран клуба (`ClubScreen`) и список ролей (`RoleListScreen`) —
    // справочные, отдельные Activity: ни в одном из них своего движения
    // у кнопки нет, как и у списка под ней.
    FloatingActionButton(
        onClick = onClick,
        shape = RoundedCornerShape(MafiaFabSize.RADIUS),
        containerColor = colors.text,
        contentColor = colors.ground,
        elevation = FloatingActionButtonDefaults.elevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp,
            focusedElevation = 0.dp,
            hoveredElevation = 0.dp,
        ),
        modifier = modifier
            .size(MafiaFabSize.SIDE)
            .semantics { contentDescription = label },
    ) {
        // Знак, а не иконка: «+» — та же типографика, что «+» в строке списка. Системных
        // иконок в приложении нет ни одной, и заводить их ради одной кнопки незачем.
        //
        // Кегль следует размеру кнопки, а не текстовой шкале, — как у всех остальных
        // ступеней ([[buttons-and-shapes#The button ladder]]). 26 по макету §02; вес — обычный,
        // потому что «+» это знак, а не подпись: полужирный плюс на 26 читается крестом.
        Text(
            text = RowSign.ADD.glyph,
            style = MafiaType.body.copy(fontSize = MafiaFabSize.GLYPH, lineHeight = MafiaFabSize.GLYPH),
        )
    }
}

/** Размеры плавающей кнопки ([[buttons-and-shapes#The floating button starts a new record]]): 56 dp, скругление 16, знак 26. */
object MafiaFabSize {
    val SIDE: Dp = 56.dp
    val RADIUS: Dp = 16.dp
    val GLYPH: TextUnit = 26.sp

    /**
     * Отступ от края экрана. Тот же, что поле экрана клуба: кнопка встаёт по правой границе
     * списка, а не ближе к краю — иначе она читается как приклеенная к рамке телефона.
     */
    val INSET: Dp = 24.dp

    /**
     * Сколько места список обязан оставить себе под кнопкой.
     *
     * Плавающая кнопка на то и плавающая, что стоит поверх списка: без этого запаса
     * последняя строка клуба доезжает до низа и остаётся навсегда закрытой — не обрезанной
     * (это было бы видно), а именно закрытой, и заметить это можно только на клубе,
     * доросшем до прокрутки.
     *
     * Считается от рисунка кнопки, а не от её отступа: поле в 24 dp список уже держит своё.
     */
    val RESERVE: Dp = SIDE + 12.dp
}
