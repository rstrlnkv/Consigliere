package me.strlnkv.mafia.app.setup

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.theme.MafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.data.ClubPlayer

/**
 * Нумерованный список мест 1..N (§7: рассадка — намеренно простой экран). У каждого места —
 * выбор из клуба или ввод имени руками; штатные ручки перетаскивания меняют порядок мест.
 *
 * Порядок вверх/вниз здесь — практичная замена свободному drag-and-drop: в проекте нет
 * DnD-библиотеки, а `SeatingViewModel.move` не заботится о том, чем вызван — жестом
 * или кнопкой. Сама перестановка и её сохранение проверены на уровне ViewModel.
 */
@Composable
fun SeatingScreen(
    state: SeatingUiState,
    clubPlayers: List<ClubPlayer>,
    onAssignClubPlayer: (Int, ClubPlayer) -> Unit,
    onAssignGuest: (Int, String) -> Unit,
    onMove: (Int, Int) -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().padding(24.dp)) {
        Text(text = "Рассадка", style = MafiaType.cue, color = MafiaColors.text)
        Text(
            text = "рассажено ${state.seatedCount} из ${state.requiredCount}",
            style = MafiaType.label,
            color = MafiaColors.textDim,
            modifier = Modifier.padding(top = 4.dp),
        )

        state.error?.let { message ->
            Text(
                text = message,
                style = MafiaType.body,
                color = MafiaColors.warn,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        LazyColumn(modifier = Modifier.weight(1f).padding(top = 16.dp)) {
            itemsIndexed(state.slots, key = { index, _ -> index }) { index, slot ->
                SeatRow(
                    seatNo = index + 1,
                    slot = slot,
                    clubPlayers = clubPlayers,
                    onAssignClubPlayer = { player -> onAssignClubPlayer(index, player) },
                    onAssignGuest = { name -> onAssignGuest(index, name) },
                    onMoveUp = { if (index > 0) onMove(index, index - 1) },
                    onMoveDown = { if (index < state.slots.lastIndex) onMove(index, index + 1) },
                )
                HorizontalDivider(color = MafiaColors.hairline)
            }
        }

        Button(
            onClick = onNext,
            enabled = state.canProceed,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        ) { Text("Дальше") }
    }
}

@Composable
private fun SeatRow(
    seatNo: Int,
    slot: SeatSlot,
    clubPlayers: List<ClubPlayer>,
    onAssignClubPlayer: (ClubPlayer) -> Unit,
    onAssignGuest: (String) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    // `remember` без ключей — намеренно, ровно по той же причине, что и на голосовании
    // (`VoteScreen`). Ключ `slot.name` пересоздавал бы `MutableState` на каждой букве:
    // введённый символ доезжает до модели, модель меняет `slot.name`, ключ меняется,
    // объект состояния подменяется под уже отрисованным полем. Черновик ввода живёт
    // столько же, сколько строка списка, а с моделью сверяется чтением, а не ключом.
    var draft by remember { mutableStateOf(slot.name) }
    // Имя может поменяться мимо поля: выбор «из клуба», перестановка мест, отказ посадить
    // того, кто уже сидит. Тогда права модель. Пока она согласна с черновиком с точностью
    // до пробелов по краям (`assignGuest` подрезает их), поле показывает то, что набрано, —
    // иначе пробел в конце стирался бы прямо под курсором.
    val name = if (slot.name == draft.trim()) draft else slot.name
    var menuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = seatNo.toString(),
            style = MafiaType.seatNumber,
            color = MafiaColors.text,
            modifier = Modifier.widthIn(min = 32.dp),
        )
        Spacer(Modifier.width(12.dp))

        OutlinedTextField(
            value = name,
            onValueChange = {
                draft = it
                onAssignGuest(it)
            },
            placeholder = { Text("Имя или гость") },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )

        if (clubPlayers.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            Box {
                TextButton(onClick = { menuOpen = true }) { Text("Из клуба") }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    clubPlayers.forEach { player ->
                        DropdownMenuItem(
                            text = { Text(player.name) },
                            onClick = {
                                menuOpen = false
                                draft = player.name
                                onAssignClubPlayer(player)
                            },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.width(8.dp))
        Column {
            TextButton(onClick = onMoveUp) { Text("▲") }
            TextButton(onClick = onMoveDown) { Text("▼") }
        }
    }
}
