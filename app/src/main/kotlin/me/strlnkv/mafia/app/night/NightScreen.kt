package me.strlnkv.mafia.app.night

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.common.FactionGlyph
import me.strlnkv.mafia.app.common.SeatGrid
import me.strlnkv.mafia.app.common.SeatTile
import me.strlnkv.mafia.app.common.ShieldButton
import me.strlnkv.mafia.app.common.factionColor
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.RevealedInfo
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.SeatNo

/**
 * Мастер ночи. Бюджет плотности — спека §3: где ты (номер ночи, стопка реплик слева),
 * кто просыпается (реплика 34 sp), что спрашиваешь (вопрос 20 sp), сетка, управление снизу,
 * и только на шагах проверки — ответ в отдельном слоте под сеткой. Больше на этом экране
 * ничего нет: ни описания способности, ни подсказки «нажми на место» (спека §3, правило на стену).
 *
 * Движение: выбор плитки — 0 мс (сама `SeatGrid`, без анимации). Переход шага — 120 мс
 * кроссфейд только текста реплики; сетка не двигается, потому что тут её вообще не
 * пересобирают — `SeatGrid` получает новый список `tiles` с теми же местами в тех же ячейках.
 *
 * «Закончить ночь» здесь нет ни в каком виде (спека §6, момент 3) — только кнопка «Доска».
 */
@Composable
fun NightScreen(
    night: Int,
    prompt: NightPrompt,
    wakeStack: List<WakeItem>,
    canGoBack: Boolean,
    players: List<PlayerState>,
    catalog: RoleCatalog,
    onChoose: (SeatNo) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onOpenBoard: () -> Unit,
    onRaiseShield: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier.fillMaxSize().padding(24.dp)) {
        WakeGutter(wakeStack = wakeStack, modifier = Modifier.width(44.dp).fillMaxHeight())
        Spacer(Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(text = "Ночь $night", style = MafiaType.label, color = LocalMafiaColors.current.textDim, modifier = Modifier.weight(1f))
                TextButton(onClick = onOpenBoard) { Text("Доска", style = MafiaType.label, color = LocalMafiaColors.current.textDim) }
                ShieldButton(onRaise = onRaiseShield)
            }

            when (prompt) {
                is NightPrompt.None -> EmptyPrompt(canGoBack = canGoBack, onPrevious = onPrevious)
                is NightPrompt.Collective -> CollectivePrompt(
                    prompt = prompt,
                    players = players,
                    catalog = catalog,
                    canGoBack = canGoBack,
                    onChoose = onChoose,
                    onNext = onNext,
                    onPrevious = onPrevious,
                )
                is NightPrompt.Individual -> IndividualPrompt(
                    prompt = prompt,
                    players = players,
                    catalog = catalog,
                    canGoBack = canGoBack,
                    onChoose = onChoose,
                    onNext = onNext,
                    onPrevious = onPrevious,
                )
            }
        }
    }
}

