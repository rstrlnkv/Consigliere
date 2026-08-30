package me.strlnkv.mafia.app.deal

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import me.strlnkv.mafia.app.common.RoleGlyph
import me.strlnkv.mafia.app.common.SeatGrid
import me.strlnkv.mafia.app.common.SeatTile
import me.strlnkv.mafia.app.common.ShieldButton
import me.strlnkv.mafia.app.common.measuredTextHeight
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.engine.DealMode
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.SeatNo

/**
 * Единственный момент, когда приложение уходит из-под контроля ведущего (спека §6, момент 1).
 * `FLAG_SECURE` ставится на весь этот экран, а не только на карточку показа: снимок задачи
 * Android сохраняет последний нарисованный кадр окна целиком, и ручной режим тоже держит
 * состав против ролей на экране. Флаг снимается в `onDispose` — это тело выполняется при
 * уходе с экрана любым путём (кнопка «дальше», системное «назад», ширма его не считает,
 * потому что ширма не убирает `DealScreen` из композиции, и это правильно: экран остаётся
 * секретным, пока прикрыт, а не только пока виден).
 */
@Composable
fun DealScreen(
    state: DealUiState,
    catalog: RoleCatalog,
    onMarkSeat: (SeatNo) -> Unit,
    onNextRole: () -> Unit,
    onPreviousRole: () -> Unit,
    onMarkShown: (SeatNo) -> Unit,
    onAdvance: () -> Unit,
    onFinish: () -> Unit,
    onRaiseShield: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activity = LocalContext.current as? Activity
    DisposableEffect(activity) {
        val window = activity?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    Column(modifier = modifier.fillMaxSize().padding(24.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val title = if (state.mode == DealMode.MANUAL) "Ночь знакомства" else "Раздача ролей"
            Text(text = title, style = MafiaType.label, color = LocalMafiaColors.current.textDim, modifier = Modifier.weight(1f))
            ShieldButton(onRaise = onRaiseShield)
        }

        when (state.mode) {
            DealMode.MANUAL -> IntroNight(
                state = state,
                catalog = catalog,
                onMarkSeat = onMarkSeat,
                onNextRole = onNextRole,
                onPreviousRole = onPreviousRole,
                onFinish = onFinish,
            )
            DealMode.APP_DEALS -> AppDeal(
                state = state,
                catalog = catalog,
                onMarkShown = onMarkShown,
                onAdvance = onAdvance,
                onFinish = onFinish,
            )
        }
    }
}

/**
 * Ночь знакомства: не «место 1 — какая роль?», а «просыпается мафия — кто это?».
 * Порядок вопросов — порядок пробуждения, его считает модель у `NightPlanner`.
 *
 * Плотность та же, что у мастера ночи (спека §3): реплика роли крупно, под ней вопрос,
 * дальше та же `SeatGrid`, что на ночи и голосовании. Места, названные за прошлые роли,
 * стоят дырами: одно место — одна роль, и предлагать его снова незачем.
 */
@Composable
private fun IntroNight(
    state: DealUiState,
    catalog: RoleCatalog,
    onMarkSeat: (SeatNo) -> Unit,
    onNextRole: () -> Unit,
    onPreviousRole: () -> Unit,
    onFinish: () -> Unit,
) {
    val question = state.currentQuestion
    if (question == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Спрашивать не о ком", style = MafiaType.body, color = LocalMafiaColors.current.textDim)
        }
        return
    }

    val role = catalog.role(question.roleId)

    // Ширина нужна до раскладки: сколько рядов займёт реплика, зависит от неё, а слот обязан
    // быть посчитан раньше, чем сетка встанет на своё место. `maxWidth` здесь — это уже
    // ширина за вычетом полей экрана: 312 dp на нарисованных 360.
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        // Слот реплики закреплён по высоте — по той же причине, по какой всегда занято место
        // под строку отказа ниже: появившийся ряд сдвигает сетку под пальцем ведущего, и
        // следующий тап попадает не в то место. «Просыпается Мафия» на 360 dp встаёт в два ряда,
        // «Просыпается Дон» — в один, и без слота верх сетки ездил между шагами на 38 dp.
        //
        // Высота снимается замером, а не назначается числом: она зависит и от ширины экрана,
        // и от системного масштаба, и обе кривые приложению не принадлежат (§7).
        //
        // Меряется вся ночь знакомства разом, а не текущий шаг: список вопросов заморожен вместе
        // с составом на рассадке и за ночь не меняется, поэтому слот один и тот же на всех шагах.
        val cueSlot = IntroRhythm.cueSlot(
            roleName = role.name,
            otherRoles = state.questions.filter { it != question }.map { catalog.role(it.roleId).name },
        ) { text -> measuredTextHeight(measurer, density, MafiaType.cue, text, maxWidth) }

        Column(modifier = Modifier.fillMaxSize()) {
            // `heightIn`, а не `height`, и никакого `clipToBounds`: закреплённая высота вместе
            // с ножом — это и есть молчаливая обрезка. Слот держит ритм снизу, а если замер
            // промахнулся, текст выйдет за него целым и видимым.
            Box(modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = cueSlot)) {
                Text(
                    text = IntroRhythm.cue(role.name),
                    style = MafiaType.cue,
                    color = LocalMafiaColors.current.text,
                )
            }
            Text(
                text = if (question.count == 1) "Кто это?" else "Кто это? Отмечено ${state.markedNow.size} из ${question.count}",
                style = MafiaType.question,
                color = LocalMafiaColors.current.textDim,
                modifier = Modifier.padding(top = 4.dp),
            )

            // Место под отказ занято всегда, даже когда отказа нет: иначе появившаяся строка
            // сдвигает сетку под пальцем ведущего, и следующий тап попадает не в то место.
            Box(modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(top = 8.dp)) {
                state.error?.let { message ->
                    Text(text = message, style = MafiaType.body, color = LocalMafiaColors.current.warn)
                }
            }

            SeatGrid(
                tiles = state.seats.map { seat ->
                    SeatTile(
                        seatNo = seat.no,
                        name = seat.name,
                        faction = if (seat.no in state.markedNow) role.faction else null,
                        eligible = seat.no !in state.namedEarlier,
                        selected = seat.no in state.markedNow,
                    )
                },
                onTap = onMarkSeat,
                modifier = Modifier.weight(1f).padding(top = 8.dp),
            )

            Row(modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp)) {
                if (state.questionIndex > 0) {
                    OutlinedButton(
                        onClick = onPreviousRole,
                        modifier = Modifier.height(56.dp),
                    ) { Text("Назад") }
                    Spacer(Modifier.width(12.dp))
                }
                Button(
                    onClick = { if (state.isLastQuestion) onFinish() else onNextRole() },
                    enabled = if (state.isLastQuestion) state.manualCanFinish else state.currentRoleIsFull,
                    modifier = Modifier.weight(1f).height(56.dp),
                ) { Text(if (state.isLastQuestion) "Готово" else "Дальше") }
            }
        }
    }
}

