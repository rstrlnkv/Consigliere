package me.strlnkv.mafia.app.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.data.ArchivedGame
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Главный экран — из §7 спеки в списке «намеренно простых»: кнопки столбцом.
 * Опознаваемость приложения живёт не здесь.
 *
 * Главное на экране — не «новая партия», а «продолжить»: если приложение убили посреди
 * ночи, ведущий должен вернуться туда же, а не собирать стол заново.
 */
@Composable
fun MainScreen(
    state: MainUiState,
    onContinue: () -> Unit,
    onNewGame: () -> Unit,
    onClub: () -> Unit,
    onArchive: () -> Unit,
    onStats: () -> Unit,
    onRoles: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(PaddingValues(horizontal = 24.dp, vertical = 48.dp)),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = "Мафия", style = MafiaType.result, color = LocalMafiaColors.current.text)

        Column(
            modifier = Modifier.padding(top = 48.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.resumable != null) {
                MainMenuButton(
                    title = "Продолжить партию",
                    subtitle = describeResumable(state.resumable),
                    onClick = onContinue,
                )
            }

            MainMenuButton(title = "Новая партия", onClick = onNewGame)
            MainMenuButton(title = "Игроки", onClick = onClub)
            MainMenuButton(title = "Архив", onClick = onArchive)
            MainMenuButton(title = "Статистика", onClick = onStats)
            MainMenuButton(title = "Роли", onClick = onRoles)
            MainMenuButton(title = "Настройки", onClick = onSettings)
        }

        state.error?.let { message ->
            Text(
                text = message,
                style = MafiaType.body,
                color = LocalMafiaColors.current.warn,
                modifier = Modifier.padding(top = 24.dp),
            )
        }
    }
}

/** Тап-цель не меньше 56 dp — экран держат в руках, а не разглядывают. */
@Composable
private fun MainMenuButton(
    title: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
        colors = ButtonDefaults.buttonColors(
            disabledContainerColor = LocalMafiaColors.current.hairline,
            disabledContentColor = LocalMafiaColors.current.textInert,
        ),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = title, style = MafiaType.body)
            subtitle?.let { Text(text = it, style = MafiaType.micro) }
        }
    }
}

private val russian: Locale = Locale.Builder().setLanguage("ru").build()

private fun describeResumable(game: ArchivedGame): String {
    val startedAt = SimpleDateFormat("d MMMM, HH:mm", russian).format(Date(game.startedAt))
    return "$startedAt · игроков: ${game.playerCount}"
}
