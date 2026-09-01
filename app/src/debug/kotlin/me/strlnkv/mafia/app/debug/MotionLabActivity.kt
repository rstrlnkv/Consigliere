package me.strlnkv.mafia.app.debug

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.LocalReduceMotion
import me.strlnkv.mafia.app.theme.MafiaMotionSteps
import me.strlnkv.mafia.app.theme.MafiaSpring
import me.strlnkv.mafia.app.theme.MafiaTheme
import me.strlnkv.mafia.app.theme.MafiaType

/**
 * «Motion Lab» — стенд движений из `MOTION_SPEC.md`, каждое отдельно, с подписью и ползунком.
 *
 * Живёт только в `src/debug`: в release этого класса нет, и манифест его не объявляет.
 * Основного дерева не трогает — берёт у него тему, пружины и цвета, и ничего в него не кладёт.
 *
 * Ползунок один на весь стенд и двигает **жёсткость пружины**, а не длительность: у пружин
 * длительности нет, она вычисляется. Подпись у каждого движения показывает, во сколько
 * миллисекунд пружина успокаивается при текущем положении ползунка (до 0.2 % от цели,
 * тем же критерием, что таблица в `Motion.kt`). Тумблер «как при выключенных анимациях»
 * подменяет все пружины на `snap()` — так стенд показывает, что увидит ведущий с включённым
 * «Убрать анимации»; системная настройка делает то же сама, через `LocalReduceMotion`.
 */
class MotionLabActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent {
            MafiaTheme {
                MotionLab()
            }
        }
    }
}

/** Пружины стенда: те же семь, что у приложения, умноженные на ползунок — или `snap()`. */
class LabMotion(val factor: Float, val snap: Boolean) {

    fun <T> spec(spring: MafiaSpring, visibilityThreshold: T? = null): FiniteAnimationSpec<T> =
        if (snap) {
            snap()
        } else {
            spring(
                dampingRatio = spring.dampingRatio,
                stiffness = spring.stiffness * factor,
                visibilityThreshold = visibilityThreshold,
            )
        }

    fun settleMs(spring: MafiaSpring): Int =
        if (snap) 0 else settleMillis(spring.dampingRatio, spring.stiffness * factor)

    fun caption(vararg springs: MafiaSpring): String = springs.joinToString(" · ") { s ->
        "${s.name.lowercase()} ζ=${s.dampingRatio} k=${(s.stiffness * factor).toInt()} → ${settleMs(s)} мс"
    }
}

val LocalLabMotion = staticCompositionLocalOf { LabMotion(1f, false) }

/**
 * Через сколько миллисекунд пружина (масса 1) с этими ζ и k успокаивается до 0.2 % от цели —
 * тот же критерий, что у таблицы в `Motion.kt`. Считается численно, шагом в миллисекунду:
 * формула для недодемпфированной пружины врёт на перелётах, а численно ошибиться негде.
 */
fun settleMillis(dampingRatio: Float, stiffness: Float): Int {
    val k = stiffness.toDouble()
    val c = 2.0 * dampingRatio * sqrt(k)
    var x = 1.0
    var v = 0.0
    val dt = 0.0005
    var lastOutside = 0.0
    var t = 0.0
    while (t < 5.0) {
        val a = -k * x - c * v
        v += a * dt
        x += v * dt
        t += dt
        if (abs(x) > 0.002) lastOutside = t
    }
    return (lastOutside * 1000).toInt()
}