@Composable
private fun AppDeal(
    state: DealUiState,
    catalog: RoleCatalog,
    onMarkShown: (SeatNo) -> Unit,
    onAdvance: () -> Unit,
    onFinish: () -> Unit,
) {
    val seat = state.currentSeat
    if (seat == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Раздать роли не для кого", style = MafiaType.body, color = LocalMafiaColors.current.textDim)
        }
        return
    }

    val role = state.appAssignments[seat.no]
    val alreadyShown = seat.no in state.shownSeats

    // Локальное состояние композиции, а не поле ViewModel: скрытие роли обязано случиться
    // в том же кадре, что и отпускание пальца, а не после того, как пересборка догонит
    // StateFlow. Долгое нажатие — не тап: видимость привязана к тому, что палец физически
    // на экране, и пропадает в момент любого его исчезновения — отпускания или отмены жеста
    // (палец увели за пределы карточки без подъёма). `tryAwaitRelease` возвращает false
    // при отмене, но revealing гасится в обоих случаях одинаково.
    // Открыта не «роль», а «роль вот этого места»: `remember` без ключей, а смена места гасит
    // показ чтением, а не пересозданием состояния. Ключ `seat.no` подменял бы `MutableState`
    // на каждом переходе к следующему игроку, а `DisposableEffect` ниже ключуется на
    // `lifecycleOwner`, который не меняется, — наблюдатель остался бы навсегда с объектом
    // первого места и со второго игрока гасил бы роль в пустоту. Ровно та же поломка, что
    // была на голосовании (`VoteScreen`) и на рассадке (`SeatingScreen`).
    var revealedSeat: SeatNo? by remember { mutableStateOf(null) }
    val revealing = revealedSeat == seat.no

    // Сброс при любом прерывании жизненного цикла (спека §6, момент 1): звонок среди раздачи
    // не должен вернуть телефон с открытой ролью на экране.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) revealedSeat = null
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(top = 24.dp)
                .background(LocalMafiaColors.current.raised, RoundedCornerShape(12.dp))
                .pointerInput(seat.no) {
                    detectTapGestures(
                        onPress = {
                            revealedSeat = seat.no
                            onMarkShown(seat.no)
                            tryAwaitRelease()
                            revealedSeat = null
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            when {
                revealing && role != null -> {
                    // Вторая из трёх поверхностей со знаком роли (§5): карточка в руках
                    // одного человека. Знак опознаёт фракцию издалека, слово называет роль
                    // точно, и заменять друг друга они не должны — поэтому здесь оба.
                    val revealed = catalog.role(role)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RoleGlyph(role = revealed, size = 34.dp, modifier = Modifier.padding(end = 16.dp))
                        Text(text = revealed.name, style = MafiaType.result, color = LocalMafiaColors.current.text)
                    }
                }
                alreadyShown ->
                    Text(text = "передай дальше", style = MafiaType.question, color = LocalMafiaColors.current.textDim)
                else ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                        Text(
                            // К человеку обращаются по имени, и номер места тут не второе имя,
                            // а замена ему: «Игрок 3» остаётся только пустому стулу (§9г).
                            text = seat.name.ifBlank { "Игрок ${seat.no.value}" } + ", возьми телефон",
                            style = MafiaType.question,
                            color = LocalMafiaColors.current.text,
                        )
                        Text(
                            text = "Зажми, чтобы увидеть роль",
                            style = MafiaType.body,
                            color = LocalMafiaColors.current.textDim,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
            }
        }

        Button(
            onClick = { if (state.isLastSeat) onFinish() else onAdvance() },
            enabled = alreadyShown,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp).height(56.dp),
        ) { Text(if (state.isLastSeat) "Закончить раздачу" else "Передал") }
    }
}
