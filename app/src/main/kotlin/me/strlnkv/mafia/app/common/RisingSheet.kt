package me.strlnkv.mafia.app.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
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
 * не читался приездом вовсе — срез с размазанным кадром. Полтора процента и есть то, чем
 * вещь сообщает, что приехала и останется.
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
    val reduced = LocalReduceMotion.current
    // Пружина зовётся **только через ворота** `motionSpec`: они и есть соблюдение
    // `reduceMotion`, и `MafiaSpring.spec()` мимо них — способ его не соблюсти
    // (`ReduceMotionTest`). Флаг рядом нужен ровно для одного: при выключенных анимациях
    // лист не едет, а появляется на месте, и расстояние сдвига считать не по чему.
    // **Положение и прозрачность едут разными пружинами** — так устроена сама схема
    // `MotionScheme.expressive()`, а не подобрано: подложка гаснет эффектной (212 мс),
    // лист едет пространственной (412 мс, перелёт 1.5 %). Одна пружина на оба дала бы либо
    // подложку, которая гаснет полсекунды, либо лист, приехавший за время моргания.
    //
    // Числа не выбраны здесь: §9б спеки называет их прямо — «лист выбора, доска: снизу
    // `defaultSpatial`, подложка `defaultEffects`». Первая редакция взяла `defaultEffects`
    // на оба и получила ровно то, что владелец увидел на телефоне.
    val fade = motionSpec<Float>(MafiaSpring.DEFAULT_EFFECTS)
    val slide = motionSpec<IntOffset>(MafiaSpring.DEFAULT_SPATIAL)
    val topInset = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()

    // Подложка гасит то, что осталось видно, и **закрывает лист касанием**: полоска экрана
    // над ним — самая близкая к большому пальцу цель, когда лист уже не нужен.
    AnimatedVisibility(visible = visible, enter = fadeIn(fade), exit = fadeOut(fade)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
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
    }

    AnimatedVisibility(
        visible = visible,
        modifier = Modifier.align(Alignment.BottomCenter),
        // Полная высота собственного роста: лист приезжает из-за нижнего края, а не
        // проявляется на месте. Проявление на месте читалось бы как смена экрана — то самое,
        // чем доска была до этой правки.
        enter = slideInVertically(animationSpec = slide) { if (reduced) 0 else it },
        exit = slideOutVertically(animationSpec = slide) { if (reduced) 0 else it },
    ) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(top = topInset + peek)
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
