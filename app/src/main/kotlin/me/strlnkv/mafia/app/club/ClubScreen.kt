package me.strlnkv.mafia.app.club

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
 * Штатный список M3 (§7: клуб — намеренно простой экран, используется до темноты,
 * раз за вечер). Отставка — без диалога подтверждения: она обратима по смыслу,
 * и лишний диалог на каждое маленькое действие только утомляет.
 */
@Composable
fun ClubScreen(
    state: ClubUiState,
    onAdd: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onRetire: (String) -> Unit,
    onUnretire: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var newName by remember { mutableStateOf("") }
    var renaming by remember { mutableStateOf<ClubPlayer?>(null) }

    Column(modifier = modifier.fillMaxSize().padding(24.dp)) {
        Text(text = "Игроки", style = MafiaType.cue, color = MafiaColors.text)

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                label = { Text("Имя игрока") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            Button(onClick = {
                onAdd(newName)
                newName = ""
            }) { Text("Добавить") }
        }

        state.error?.let { message ->
            Text(
                text = message,
                style = MafiaType.body,
                color = MafiaColors.warn,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        LazyColumn(modifier = Modifier.padding(top = 16.dp)) {
            items(state.players, key = { it.id }) { player ->
                ClubPlayerRow(
                    player = player,
                    onRename = { renaming = player },
                    onRetire = { onRetire(player.id) },
                    onUnretire = { onUnretire(player.id) },
                )
                HorizontalDivider(color = MafiaColors.hairline)
            }
        }
    }

    renaming?.let { player ->
        RenameDialog(
            player = player,
            onConfirm = { newValue ->
                onRename(player.id, newValue)
                renaming = null
            },
            onDismiss = { renaming = null },
        )
    }
}

@Composable
private fun ClubPlayerRow(
    player: ClubPlayer,
    onRename: () -> Unit,
    onRetire: () -> Unit,
    onUnretire: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = player.name,
                style = MafiaType.body,
                color = if (player.active) MafiaColors.text else MafiaColors.textInert,
            )
            if (!player.active) {
                Text(text = "в отставке", style = MafiaType.micro, color = MafiaColors.textDim)
            }
        }
        TextButton(onClick = onRename) { Text("Переименовать") }
        if (player.active) {
            TextButton(onClick = onRetire) { Text("В отставку") }
        } else {
            TextButton(onClick = onUnretire) { Text("Вернуть") }
        }
    }
}

@Composable
private fun RenameDialog(player: ClubPlayer, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var value by remember { mutableStateOf(player.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Переименовать") },
        text = {
            OutlinedTextField(value = value, onValueChange = { value = it }, singleLine = true)
        },
        confirmButton = { TextButton(onClick = { onConfirm(value) }) { Text("Готово") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}