@Composable
fun MotionLab() {
    var factor by remember { mutableFloatStateOf(1f) }
    var forceSnap by remember { mutableStateOf(false) }
    val systemReduced = LocalReduceMotion.current
    val lab = remember(factor, forceSnap, systemReduced) { LabMotion(factor, forceSnap || systemReduced) }
    val colors = LocalMafiaColors.current

    CompositionLocalProvider(LocalLabMotion provides lab) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 16.dp),
            ) {
                Text(text = "Motion Lab", style = MafiaType.cue, color = colors.text)
                Text(
                    text = "Каждое движение из MOTION_SPEC.md отдельно. Ползунок двигает жёсткость " +
                        "всех пружин; подпись у карточки — время успокоения при этом положении.",
                    style = MafiaType.note,
                    color = colors.textDim,
                    modifier = Modifier.padding(top = 4.dp),
                )

                Text(
                    text = "Скорость ×${"%.2f".format(factor)}  (жёсткость пружин)",
                    style = MafiaType.label,
                    color = colors.text,
                    modifier = Modifier.padding(top = 16.dp),
                )
                Slider(
                    value = factor,
                    onValueChange = { factor = it },
                    valueRange = 0.1f..4f,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = forceSnap, onCheckedChange = { forceSnap = it })
                    Text(
                        text = if (systemReduced) {
                            "Система: анимации выключены — всё мгновенно"
                        } else {
                            "Как при выключенных анимациях (snap)"
                        },
                        style = MafiaType.note,
                        color = colors.textDim,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }

                ScreenTransitionDemo()
                PredictiveBackDemo()
                PhaseDemo()
                ListItemsDemo()
                StatusDemo()
                VoteVerdictDemo()
                TimerDemo()
                DialogDemo()
                SnackbarDemo()
                SheetDemo()
                DebriefDemo()
                WinnerDemo()
                PressMorphDemo()
                HapticsDemo()
                Spacer(modifier = Modifier.height(48.dp))
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Общие детали стенда
// ---------------------------------------------------------------------------------------------

/**
 * `AnimatedVisibility` без неявных областей: у `Column` и `Box` есть свои перегрузки с
 * `@LayoutScopeMarker`, и вложенный вызов компилятор отказывается разрешать. Здесь областей нет.
 */
@Composable
private fun Appear(
    visible: Boolean,
    enter: EnterTransition,
    exit: ExitTransition = fadeOut(snap()),
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(visible = visible, modifier = modifier, enter = enter, exit = exit) { content() }
}

@Composable
private fun LabCard(
    id: String,
    title: String,
    what: String,
    springs: List<MafiaSpring>,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = LocalMafiaColors.current
    val lab = LocalLabMotion.current
    Column(modifier = Modifier.padding(top = 28.dp)) {
        Text(text = "$id · $title", style = MafiaType.label, color = colors.text)
        Text(text = what, style = MafiaType.note, color = colors.textDim, modifier = Modifier.padding(top = 2.dp))
        Text(
            text = if (springs.isEmpty()) "без пружины: 0 мс" else lab.caption(*springs.toTypedArray()),
            style = MafiaType.micro,
            color = colors.factionNeutral,
            modifier = Modifier.padding(top = 4.dp),
        )
        Box(
            modifier = Modifier
                .padding(top = 8.dp)
                .fillMaxWidth()
                .border(1.dp, colors.hairline, RoundedCornerShape(12.dp))
                .clip(RoundedCornerShape(12.dp)),
            content = content,
        )
    }
}

@Composable
private fun LabButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalMafiaColors.current
    Text(
        text = label,
        style = MafiaType.label,
        color = colors.text,
        modifier = modifier
            .border(1.dp, colors.border, RoundedCornerShape(10.dp))
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    )
}

