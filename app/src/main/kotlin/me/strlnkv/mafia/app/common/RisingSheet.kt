package me.strlnkv.mafia.app.common

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaSpring
import me.strlnkv.mafia.app.theme.motionSpec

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
 * **Медленно и без отдачи** (§9б): 498 мс по замеру на устройстве, критическое
 * затухание. Первая редакция ехала
 * за 212 мс и читалась срезом с размазанным кадром; вторая — за 412 с перелётом в полтора
 * процента, и перелёт на поверхности такого размера читался не массой, а незакрытой дверью.
 *
 * **Едет слой, а не композиция.** Сдвиг живёт в `graphicsLayer`: содержимое листа собирается
 * один раз и дальше только переезжает.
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
    val scope = rememberCoroutineScope()
    val topInset = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()

    // **Медленно и без отдачи** (§9б). Лист почти в рост экрана, и отдача в конце читается
    // на нём не как масса, а как незакрытая дверь, которую ещё дёрнуло: у поверхности такого
    // размера полтора процента перелёта — это добрых десять dp хода в обратную сторону.
    //
    // Пружина седьмая, вне шести схемы: все три её пружины без перелёта быстрее четырёхсот
    // миллисекунд, а листу нужно медленнее. Жёсткость выбрана замером: боковая панель
    // Google Календаря на этом телефоне открывается за 457 мс, лист едет около 480.
    val rise = motionSpec(MafiaSpring.SLOW_SETTLE, visibilityThreshold = SUBPIXEL)

    // **Доля пути, а не пиксели**: рост листа знает только раскладка, и держать его вторым
    // числом значило бы мерить дважды. Ноль — лист на месте, единица — за нижним краем.
    val shift = remember { Animatable(1f) }
    var height by remember { mutableIntStateOf(0) }
    var present by remember { mutableStateOf(false) }

    val haptics = LocalHapticFeedback.current
    LaunchedEffect(visible) {
        if (visible) {
            present = true
            shift.animateTo(0f, rise)
            // Лист доехал — короткая отдача, как у жеста, дошедшего до конца (MOTION_SPEC A14).
            haptics.performHapticFeedback(HapticFeedbackType.GestureEnd)
        } else if (present) {
            shift.animateTo(1f, rise)
            present = false
        }
    }

    /** Палец тянет лист: доля пути прибавляется мгновенно, без пружины. */
    fun drag(deltaPx: Float): Float {
        if (height <= 0) return 0f
        val was = shift.value
        val now = (was + deltaPx / height).coerceIn(0f, 1f)
        // Порог закрытия пройден в любую сторону — отдача: палец узнаёт, что отпускать можно (A14).
        if ((was > DISMISS_AT) != (now > DISMISS_AT)) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
        scope.launch { shift.snapTo(now) }
        return (now - was) * height
    }

    /**
     * Палец отпущен — **лист решает по броску, а не только по пути.**
     *
     * Быстрый бросок вниз закрывает доску, даже если она сдвинулась на палец: жест уже
     * сказал, чего хотели, и заставлять дотягивать до середины значит спорить с рукой.
     * Медленное перетаскивание закрывает по расстоянию. Всё остальное возвращается на место
     * той же пружиной, которой приезжало, — лист не имеет права остаться между.
     */
    fun release(velocityPxPerSec: Float) {
        val flung = velocityPxPerSec > with(density) { FLING_TO_DISMISS.toPx() }
        val dragged = shift.value > DISMISS_AT
        scope.launch {
            if (flung || dragged) {
                shift.animateTo(1f, rise)
                present = false
                onDismiss()
            } else {
                shift.animateTo(0f, rise)
            }
        }
    }

    // **Список внутри листа тянет сам себя, пока ему есть куда.** Это и есть вся разница
    // между «лист со списком» и «список, который таскают за собой»: палец, ведущий вниз
    // посреди прокрутки, обязан прокручивать, а дойдя до верха — потянуть лист. Обратный
    // порядок (лист первым) отнимал бы у списка первый же жест.
    // Жест «назад» ведёт лист за пальцем, как и палец на ручке: лист опускается до трети
    // хода, отпущенный — уезжает, отменённый — возвращается той же пружиной
    // (MOTION_SPEC A11). Обработчик стоит позже общего в `MafiaApp` и потому берёт жест
    // на себя, пока лист виден; кнопка «назад» без жеста закрывает лист как прежде.
    PredictiveBackHandler(enabled = present && visible) { events ->
        try {
            events.collect { event -> shift.snapTo(event.progress * BACK_FOLLOW) }
            shift.animateTo(1f, rise)
            present = false
            onDismiss()
        } catch (cancelled: CancellationException) {
            shift.animateTo(0f, rise)
        }
    }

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
        // Прозрачность идёт за пальцем, а не за своей пружиной: пока лист тянут, подложка
        // обязана светлеть вместе с ним, иначе жест выглядит как движение поверх неподвижного.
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
                    // **Прилегающий лист меняет рост плавно.** Высота у него равна высоте
                    // содержимого, а содержимое меняется под пальцем: журнал ночи переключает
                    // сегменты «Ночь · Голоса · Все места», и списки у них разной длины.
                    // Без перехода лист прыгал скачком — кадр, в котором окно стало другим,
                    // читался не как «список сменился», а как «экран подменили».
                    //
                    // Пружина пространственная: здесь **едет край листа**, то есть вещь,
                    // и оседать он обязан так же, как всё, что двигается.
                    if (hugContent) {
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = ceiling)
                            .animateContentSize(motionSpec(MafiaSpring.DEFAULT_SPATIAL))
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

/** Насколько лист опускается за полным жестом «назад»: до порога закрытия, не дальше. */
private const val BACK_FOLLOW = DISMISS_AT

/** Бросок, после которого лист уезжает независимо от пройденного пути. */
private val FLING_TO_DISMISS = 600.dp

/**
 * Порог, ближе которого движение считается доехавшим, — **доля меньше пикселя**.
 *
 * Одна четырёхтысячная: лист ниже четырёх тысяч точек на любом телефоне, значит порог меньше
 * точки и остановка не видна.
 *
 * **Умолчание Compose — сотая, и для доли пути это процент высоты листа.** Замер лога кадров:
 * последний нарисованный кадр стоял на доле 0.0110 — двадцать семь точек до места, — а
 * следующий показывал ноль. Ровно тот прыжок в конце, который видел владелец.
 *
 * **Задавать его надо у пружины, а не у `Animatable`.** Первая правка поставила порог
 * конструктору `Animatable`, замер показал ту же сотую: спецификация пружины несёт свой
 * порог, и при вызове `animateTo` выигрывает он. Порог у `Animatable` не сработал молча —
 * ни ошибки, ни предупреждения, и на неподвижном кадре разницы нет.
 *
 * Числа таблицы пружин и то, что видно на экране, из-за порога расходятся: таблица считает
 * успокоение до 0.2 %, Compose останавливает пружину по своему.
 */
private const val SUBPIXEL = 1f / 4000f
