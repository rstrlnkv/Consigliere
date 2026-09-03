package me.strlnkv.mafia.app.common

import androidx.compose.foundation.background
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.motionSpec
import me.strlnkv.mafia.app.theme.MafiaSpring

/**
 * Лист, поднимающийся снизу поверх экрана, который его позвал.
 *
 * **Слой, а не экран.** Доску ведущий вызывает и убирает по нескольку раз за ночь, и всё это
 * время мастер ночи стоит за ней: полоска экрана над листом — не украшение, а ответ
 * на «куда я вернусь». Пока доска подменяла экран целиком, возврат был предположением.
 *
 * **Поверхность доходит до нижнего края экрана** (§7б, тот же довод, что был у верхнего):
 * лист, отступивший вместе с фоном, оставил бы под собой полосу `ground`, а сразу над ней
 * свою поверхность — шов. Поэтому фон рисуется до края, а по инсетам отступает
 * **содержимое** листа.
 *
 * **Появляется и уходит кадром**: движения в приложении нет (решение владельца, §9).
 * Под пальцем лист всё же едет — за пальцем, и сдвиг живёт в `graphicsLayer`: содержимое
 * собирается один раз, а не пересобирается каждый кадр перетаскивания.
 *
 * @param peek сколько экрана под ним остаётся видно **под полосами системы**, а не от края:
 *   полоска, съеденная часами, ничего ведущему не показывает.
 * @param hugContent лист встаёт по высоте содержимого, а не в рост экрана.
 *
 *   Умолчание — `false`, и это не робость: лист постоянной высоты обещает постоянное
 *   расстояние от пальца до первой строки, и справочнику, который открывают ради одного
 *   ответа, это дороже плотности. Прилегать по содержимому имеет смысл там, где содержимое
 *   и есть ответ, а его мало: журнал ночи на 428 × 932 кончается на 546 dp, и 373 dp пустоты
 *   под ним ведущий читал как «дальше что-то есть, но не прогружается».
 *
 *   Потолок высоты при этом остаётся: лист, доросший до верхнего края, съел бы [peek],
 *   то есть единственный ответ на «куда я вернусь».
 */
@Composable
fun BoxScope.RisingSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    peek: Dp = SHEET_PEEK,
    hugContent: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalMafiaColors.current
    val density = LocalDensity.current
    val topInset = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()

    // **Доля пути, а не пиксели**: рост листа знает только раскладка, и держать его вторым
    // числом значило бы мерить дважды. Ноль — лист на месте, единица — за нижним краем.
    // Приезд и уход — пружиной `SLOW_SETTLE` (A11): лист большой, и на нём одном перелёт
    // читается массой, а не отдачей. Под пальцем пружины нет вовсе — доля пути прибавляется
    // мгновенно, иначе лист отставал бы от руки.
    val shift = remember { Animatable(1f) }
    val rise: AnimationSpec<Float> = motionSpec(MafiaSpring.SLOW_SETTLE, VISIBILITY_THRESHOLD)
    val scope = rememberCoroutineScope()
    var height by remember { mutableIntStateOf(0) }
    var present by remember { mutableStateOf(false) }

    LaunchedEffect(visible) {
        if (visible) {
            present = true
            shift.animateTo(0f, rise)
        } else if (present) {
            shift.animateTo(1f, rise)
            present = false
        }
    }

    /** Палец тянет лист: доля пути прибавляется мгновенно. */
    fun drag(deltaPx: Float): Float {
        if (height <= 0) return 0f
        val was = shift.value
        val now = (was + deltaPx / height).coerceIn(0f, 1f)
        scope.launch { shift.snapTo(now) }
        return (now - was) * height
    }

    /**
     * Палец отпущен — **лист решает по броску, а не только по пути.**
     *
     * Быстрый бросок вниз закрывает доску, даже если она сдвинулась на палец: жест уже
     * сказал, чего хотели, и заставлять дотягивать до середины значит спорить с рукой.
     * Медленное перетаскивание закрывает по расстоянию. Всё остальное встаёт на место —
     * лист не имеет права остаться между.
     */
    fun release(velocityPxPerSec: Float) {
        val flung = velocityPxPerSec > with(density) { FLING_TO_DISMISS.toPx() }
        val dragged = shift.value > DISMISS_AT
        if (flung || dragged) {
            scope.launch {
                shift.animateTo(1f, rise)
                present = false
                onDismiss()
            }
        } else {
            scope.launch { shift.animateTo(0f, rise) }
        }
    }

    // **Список внутри листа тянет сам себя, пока ему есть куда.** Это и есть вся разница
    // между «лист со списком» и «список, который таскают за собой»: палец, ведущий вниз
    // посреди прокрутки, обязан прокручивать, а дойдя до верха — потянуть лист. Обратный
    // порядок (лист первым) отнимал бы у списка первый же жест.
    val nested = remember(height) {
        object : NestedScrollConnection {
            // Тянут вверх, а лист уже сдвинут: сперва возвращается лист, потом едет список.
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
                if (available.y < 0 && shift.value > 0f) Offset(0f, drag(available.y)) else Offset.Zero

            // Список докрутился до края и отдал остаток — этим остатком тянут лист.
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset = if (available.y > 0) Offset(0f, drag(available.y)) else Offset.Zero

            // Бросок достаётся листу, только если он уже сдвинут: иначе бросок принадлежит списку.
            override suspend fun onPreFling(available: Velocity): Velocity =
                if (shift.value > 0f) {
                    release(available.y)
                    available
                } else {
                    Velocity.Zero
                }
        }
    }

    if (present) {
        // Подложка гасит то, что осталось видно, и **закрывает лист касанием**: полоска
        // экрана над ним — самая близкая к большому пальцу цель, когда лист уже не нужен.
        //
        // Прозрачность идёт за пальцем: пока лист тянут, подложка светлеет вместе с ним,
        // иначе жест выглядит как движение поверх неподвижного.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = (1f - shift.value) * SCRIM_ALPHA }
                .background(colors.shield)
                // Без ряби и без морфа: подложка не кнопка, а место, где лист кончается.
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                    onClickLabel = "Закрыть доску",
                )
                .semantics { contentDescription = "Закрыть доску" },
        )

        // Потолок берётся из окна, а не из размеров устройства: конфигурация на части
        // устройств меряет экран без системных полос, и лист промахивался бы мимо полоски
        // ровно на них. Тот же довод, которым живёт проверка `SystemBarsTest`.
        val ceiling = with(density) { LocalWindowInfo.current.containerSize.height.toDp() } - topInset - peek

        Column(
            modifier = modifier
                .align(Alignment.BottomCenter)
                .then(
                    // **Прилегающий лист растёт по содержимому.** Журнал ночи переключает
                    // сегменты «Ночь · Голоса · Все места», и списки у них разной длины —
                    // высота листа идёт за ними, но не выше потолка.
                    if (hugContent) {
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = ceiling)
                    } else {
                        Modifier.fillMaxSize().padding(top = topInset + peek)
                    }
                )
                .onSizeChanged { height = it.height }
                .graphicsLayer { translationY = shift.value * size.height }
                .clip(SHEET_SHAPE)
                .background(colors.raised)
                .nestedScroll(nested)
                // **Жест на всём листе, а не на одной ручке.** Список внутри выигрывает
                // сам: он глубже в дереве, и жест над ним достаётся ему. Пока перетаскивание
                // висело только на ручке, шапка листа — заголовок,
                // переключатель сегментов — пальцу не отвечала вовсе, хотя это добрая треть
                // его высоты. Проверено на телефоне: свайп из списка закрывал, из шапки нет.
                .draggable(
                    state = rememberDraggableState { delta -> drag(delta) },
                    orientation = Orientation.Vertical,
                    onDragStopped = { velocity -> release(velocity) },
                ),
        ) {
            DragHandle()
            content()
        }
    }
}

