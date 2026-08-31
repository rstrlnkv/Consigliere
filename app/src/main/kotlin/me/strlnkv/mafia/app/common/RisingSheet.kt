package me.strlnkv.mafia.app.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.LocalReduceMotion
import me.strlnkv.mafia.app.theme.MafiaSpring
import me.strlnkv.mafia.app.theme.motionSpec

/**
 * Лист, поднимающийся снизу поверх экрана, который его позвал.
 *
 * **Слой, а не экран.** Доску ведущий вызывает и убирает по нескольку раз за ночь, и всё это
 * время мастер ночи стоит за ней: полоска экрана над листом — не украшение, а ответ
 * на «куда я вернусь». Пока доска подменяла экран целиком, возврат был предположением;
 * теперь он виден.
 *
 * **Поверхность доходит до нижнего края экрана** (§7б, тот же довод, что был у верхнего):
 * лист, отступивший вместе с фоном, оставил бы под собой полосу `ground`, а сразу над ней
 * свою поверхность — шов ровно того вида, который §7б и чинит. Поэтому фон рисуется до края,
 * а по инсетам отступает **содержимое** листа.
 *
 * **Движение — единственное в приложении, которое едет через весь экран, и это оправдано
 * ровно здесь.** §9б запрещает сдвиг уходящему экрану, потому что сдвиг обещает дорогу
 * обратно, которой у фазы нет. У листа она есть и в ней весь смысл: он приходит оттуда,
 * куда уйдёт.
 *
 * **Пружина с перелётом**, как её и называет §9б: «лист выбора, доска — снизу
 * `defaultSpatial`». Перелёт читается как масса, и без него лист почти в рост экрана
 * не читался приездом вовсе — срез с размазанным кадром.
 *
 * **Едет слой, а не композиция.** Сдвиг живёт в `graphicsLayer`: содержимое листа собирается
 * один раз и дальше только переезжает.
 *
 * @param peek сколько экрана под ним остаётся видно **под полосами системы**, а не от края:
 *   полоска, съеденная часами, ничего ведущему не показывает.
 */
@Composable
fun BoxScope.RisingSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    peek: Dp = SHEET_PEEK,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalMafiaColors.current
    val topInset = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()

    // **Положение и прозрачность едут разными пружинами** — так устроена сама схема
    // `MotionScheme.expressive()`, а не подобрано: подложка гаснет эффектной (212 мс),
    // лист едет пространственной (412 мс, перелёт 1.5 %). Числа не выбраны здесь: §9б спеки
    // называет их прямо — «лист выбора, доска: снизу `defaultSpatial`, подложка
    // `defaultEffects`».
    //
    // Доля пути, а не пиксели: рост листа знает только слой отрисовки, и спрашивать его
    // здесь значило бы мерить дважды.
    // **Лист стоит в дереве, пока не уехал за край, и признак этого — не сам сдвиг.**
    // Флаг переключается дважды за открытие; сдвиг меняется шестьдесят раз в секунду,
    // и прочитать его здесь значило бы пересобирать доску каждый кадр проезда.
    var present by remember { mutableStateOf(false) }
    if (visible) present = true

    val shift by animateFloatAsState(
        targetValue = if (visible) 0f else 1f,
        animationSpec = motionSpec(MafiaSpring.DEFAULT_SPATIAL),
        label = "sheet-rise",
        finishedListener = { if (!visible) present = false },
    )
    val dim by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = motionSpec(MafiaSpring.DEFAULT_EFFECTS),
        label = "sheet-scrim",
    )

    // **Едет слой, а не содержимое.**
    //
    // Сдвиг читается только внутри `graphicsLayer` — то есть в фазе отрисовки, а не
    // в композиции. Прочитанный в композиции (например, условием `if (shift < 1f)`), он
    // пересобирал бы доску каждый кадр проезда: шестьдесят сборок списка вместо одной.
    // Лямбда `graphicsLayer` вдобавок заводит слой отрисовки — список команд записывается
    // один раз, дальше двигается готовая картинка.
    //
    // **Рывок, ради которого это писалось, оказался не отсюда.** Владелец увидел дёрганый
    // приезд, и замер кадров подтвердил: 95-й перцентиль 117 мс при бюджете 16.7. Правкой
    // это не лечилось — числа не двигались. Замер отладочной сборки против релизной показал
    // почему: шаг мастера ночи стоил 65 мс на кадр в debug и 5 мс в release, а открытие
    // доски — 117 мс против 24. Дёргалась сборка, а не движение.
    //
    // Слой всё равно оставлен: он верен сам по себе, и проверить его можно рассуждением
    // о том, где читается анимируемое число, а не замером, который тогда ничего не показал.
    if (present) {
        // Подложка гасит то, что осталось видно, и **закрывает лист касанием**: полоска
        // экрана над ним — самая близкая к большому пальцу цель, когда лист уже не нужен.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = dim }
                .background(colors.shield.copy(alpha = SCRIM_ALPHA))
                // Без ряби и без морфа: подложка не кнопка, а место, где лист кончается.
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                    onClickLabel = "Закрыть доску",
                )
                .semantics { contentDescription = "Закрыть доску" },
        )

        Column(
            modifier = modifier
                .align(Alignment.BottomCenter)
                .fillMaxSize()
                .padding(top = topInset + peek)
                .graphicsLayer { translationY = shift * size.height }
                .clip(SHEET_SHAPE)
                .background(colors.raised),
            content = content,
        )
    }
}

/**
 * Сколько экрана остаётся видно над листом.
 *
 * Ступень M, а не подобранное число: это тот же рост, которым живёт ряд управления, и
 * полоска в один орган управления — ровно столько, чтобы узнать экран под листом, и мало,
 * чтобы захотеть в него попасть мимо.
 */
private val SHEET_PEEK = MafiaButtonSize.M.height

/**
 * Скругление верхних углов — то же, что у плитки места (16 dp).
 *
 * Нижних нет: там край экрана, и скруглить его значит показать под листом полосу фона,
 * то есть завести тот самый шов.
 */
private val SHEET_SHAPE = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)

/**
 * Прозрачность подложки. Не гасит экран под листом до чёрного намеренно: доска показывает
 * то же, что мастер, другими словами, и ведущий сверяет одно с другим взглядом, не убирая
 * листа.
 */
private const val SCRIM_ALPHA = 0.6f
