package me.strlnkv.mafia.app.over

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.common.FactionGlyph
import me.strlnkv.mafia.app.common.factionColor
import me.strlnkv.mafia.app.theme.MafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.GameEvent
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.RemovalReason
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.WinState

/**
 * Одна строка раскрытия: место, имя, роль, и что с человеком стало.
 *
 * `fate` — уже готовая фраза, а не код причины: причин ровно пять, все они складываются
 * из событий партии, и склеивать их обратно в текст двум разным местам экрана незачем.
 */
data class SeatFate(
    val seat: SeatNo,
    val name: String,
    val roleName: String?,
    val faction: Faction?,
    val alive: Boolean,
    val fate: String,
)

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
 * Победитель показывается один раз за 400 мс (спека приложения §5): единственный момент,
 * когда приложению позволено быть театральным, — сейчас включат свет.
 */
@Composable
fun GameOverScreen(
    win: WinState,
    players: List<PlayerState>,
    events: List<GameEvent>,
    catalog: RoleCatalog,
    onHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fates = remember(players, events) { seatFates(players, events, catalog) }

    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { revealed = true }
    val appear by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = tween(400),
        label = "winner",
    )

    Column(modifier = modifier.fillMaxSize().padding(24.dp)) {
        Column(modifier = Modifier.fillMaxWidth().alpha(appear)) {
            Text(text = "Партия окончена", style = MafiaType.label, color = MafiaColors.textDim)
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
            color = MafiaColors.textDim,
            modifier = Modifier.padding(top = 24.dp),
        )

        LazyColumn(modifier = Modifier.weight(1f).padding(top = 8.dp)) {
            items(fates, key = { it.seat.value }) { fate ->
                FateRow(fate)
                HorizontalDivider(color = MafiaColors.hairline)
            }
        }

        Button(
            onClick = onHome,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp).height(56.dp),
        ) { Text("В начало") }
    }
}

@Composable
private fun FateRow(fate: SeatFate) {
    val nameColor = if (fate.alive) MafiaColors.text else MafiaColors.textInert
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = fate.seat.value.toString(),
            style = MafiaType.seatNumber,
            color = nameColor,
        )
        Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Start) {
                if (fate.faction != null) {
                    FactionGlyph(faction = fate.faction, modifier = Modifier.padding(end = 6.dp))
                }
                Text(
                    text = fate.roleName ?: "без роли",
                    style = MafiaType.body,
                    color = fate.faction?.let(::factionColor) ?: MafiaColors.textDim,
                )
            }
            Text(text = fate.name, style = MafiaType.seatName, color = MafiaColors.textDim)
        }
        Text(text = fate.fate, style = MafiaType.label, color = nameColor)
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

internal fun winnerColor(win: WinState): Color =
    if (win is WinState.Won) factionColor(win.faction) else MafiaColors.text

/**
 * Раскрытие стола: место, имя, роль и судьба каждого — включая тех, кто до конца дожил.
 *
 * Судьба читается из событий, а не из `PlayerState.death`. В состоянии остаётся только
 * `DeathCause`, и `HOST_REMOVED` там один на два разных ухода со стола: снял ведущий
 * и человек ушёл сам — в архиве это `RemovalReason`, и различить их можно только там.
 * Номер ночи и дня состояние тоже не хранит, а «убит в ночь 2» и «убит в ночь 4» —
 * разные вещи для стола, который сейчас будет всё это переигрывать вслух.
 */
internal fun seatFates(
    players: List<PlayerState>,
    events: List<GameEvent>,
    catalog: RoleCatalog,
): List<SeatFate> {
    val fates = deathLines(events)
    return players.sortedBy { it.seat.value }.map { player ->
        val role = player.roleId?.let(catalog::role)
        SeatFate(
            seat = player.seat,
            name = player.name,
            roleName = role?.name,
            faction = role?.faction,
            alive = player.alive,
            fate = if (player.alive) "жив" else fates[player.seat] ?: "выбыл",
        )
    }
}

/**
 * Игрок умирает один раз — первая причина и остаётся настоящей, ровно как в `GameReducer`.
 * Поэтому строка ставится только на пустое место: ночной выстрел по уже изгнанному
 * ничего не переписывает.
 */
private fun deathLines(events: List<GameEvent>): Map<SeatNo, String> {
    val lines = mutableMapOf<SeatNo, String>()

    fun put(seat: SeatNo, line: String) {
        if (seat !in lines) lines[seat] = line
    }

    for (event in events) when (event) {
        is GameEvent.NightResolved ->
            event.outcome.deaths.forEach { death -> put(death.seat, "убит в ночь ${event.night}") }

        is GameEvent.VoteResolved ->
            event.eliminated.forEach { seat -> put(seat, "изгнан в день ${event.day}") }

        is GameEvent.PlayerRemoved -> put(
            event.seat,
            when (event.reason) {
                RemovalReason.HOST_DECISION -> "снят ведущим"
                RemovalReason.LEFT_TABLE -> "ушёл со стола"
            },
        )

        else -> Unit
    }

    return lines
}
