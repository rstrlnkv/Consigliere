package me.strlnkv.mafia.app.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.common.MafiaButton
import me.strlnkv.mafia.app.common.MafiaOutlinedButton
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
 * ночи, ведущий должен вернуться туда же, а не собирать стол заново. **Залитая кнопка
 * здесь ровно одна** (§4), и она это и говорит: есть что продолжать — залито «Продолжить
 * партию», нечего — «Новая партия». Пока залиты были все семь, экран не отвечал на
 * единственный вопрос, с которым его открывают. Остальные шесть — контур, умолчание
 * приложения.
 *
 * **Меню прокручивается, а не теряет кнопки.** Семь кнопок с заголовком просят 661 dp
 * (см. [MainMenu]), и на 320 × 480 их столько нет: «Роли» и «Настройки» уезжали за нижний
 * край — без прокрутки, без полосы, без единого слова. `Column`, которому не хватило
 * высоты, просто рисует то, что влезло; молчаливая обрезка не разрешается нигде, и здесь
 * она стоила двух разделов приложения целиком.
 *
 * Центрирование при этом остаётся: пока меню помещается, оно стоит по центру, как
 * и нарисовано, — за это отвечает `heightIn(min = maxHeight)` внутри прокрутки. Ниже этой
 * высоты содержимое растёт вниз, и прокрутка становится настоящей.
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
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // Высота окна — то, ниже чего меню перестаёт помещаться. Спрашивается у раскладки,
        // а не считается по ритму: инсеты системных полос уже вычтены снаружи (§7б),
        // и вторая копия этого вычитания разошлась бы с первой на следующем телефоне.
        val viewport = maxHeight

        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = viewport)
                    .padding(
                        PaddingValues(
                            horizontal = MainMenu.SIDE_PAD,
                            vertical = MainMenu.VERTICAL_PAD,
                        ),
                    ),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(text = "Мафия", style = MafiaType.result, color = LocalMafiaColors.current.text)

                Column(
                    modifier = Modifier.padding(top = MainMenu.TITLE_GAP),
                    verticalArrangement = Arrangement.spacedBy(MainMenu.GAP),
                ) {
                    if (state.resumable != null) {
                        MainMenuButton(
                            title = MainMenu.RESUME,
                            subtitle = describeResumable(state.resumable),
                            onClick = onContinue,
                            primary = true,
                        )
                    }

                    // Продолжать нечего — главным становится «Новая партия»: залитая
                    // на экране одна, но она есть всегда.
                    MainMenuButton(
                        title = MainMenu.NEW_GAME,
                        onClick = onNewGame,
                        primary = state.resumable == null,
                    )
                    MainMenuButton(title = MainMenu.CLUB, onClick = onClub)
                    MainMenuButton(title = MainMenu.ARCHIVE, onClick = onArchive)
                    MainMenuButton(title = MainMenu.STATS, onClick = onStats)
                    MainMenuButton(title = MainMenu.ROLES, onClick = onRoles)
                    MainMenuButton(title = MainMenu.SETTINGS, onClick = onSettings)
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
    }
}

/**
 * Клетка меню. Ступень M — та же, что у управления шагом ночи: 56 dp пола под палец,
 * экран держат в руках, а не разглядывают.
 *
 * **Подпись не обрезается.** На узком телефоне при крупном системном шрифте «Продолжить
 * партию» встаёт в две строки, а на 280 dp при двойном — в три; `maxLines` по умолчанию
 * равен единице, и молчаливая обрезка здесь стоила бы ровно того же, что стоила уехавшая
 * за край кнопка. Меню прокручивается — высоте есть куда расти.
 */
@Composable
private fun MainMenuButton(
    title: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    primary: Boolean = false,
) {
    if (primary) {
        MafiaButton(
            text = title,
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            maxLines = Int.MAX_VALUE,
            subtitle = subtitle,
        )
    } else {
        MafiaOutlinedButton(
            text = title,
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            maxLines = Int.MAX_VALUE,
        )
    }
}

private val russian: Locale = Locale.Builder().setLanguage("ru").build()

private fun describeResumable(game: ArchivedGame): String {
    val startedAt = SimpleDateFormat("d MMMM, HH:mm", russian).format(Date(game.startedAt))
    return "$startedAt · игроков: ${game.playerCount}"
}