@Composable
private fun FakeScreen(title: String, lines: Int, modifier: Modifier = Modifier) {
    val colors = LocalMafiaColors.current
    Column(modifier = modifier.fillMaxWidth().padding(16.dp)) {
        Text(text = title, style = MafiaType.question, color = colors.text)
        repeat(lines) { i ->
            Text(
                text = "Строка ${i + 1}",
                style = MafiaType.body,
                color = colors.textDim,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

private val AXIS_SHIFT = 30.dp
private val PHASE_LIFT = 8.dp

private enum class LabMotionKind { FORWARD, BACKWARD, PHASE, INTO_DARK }

/** Копия `transitionFor` из основного дерева, но с пружинами стенда — чтобы слушался ползунок. */
private fun AnimatedContentTransitionScope<*>.labTransition(
    kind: LabMotionKind,
    density: Density,
    lab: LabMotion,
): ContentTransform {
    val fade: FiniteAnimationSpec<Float> = lab.spec(MafiaSpring.DEFAULT_EFFECTS)
    val move: FiniteAnimationSpec<IntOffset> = lab.spec(MafiaSpring.DEFAULT_SPATIAL)
    return when (kind) {
        LabMotionKind.INTO_DARK -> fadeIn(fade) togetherWith fadeOut(fade)
        LabMotionKind.PHASE -> {
            val lift = with(density) { PHASE_LIFT.roundToPx() }
            slideInVertically(move) { lift } + fadeIn(fade) togetherWith fadeOut(fade)
        }
        LabMotionKind.FORWARD, LabMotionKind.BACKWARD -> {
            val shift = with(density) { AXIS_SHIFT.roundToPx() }
            val from = if (kind == LabMotionKind.FORWARD) shift else -shift
            slideInHorizontally(move) { from } + fadeIn(fade) togetherWith fadeOut(fade)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// A1. Переход между экранами
// ---------------------------------------------------------------------------------------------

@Composable
private fun ScreenTransitionDemo() {
    var screen by remember { mutableIntStateOf(0) }
    var kind by remember { mutableStateOf(LabMotionKind.FORWARD) }
    val density = LocalDensity.current
    val lab = LocalLabMotion.current

    LabCard(
        id = "A1",
        title = "Переход между экранами",
        what = "Общая ось X, сдвиг 30 dp плюс кроссфейд. Уходящий не сдвигается — только гаснет.",
        springs = listOf(MafiaSpring.DEFAULT_SPATIAL, MafiaSpring.DEFAULT_EFFECTS),
    ) {
        Column {
            Box(modifier = Modifier.fillMaxWidth().height(150.dp)) {
                AnimatedContent(
                    targetState = screen,
                    transitionSpec = { labTransition(kind, density, lab).using(SizeTransform(clip = false)) },
                    label = "lab-screen",
                ) { s -> FakeScreen(if (s % 2 == 0) "Главный" else "Игроки", lines = 3) }
            }
            Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LabButton("Вперёд", onClick = { kind = LabMotionKind.FORWARD; screen++ })
                LabButton("Назад", onClick = { kind = LabMotionKind.BACKWARD; screen++ })
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// A2. Жест «назад» с предпросмотром
// ---------------------------------------------------------------------------------------------

@Composable
private fun PredictiveBackDemo() {
    val lab = LocalLabMotion.current
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    var armed by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val shiftPx = with(density) { AXIS_SHIFT.toPx() }

    // Настоящий жест: пока стенд «взведён», системный «назад» ведёт карточку за пальцем,
    // отпущенный — доводит до конца, отменённый — возвращает пружиной.
    PredictiveBackHandler(enabled = armed) { events ->
        try {
            events.collect { event -> progress.snapTo(event.progress) }
            progress.animateTo(1f, lab.spec(MafiaSpring.DEFAULT_SPATIAL))
            armed = false
            progress.snapTo(0f)
        } catch (cancelled: CancellationException) {
            progress.animateTo(0f, lab.spec(MafiaSpring.DEFAULT_SPATIAL))
        }
    }

    LabCard(
        id = "A2",
        title = "Жест «назад» с предпросмотром",
        what = "Уходящий экран следует за пальцем по оси X и гаснет; отпустил раньше порога — " +
            "возвращается пружиной. Взведи и потяни от края, или двигай ползунок.",
        springs = listOf(MafiaSpring.DEFAULT_SPATIAL),
    ) {
        Column {
            Box(modifier = Modifier.fillMaxWidth().height(150.dp)) {
                FakeScreen("Главный", lines = 3, modifier = Modifier.alpha(0.4f + 0.6f * progress.value))
                FakeScreen(
                    "Игроки",
                    lines = 3,
                    modifier = Modifier
                        .graphicsLayer {
                            translationX = shiftPx * progress.value
                            alpha = 1f - progress.value
                        }
                        .background(MaterialTheme.colorScheme.background),
                )
            }
            Slider(
                value = progress.value,
                onValueChange = { v -> scope.launch { progress.snapTo(v) } },
                onValueChangeFinished = {
                    scope.launch {
                        val target = if (progress.value > 0.5f) 1f else 0f
                        progress.animateTo(target, lab.spec(MafiaSpring.DEFAULT_SPATIAL))
                        if (target == 1f) progress.snapTo(0f)
                    }
                },
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LabButton(if (armed) "Взведено — потяни назад" else "Взвести жест", onClick = { armed = !armed })
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// A3. Смена фазы и «гасят лампы»
// ---------------------------------------------------------------------------------------------

@Composable
private fun PhaseDemo() {
    var phase by remember { mutableIntStateOf(0) }
    var kind by remember { mutableStateOf(LabMotionKind.PHASE) }
    val density = LocalDensity.current
    val lab = LocalLabMotion.current
    val names = listOf("Ночь 1", "Разбор", "День 1", "Голосование")

    LabCard(
        id = "A3",
        title = "Смена фазы · вход в партию",
        what = "Фаза: подъём на 8 dp плюс кроссфейд, назад не отматывается. Вход в партию: " +
            "чистый кроссфейд через фон — момент, когда гасят лампы.",
        springs = listOf(MafiaSpring.DEFAULT_SPATIAL, MafiaSpring.DEFAULT_EFFECTS),
    ) {
        Column {
            Box(modifier = Modifier.fillMaxWidth().height(150.dp)) {
                AnimatedContent(
                    targetState = phase,
                    transitionSpec = { labTransition(kind, density, lab).using(SizeTransform(clip = false)) },
                    label = "lab-phase",
                ) { p -> FakeScreen(names[p % names.size], lines = 3) }
            }
            Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LabButton("Следующая фаза", onClick = { kind = LabMotionKind.PHASE; phase++ })
                LabButton("Гасят лампы", onClick = { kind = LabMotionKind.INTO_DARK; phase++ })
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// A4. Добавление и удаление игрока
// ---------------------------------------------------------------------------------------------

@Composable
private fun ListItemsDemo() {
    val lab = LocalLabMotion.current
    val colors = LocalMafiaColors.current
    val names = listOf("Глеб", "Лена", "Марат", "Оля", "Саша", "Тимур", "Юля", "Вика", "Игорь")
    var next by remember { mutableIntStateOf(4) }
    var players by remember { mutableStateOf((0 until 4).map { it to names[it] }) }

    LabCard(
        id = "A4",
        title = "Добавление и удаление игрока",
        what = "Новая строка проявляется, соседи съезжаются пружиной; удалённая гаснет быстрее, чем " +
            "появляется. Ключи строк обязательны — иначе animateItem не знает, кто куда поехал.",
        springs = listOf(MafiaSpring.DEFAULT_EFFECTS, MafiaSpring.DEFAULT_SPATIAL, MafiaSpring.FAST_EFFECTS),
    ) {
        Column {
            LazyColumn(modifier = Modifier.fillMaxWidth().height(200.dp)) {
                items(players, key = { it.first }) { (_, name) ->
                    Text(
                        text = name,
                        style = MafiaType.body,
                        color = colors.text,
                        modifier = Modifier
                            .animateItem(
                                fadeInSpec = lab.spec(MafiaSpring.DEFAULT_EFFECTS),
                                placementSpec = lab.spec(MafiaSpring.DEFAULT_SPATIAL),
                                fadeOutSpec = lab.spec(MafiaSpring.FAST_EFFECTS),
                            )
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
            Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LabButton("Добавить", onClick = {
                    players = players + (next to names[next % names.size]); next++
                })
                LabButton("Удалить второго", onClick = {
                    if (players.size > 1) players = players.filterIndexed { i, _ -> i != 1 }
                })
                LabButton("Перемешать", onClick = { players = players.shuffled() })
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// A5. Статус игрока
// ---------------------------------------------------------------------------------------------

private enum class SeatStatus(val label: String) { ALIVE("жив"), KILLED("убит"), REMOVED("выбыл"), FOUL("фол") }

@Composable
private fun StatusDemo() {
    val lab = LocalLabMotion.current
    val colors = LocalMafiaColors.current
    var status by remember { mutableStateOf(SeatStatus.ALIVE) }
    var fouls by remember { mutableIntStateOf(0) }

    val ink by animateColorAsState(
        targetValue = when (status) {
            SeatStatus.ALIVE, SeatStatus.FOUL -> colors.text
            SeatStatus.KILLED, SeatStatus.REMOVED -> colors.textInert
        },
        animationSpec = lab.spec(MafiaSpring.DEFAULT_EFFECTS),
        label = "seat-ink",
    )
    val strike by animateFloatAsState(
        targetValue = if (status == SeatStatus.KILLED || status == SeatStatus.REMOVED) 1f else 0f,
        animationSpec = lab.spec(MafiaSpring.DEFAULT_EFFECTS),
        label = "seat-strike",
    )

    LabCard(
        id = "A5",
        title = "Статус игрока",
        what = "Плитка не двигается и не меняет форму: гаснут чернила и прочерк проходит по имени " +
            "эффектной пружиной. Счёт фолов проявляется. Выбор плитки — 0 мс, здесь его нет.",
        springs = listOf(MafiaSpring.DEFAULT_EFFECTS, MafiaSpring.FAST_EFFECTS),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .padding(16.dp)
                    .size(width = 120.dp, height = 72.dp)
                    .border(1.dp, colors.border, RoundedCornerShape(10.dp)),
            ) {
                Text(
                    text = "7",
                    style = MafiaType.micro,
                    color = ink,
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
                )
                Text(
                    text = "Марат",
                    style = MafiaType.label,
                    color = ink,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .drawBehind {
                            if (strike > 0f) {
                                drawLine(
                                    color = ink,
                                    start = Offset(0f, size.height / 2),
                                    end = Offset(size.width * strike, size.height / 2),
                                    strokeWidth = 2f,
                                )
                            }
                        },
                )
                Appear(
                    visible = fouls > 0,
                    enter = fadeIn(lab.spec(MafiaSpring.FAST_EFFECTS)),
                    exit = fadeOut(lab.spec(MafiaSpring.FAST_EFFECTS)),
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                ) {
                    Text(text = "фол ×$fouls", style = MafiaType.micro, color = colors.warn)
                }
            }
            Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SeatStatus.entries.forEach { s ->
                    LabButton(s.label, onClick = {
                        if (s == SeatStatus.FOUL) {
                            fouls++
                        } else {
                            status = s
                            if (s == SeatStatus.ALIVE) fouls = 0
                        }
                    })
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// A6. Голосование: счёт мгновенно, вердикт проявляется
// ---------------------------------------------------------------------------------------------

@Composable
private fun VoteVerdictDemo() {
    val lab = LocalLabMotion.current
    val colors = LocalMafiaColors.current
    var votes by remember { mutableIntStateOf(0) }
    var verdict by remember { mutableStateOf(false) }
    val density = LocalDensity.current

    LabCard(
        id = "A6",
        title = "Счёт голосов и вердикт",
        what = "Приращение счёта — 0 мс, цифра просто другая. Вердикт круга проявляется и " +
            "поднимается на 8 dp: это событие, а не число.",
        springs = listOf(MafiaSpring.DEFAULT_EFFECTS, MafiaSpring.DEFAULT_SPATIAL),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = "Глеб", style = MafiaType.body, color = colors.text, modifier = Modifier.weight(1f))
                Text(text = "$votes", style = MafiaType.count, color = colors.text)
            }
            Box(modifier = Modifier.height(36.dp).padding(top = 8.dp)) {
                Appear(
                    visible = verdict,
                    enter = fadeIn(lab.spec(MafiaSpring.DEFAULT_EFFECTS)) +
                        slideInVertically(lab.spec(MafiaSpring.DEFAULT_SPATIAL)) { with(density) { PHASE_LIFT.roundToPx() } },
                    exit = fadeOut(lab.spec(MafiaSpring.FAST_EFFECTS)),
                ) {
                    Text(text = "Уходит Глеб", style = MafiaType.question, color = colors.factionNeutral)
                }
            }
            Row(modifier = Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LabButton("+1", onClick = { votes++ })
                LabButton(if (verdict) "Скрыть вердикт" else "Вердикт", onClick = { verdict = !verdict })
                LabButton("Сброс", onClick = { votes = 0; verdict = false })
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// A7. Минута речи
// ---------------------------------------------------------------------------------------------

@Composable
private fun TimerDemo() {
    val lab = LocalLabMotion.current
    val colors = LocalMafiaColors.current
    val haptics = LocalHapticFeedback.current
    var left by remember { mutableIntStateOf(15) }
    var running by remember { mutableStateOf(false) }

    LaunchedEffect(running) {
        while (running && left > 0) {
            delay(1000)
            left--
            if (left == 10) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            if (left == 0) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                running = false
            }
        }
    }
    val ink by animateColorAsState(
        targetValue = if (left <= 10 && left > 0) colors.warn else colors.text,
        animationSpec = lab.spec(MafiaSpring.DEFAULT_EFFECTS),
        label = "timer-ink",
    )

    LabCard(
        id = "A7",
        title = "Минута речи",
        what = "Цифры меняются мгновенно, никакого кольца. На десяти секундах цвет уходит в янтарь " +
            "эффектной пружиной и тикает отдача; на нуле — гонг (здесь — длинная отдача).",
        springs = listOf(MafiaSpring.DEFAULT_EFFECTS),
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text = "0:${"%02d".format(left)}", style = MafiaType.seatNumber, color = ink, modifier = Modifier.weight(1f))
            LabButton(if (running) "Стоп" else "Пуск с 0:15", onClick = {
                if (running) running = false else { left = 15; running = true }
            })
        }
    }
}

// ---------------------------------------------------------------------------------------------
// A8. Диалог подтверждения
// ---------------------------------------------------------------------------------------------

@Composable
private fun DialogDemo() {
    val lab = LocalLabMotion.current
    val colors = LocalMafiaColors.current
    var open by remember { mutableStateOf(false) }
    val density = LocalDensity.current

    LabCard(
        id = "A8",
        title = "Диалог подтверждения",
        what = "Проявление плюс подъём на 8 dp, подложка темнеет вместе с ним. Уход — только гаснет, " +
            "быстрее входа: ведущий уже решил и ждёт экран.",
        springs = listOf(MafiaSpring.DEFAULT_EFFECTS, MafiaSpring.DEFAULT_SPATIAL, MafiaSpring.FAST_EFFECTS),
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(170.dp)) {
            FakeScreen("Игроки", lines = 3)
            LabButton("Удалить игрока", onClick = { open = true }, modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp))
            Appear(
                visible = open,
                enter = fadeIn(lab.spec(MafiaSpring.DEFAULT_EFFECTS)),
                exit = fadeOut(lab.spec(MafiaSpring.FAST_EFFECTS)),
            ) {
                Box(modifier = Modifier.fillMaxSize().background(colors.shield.copy(alpha = 0.6f)))
            }
            Appear(
                visible = open,
                enter = fadeIn(lab.spec(MafiaSpring.DEFAULT_EFFECTS)) +
                    slideInVertically(lab.spec(MafiaSpring.DEFAULT_SPATIAL)) { with(density) { PHASE_LIFT.roundToPx() } },
                exit = fadeOut(lab.spec(MafiaSpring.FAST_EFFECTS)),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Column(
                    modifier = Modifier
                        .padding(24.dp)
                        .background(colors.raised, RoundedCornerShape(16.dp))
                        .padding(16.dp),
                ) {
                    Text(text = "Удалить Марата из клуба?", style = MafiaType.body, color = colors.text)
                    Row(modifier = Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LabButton("Отмена", onClick = { open = false })
                        LabButton("Удалить", onClick = { open = false })
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// A9. Снекбар
// ---------------------------------------------------------------------------------------------

@Composable
private fun SnackbarDemo() {
    val lab = LocalLabMotion.current
    val colors = LocalMafiaColors.current
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(shown) { if (shown) { delay(2500); shown = false } }

    LabCard(
        id = "A9",
        title = "Снекбар",
        what = "Въезжает снизу, от края экрана, и проявляется; уходит — гаснет. Появляется там, откуда " +
            "его можно смахнуть.",
        springs = listOf(MafiaSpring.DEFAULT_SPATIAL, MafiaSpring.DEFAULT_EFFECTS, MafiaSpring.FAST_EFFECTS),
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(150.dp)) {
            FakeScreen("Архив", lines = 2)
            LabButton("Удалить партию", onClick = { shown = true }, modifier = Modifier.align(Alignment.TopEnd).padding(12.dp))
            Appear(
                visible = shown,
                enter = slideInVertically(lab.spec(MafiaSpring.DEFAULT_SPATIAL)) { it } + fadeIn(lab.spec(MafiaSpring.DEFAULT_EFFECTS)),
                exit = fadeOut(lab.spec(MafiaSpring.FAST_EFFECTS)),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Row(
                    modifier = Modifier
                        .padding(12.dp)
                        .fillMaxWidth()
                        .background(colors.raised, RoundedCornerShape(10.dp))
                        .border(1.dp, colors.hairline, RoundedCornerShape(10.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = "Партия удалена", style = MafiaType.body, color = colors.text, modifier = Modifier.weight(1f))
                    Text(text = "Вернуть", style = MafiaType.label, color = colors.factionNeutral, modifier = Modifier.clickable { shown = false })
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// A10. Лист снизу (доска, выбор)
// ---------------------------------------------------------------------------------------------

@Composable
private fun SheetDemo() {
    val lab = LocalLabMotion.current
    val colors = LocalMafiaColors.current
    val scope = rememberCoroutineScope()
    val shift = remember { Animatable(1f) }
    val haptics = LocalHapticFeedback.current

    LabCard(
        id = "A10",
        title = "Лист снизу — доска, лист выбора",
        what = "Едет слой, а не композиция: медленно и без отдачи (slowSettle), подложка следует " +
            "за листом, своей пружины у неё нет. Порог видимости — четырёхтысячная, чтобы не прыгать в конце.",
        springs = listOf(MafiaSpring.SLOW_SETTLE),
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(220.dp)) {
            FakeScreen("Ночь 2", lines = 3)
            LabButton(
                if (shift.value < 0.5f) "Закрыть доску" else "Доска",
                onClick = {
                    scope.launch {
                        val target = if (shift.value < 0.5f) 1f else 0f
                        shift.animateTo(target, lab.spec(MafiaSpring.SLOW_SETTLE, visibilityThreshold = 1f / 4000f))
                        if (target == 0f) haptics.performHapticFeedback(HapticFeedbackType.GestureEnd)
                    }
                },
                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = (1f - shift.value) * 0.6f }
                    .background(colors.shield),
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(160.dp)
                    .graphicsLayer { translationY = shift.value * size.height }
                    .background(colors.raised, RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                    .padding(16.dp),
            ) {
                Text(text = "Доска", style = MafiaType.question, color = colors.text)
                Text(text = "Блокировки → проверки → защита → выстрелы", style = MafiaType.note, color = colors.textDim, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// A11. Разбор ночи — секции по очереди
// ---------------------------------------------------------------------------------------------

@Composable
private fun DebriefDemo() {
    val lab = LocalLabMotion.current
    val colors = LocalMafiaColors.current
    var run by remember { mutableIntStateOf(0) }
    val sections = listOf("Блокировки", "Проверки", "Защита", "Выстрелы")

    LabCard(
        id = "A11",
        title = "Разбор ночи — лестница секций",
        what = "Секции проявляются по очереди с шагом ${MafiaMotionSteps.DEBRIEF_STEP_MS} мс и подъёмом " +
            "в сороковую высоты (≈2 dp): темп объявления вслух. При выключенных анимациях — все разом.",
        springs = listOf(MafiaSpring.DEFAULT_EFFECTS, MafiaSpring.DEFAULT_SPATIAL),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            sections.forEachIndexed { index, title ->
                key(run, index) {
                    var visible by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) {
                        if (!lab.snap) delay((index * MafiaMotionSteps.DEBRIEF_STEP_MS).toLong())
                        visible = true
                    }
                    Appear(
                        visible = visible,
                        enter = fadeIn(lab.spec(MafiaSpring.DEFAULT_EFFECTS)) +
                            slideInVertically(lab.spec(MafiaSpring.DEFAULT_SPATIAL)) { it / MafiaMotionSteps.DEBRIEF_RISE },
                    ) {
                        Column(modifier = Modifier.padding(bottom = 10.dp)) {
                            Text(text = title, style = MafiaType.label, color = colors.textDim)
                            Text(text = "Ночью город потерял Лену", style = MafiaType.body, color = colors.text)
                        }
                    }
                }
            }
            LabButton("Ещё раз", onClick = { run++ })
        }
    }
}

// ---------------------------------------------------------------------------------------------
// B1. Показ победителя
// ---------------------------------------------------------------------------------------------

@Composable
private fun WinnerDemo() {
    val lab = LocalLabMotion.current
    val colors = LocalMafiaColors.current
    var revealed by remember { mutableStateOf(false) }
    val appear by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = lab.spec(MafiaSpring.SLOW_EFFECTS),
        label = "lab-winner",
    )

    LabCard(
        id = "B1",
        title = "Показ победителя",
        what = "Единственное театральное движение: медленное проявление. Опционально — за настройкой; " +
            "без него победитель просто стоит на экране.",
        springs = listOf(MafiaSpring.SLOW_EFFECTS),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Column(modifier = Modifier.alpha(appear)) {
                Text(text = "Партия окончена", style = MafiaType.label, color = colors.textDim)
                Text(text = "Победили красные", style = MafiaType.result, color = colors.factionRed)
            }
            LabButton(if (revealed) "Скрыть" else "Показать", onClick = { revealed = !revealed }, modifier = Modifier.padding(top = 12.dp))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// A12. Морф формы кнопки под пальцем
// ---------------------------------------------------------------------------------------------

@Composable
private fun PressMorphDemo() {
    val lab = LocalLabMotion.current
    val colors = LocalMafiaColors.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val radius: Dp by animateDpAsState(
        targetValue = if (pressed) 16.dp else 28.dp,
        animationSpec = lab.spec(MafiaSpring.FAST_EFFECTS),
        label = "lab-morph",
    )

    LabCard(
        id = "A12",
        title = "Нажатие кнопки — морф формы",
        what = "Радиус 28 → 16 dp под пальцем и обратно, без волны и без света. Форма — не положение, " +
            "перелетать ей нечего: пружина эффектная.",
        springs = listOf(MafiaSpring.FAST_EFFECTS),
    ) {
        Box(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Дальше",
                style = MafiaType.label,
                color = colors.ground,
                modifier = Modifier
                    .clip(RoundedCornerShape(radius))
                    .background(colors.text)
                    .clickable(interactionSource = interaction, indication = null, onClick = {})
                    .padding(horizontal = 32.dp, vertical = 18.dp),
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// A13. Тактильная отдача
// ---------------------------------------------------------------------------------------------

@Composable
private fun HapticsDemo() {
    val haptics = LocalHapticFeedback.current
    val palette = listOf(
        "ContextClick — касание" to HapticFeedbackType.ContextClick,
        "LongPress — фол, роль" to HapticFeedbackType.LongPress,
        "Confirm — ночь сведена" to HapticFeedbackType.Confirm,
        "Reject — ход отвергнут" to HapticFeedbackType.Reject,
        "SegmentTick — ступень" to HapticFeedbackType.SegmentTick,
        "GestureThresholdActivate — порог листа" to HapticFeedbackType.GestureThresholdActivate,
        "GestureEnd — лист доехал" to HapticFeedbackType.GestureEnd,
    )

    LabCard(
        id = "A13",
        title = "Тактильная отдача",
        what = "Системные типы, не свои волны: одинаково с остальным телефоном. Не зависит от " +
            "«Убрать анимации» — отдача не движение.",
        springs = emptyList(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            palette.forEach { (label, type) ->
                LabButton(label, onClick = { haptics.performHapticFeedback(type) }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