/**
 * Полоска над содержимым — **обещание, а не ручка**.
 *
 * Тянуть можно за весь лист, и жест висит на нём, а не здесь. Но свайп невидим: лист без
 * этой полоски выглядит экраном, который просто приехал снизу. Полоска говорит «меня можно
 * стянуть» единственным способом, каким об этом можно сказать молча.
 *
 * Своя цель касания ей поэтому не нужна, а высота ряда нужна: четыре dp рисунка без воздуха
 * вокруг читались бы царапиной на краю, а не ручкой.
 */
@Composable
private fun DragHandle() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(HANDLE_ROW)
            .semantics { contentDescription = "Потяни лист вниз, чтобы закрыть доску" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = HANDLE_WIDTH, height = HANDLE_HEIGHT)
                .background(LocalMafiaColors.current.border, RoundedCornerShape(HANDLE_HEIGHT / 2)),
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

/**
 * Ряд полоски — **воздух вокруг рисунка, а не цель касания**.
 *
 * Тянут весь лист, а не ручку: жест висит на `Column` листа, и полоске остаётся сказать,
 * что лист тянется. Целью касания она была первую редакцию, и стоила 48 dp — целую ступень
 * `TOUCH` — над предупреждением, которое обязано быть первым, что видит глаз.
 *
 * Тридцать два — ступень XS, тот же рост, которым живёт знак счётчика: самая мелкая мера
 * приложения, у которой есть имя.
 */
private val HANDLE_ROW = MafiaButtonSize.XS.height

private val HANDLE_WIDTH = 32.dp
private val HANDLE_HEIGHT = 4.dp

/**
 * Доля пути, после которой отпущенный лист уезжает, а не возвращается.
 *
 * Треть, а не половина: лист тянут вниз большим пальцем от верха экрана, и дотянуть его
 * до середины — это перехват телефона. Половина была бы честной для листа, который тащат
 * мышью.
 */
private const val DISMISS_AT = 0.33f

/** Бросок, после которого лист уезжает независимо от пройденного пути. */
private val FLING_TO_DISMISS = 600.dp

/** Порог видимости доли пути: 1/4000 высоты листа — меньше половины точки на 120 Гц. */
private const val VISIBILITY_THRESHOLD = 1f / 4000f