@Composable
private fun WakeGutter(wakeStack: List<WakeItem>, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        wakeStack.forEach { item ->
            val label = item.faction?.let { factionActorNoun(it) } ?: item.roleName.orEmpty()
            val color = when (item.status) {
                WakeStatus.CURRENT -> LocalMafiaColors.current.text
                WakeStatus.PAST -> LocalMafiaColors.current.textInert
                WakeStatus.FUTURE -> LocalMafiaColors.current.textDim.copy(alpha = 0.3f)
            }
            Text(
                text = label,
                style = MafiaType.micro,
                color = color,
                maxLines = 1,
                modifier = Modifier.padding(vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun ColumnScope.EmptyPrompt(canGoBack: Boolean, onPrevious: () -> Unit) {
    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = "Действий этой ночью нет", style = MafiaType.cue, color = LocalMafiaColors.current.text)
            Text(
                text = "Открой доску, чтобы свести ночь",
                style = MafiaType.body,
                color = LocalMafiaColors.current.textDim,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
    if (canGoBack) {
        OutlinedButton(onClick = onPrevious, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
            Text("Назад")
        }
    }
}

@Composable
private fun CueBlock(cue: String, sub: String?) {
    AnimatedContent(
        targetState = cue,
        transitionSpec = { fadeIn(tween(120)) togetherWith fadeOut(tween(120)) },
        label = "night-cue",
        modifier = Modifier.padding(top = 16.dp),
    ) { text ->
        Column {
            Text(text = text, style = MafiaType.cue, color = LocalMafiaColors.current.text)
            if (sub != null) {
                Text(text = sub, style = MafiaType.body, color = LocalMafiaColors.current.textDim, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun ColumnScope.CollectivePrompt(
    prompt: NightPrompt.Collective,
    players: List<PlayerState>,
    catalog: RoleCatalog,
    canGoBack: Boolean,
    onChoose: (SeatNo) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
) {
    val action = prompt.action
    CueBlock(
        cue = factionCue(prompt.faction, action),
        sub = "будишь " + prompt.wakingSeats.joinToString(" · ") { it.value.toString() },
    )
    Text(text = questionFor(action), style = MafiaType.question, color = LocalMafiaColors.current.textDim, modifier = Modifier.padding(top = 8.dp, bottom = 16.dp))

    SeatGrid(
        tiles = tilesFor(players, catalog, prompt.allowedTargets, prompt.chosen, prompt.wakingSeats, prompt.faction, LocalMafiaColors.current),
        onTap = onChoose,
        modifier = Modifier.weight(1f).fillMaxWidth(),
    )

    WizardControls(canGoBack = canGoBack, onNext = onNext, onPrevious = onPrevious)
}

@Composable
private fun ColumnScope.IndividualPrompt(
    prompt: NightPrompt.Individual,
    players: List<PlayerState>,
    catalog: RoleCatalog,
    canGoBack: Boolean,
    onChoose: (SeatNo) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
) {
    val action = catalog.role(prompt.step.roleId).abilities[prompt.step.abilityIndex].action
    val role = catalog.role(prompt.step.roleId)
    val header = buildString {
        append(prompt.roleName)
        append(" · место ")
        append(prompt.actorSeat.value)
        if (prompt.total > 1) {
            append(" · ")
            append(prompt.position)
            append(" из ")
            append(prompt.total)
        }
    }
    CueBlock(cue = header, sub = null)
    Text(text = questionFor(action), style = MafiaType.question, color = LocalMafiaColors.current.textDim, modifier = Modifier.padding(top = 8.dp, bottom = 16.dp))

    SeatGrid(
        tiles = tilesFor(players, catalog, prompt.allowedTargets, prompt.chosen, listOf(prompt.actorSeat), role.faction, LocalMafiaColors.current),
        onTap = onChoose,
        modifier = Modifier.weight(1f).fillMaxWidth(),
    )

    if (action == me.strlnkv.mafia.engine.ActionKind.CHECK) {
        CheckResultSlot(catalog = catalog, checkResult = prompt.checkResult)
    }

    WizardControls(canGoBack = canGoBack, onNext = onNext, onPrevious = onPrevious)
}

/**
 * Ответ проверки — спека §6, момент 2. Один и тот же слот, тот же размер, та же задержка
 * для красного и для чёрного: разница только в слове и значке, никакой заливки или вспышки.
 * Для крёстного `revealed` уже приходит `RevealedInfo.OfFaction(RED)` — экран не дописывает
 * «на самом деле чёрный», это работа ведущего, не приложения.
 */
@Composable
private fun CheckResultSlot(catalog: RoleCatalog, checkResult: RevealedInfo?) {
    Box(modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(bottom = 8.dp), contentAlignment = Alignment.CenterStart) {
        if (checkResult != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (checkResult is RevealedInfo.OfFaction) {
                    FactionGlyph(faction = checkResult.faction, color = factionColor(checkResult.faction), modifier = Modifier.padding(end = 12.dp))
                }
                Text(text = revealedText(checkResult, catalog), style = MafiaType.result, color = LocalMafiaColors.current.text)
            }
        }
    }
}

@Composable
private fun WizardControls(canGoBack: Boolean, onNext: () -> Unit, onPrevious: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().height(96.dp).padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = onPrevious, enabled = canGoBack, modifier = Modifier.weight(1f)) { Text("Назад") }
        Spacer(Modifier.width(12.dp))
        Button(onClick = onNext, modifier = Modifier.weight(1f)) { Text("Дальше") }
    }
}

private fun tilesFor(
    players: List<PlayerState>,
    catalog: RoleCatalog,
    allowedTargets: List<SeatNo>,
    chosen: SeatNo?,
    actingSeats: List<SeatNo>,
    actingFaction: me.strlnkv.mafia.engine.Faction,
    colors: MafiaColors,
): List<SeatTile> = players.sortedBy { it.seat.value }.map { player ->
    val role = player.roleId?.let(catalog::role)
    SeatTile(
        seatNo = player.seat,
        name = player.name,
        faction = role?.faction,
        dead = !player.alive,
        eligible = player.alive && player.seat in allowedTargets,
        selected = chosen == player.seat,
        actingColor = if (player.seat in actingSeats) factionColor(actingFaction, colors) else null,
        roleName = role?.name,
    )
}
