package me.strlnkv.mafia.app.over

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.common.factionColor
import me.strlnkv.mafia.app.common.rememberSeatColumn
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaSpring
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.data.Gender
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.GameEvent
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.WinState

/**
 * Конец партии — победитель и раскрытие всех ролей.
 *
 * Единственный экран приложения, предназначенный для показа столу (спека приложения §8б),
 * поэтому янтарной полосы «роли открыты» здесь нет: она предупреждает ведущего о том,
 * что телефон нельзя поворачивать, а тут его как раз поворачивают.
 *
 * Исход берётся из [WinState] движка и только оттуда. Правила победы живут в `WinChecker`,
 * и экран, который считал бы живых чёрных сам, был бы вторым их изложением — расходящимся
 * с первым ровно в тот день, когда правила поправят.
 *
 * Победитель показывается один раз за `slowEffects` — 300 мс (§9): единственный момент,
 * когда приложению позволено быть театральным, — сейчас включат свет.
 */
@Composable
fun GameOverScreen(
    win: WinState,
    players: List<PlayerState>,
    events: List<GameEvent>,
    catalog: RoleCatalog,
    /** Род по местам — им согласуются роль и судьба в раскрытии (`gendersBySeat`). */
    genders: Map<SeatNo, Gender>,
    onHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fates = remember(players, events, genders) { seatFates(players, events, catalog, genders) }

    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { revealed = true }
    val appear by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = MafiaSpring.SLOW_EFFECTS.spec(),
        label = "winner",
    )

    Column(modifier = modifier.fillMaxSize().padding(24.dp)) {
        Column(modifier = Modifier.fillMaxWidth().alpha(appear)) {
            Text(text = "Партия окончена", style = MafiaType.label, color = LocalMafiaColors.current.textDim)
            Text(
                text = winnerLine(win),
                style = MafiaType.result,
                color = winnerColor(win),
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        Text(
            text = "все роли",
            style = MafiaType.label,
            color = LocalMafiaColors.current.textDim,
            modifier = Modifier.padding(top = 24.dp),
        )

        // Столбец номера один на весь стол и считается по самому широкому номеру.
        val numberColumn = rememberSeatColumn(fates.map { it.seat.value })

        LazyColumn(modifier = Modifier.weight(1f).padding(top = 8.dp)) {
            items(fates, key = { it.seat.value }) { fate ->
                FateRow(fate, numberColumn)
                HorizontalDivider(color = LocalMafiaColors.current.hairline)
            }
        }

        Button(
            onClick = onHome,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp).height(56.dp),
        ) { Text("В начало") }
    }
}

internal fun winnerLine(win: WinState): String = when (win) {
    is WinState.Won -> when (win.faction) {
        Faction.RED -> "Победили красные"
        Faction.BLACK -> "Победили чёрные"
        Faction.NEUTRAL -> "Победил нейтрал"
    }
    WinState.Draw -> "Ничья"
    // Сюда партия попасть не должна: экран открывается после `Game.finish`, а тот
    // отказывается закрывать нерешённую партию. Но врать про победителя хуже, чем
    // показать ведущему, что приложение привело его не туда.
    WinState.Continue -> "Партия не окончена"
}

@Composable
@ReadOnlyComposable
internal fun winnerColor(win: WinState): Color =
    if (win is WinState.Won) factionColor(win.faction) else LocalMafiaColors.current.text
