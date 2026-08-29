package me.strlnkv.mafia.app.deal

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import me.strlnkv.mafia.app.common.ShieldButton
import me.strlnkv.mafia.app.theme.MafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.engine.DealMode
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.Seat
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
    onAssignManual: (SeatNo, RoleId) -> Unit,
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
            Text(text = "Раздача ролей", style = MafiaType.cue, color = MafiaColors.text, modifier = Modifier.weight(1f))
            ShieldButton(onRaise = onRaiseShield)
        }

        when (state.mode) {
            DealMode.MANUAL -> ManualDeal(
                state = state,
                catalog = catalog,
                onAssignManual = onAssignManual,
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

@Composable
private fun ManualDeal(
    state: DealUiState,
    catalog: RoleCatalog,
    onAssignManual: (SeatNo, RoleId) -> Unit,
    onFinish: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        state.error?.let { message ->
            Text(text = message, style = MafiaType.body, color = MafiaColors.warn, modifier = Modifier.padding(top = 8.dp))
        }

        LazyColumn(modifier = Modifier.weight(1f).padding(top = 16.dp)) {
            items(state.seats, key = { it.no.value }) { seat ->
                ManualSeatRow(
                    seat = seat,
                    roster = state.roster,
                    assignments = state.manualAssignments,
                    catalog = catalog,
                    onPick = { role -> onAssignManual(seat.no, role) },
                )
            }
        }

        Button(
            onClick = onFinish,
            enabled = state.manualCanFinish,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        ) { Text("Дальше") }
    }
}

@Composable
private fun ManualSeatRow(
    seat: Seat,
    roster: Map<RoleId, Int>,
    assignments: Map<SeatNo, RoleId>,
    catalog: RoleCatalog,
    onPick: (RoleId) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val currentRole = assignments[seat.no]
    val taken = assignments.filterKeys { it != seat.no }.values.groupingBy { it }.eachCount()
    val available = roster.keys.filter { role -> (roster[role] ?: 0) - (taken[role] ?: 0) > 0 }

    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = seat.no.value.toString(), style = MafiaType.seatNumber, color = MafiaColors.text)
        Spacer(Modifier.width(12.dp))
        Text(text = seat.name, style = MafiaType.body, color = MafiaColors.text, modifier = Modifier.weight(1f))

        Box {
            TextButton(onClick = { menuOpen = true }) {
                Text(currentRole?.let { catalog.role(it).name } ?: "Выбрать роль")
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                available.forEach { role ->
                    DropdownMenuItem(
                        text = { Text(catalog.role(role).name) },
                        onClick = {
                            menuOpen = false
                            onPick(role)
                        },
                    )
                }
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
            Text("Раздать роли не для кого", style = MafiaType.body, color = MafiaColors.textDim)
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
                .background(MafiaColors.raised, RoundedCornerShape(12.dp))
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
                revealing && role != null ->
                    Text(text = catalog.role(role).name, style = MafiaType.result, color = MafiaColors.text)
                alreadyShown ->
                    Text(text = "передай дальше", style = MafiaType.question, color = MafiaColors.textDim)
                else ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                        Text(
                            text = "Игрок ${seat.no.value}${seat.name.takeIf { it.isNotBlank() }?.let { " — $it" } ?: ""}, возьми телефон",
                            style = MafiaType.question,
                            color = MafiaColors.text,
                        )
                        Text(
                            text = "Зажми, чтобы увидеть роль",
                            style = MafiaType.body,
                            color = MafiaColors.textDim,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
            }
        }

        Button(
            onClick = { if (state.isLastSeat) onFinish() else onAdvance() },
            enabled = alreadyShown,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp).height(56.dp),
        ) { Text(if (state.isLastSeat) "Закончить раздачу" else "Передал — дальше") }
    }
}
