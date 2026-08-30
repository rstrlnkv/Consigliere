package me.strlnkv.mafia.app.vote

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.common.GameScreenScale
import me.strlnkv.mafia.app.common.ScaledGameScreen
import me.strlnkv.mafia.app.common.SeatGrid
import me.strlnkv.mafia.app.common.SeatTile
import me.strlnkv.mafia.app.common.ShieldButton
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.VoteEnd
import me.strlnkv.mafia.engine.VoteStep
import me.strlnkv.mafia.engine.VoteWarning

/**
 * Дневное голосование. Голоса вводятся **поимённо**, а не счётчиками: тап по кандидату
 * открывает список тех, кто ещё не голосовал, ведущий отмечает в нём все поднятые руки
 * разом и подтверждает одним нажатием. За столом руки поднимаются пачкой, и открывать
 * список по разу на человека — это десять нажатий там, где хватает трёх.
 *
 * Что это даёт помимо скорости: проголосовавший исчезает из списка у следующего кандидата,
 * поэтому один человек не может отдать два голоса — не «предупреждается после», а не может.
 * Пометка «×2» стоит у **голосующего** мэра в списке, а не у кандидата: вес относится к тому,
 * как мэр голосует, а не к тому, как голосуют против него.
 *
 * Сетка — та же, что ночью и на раздаче (спека §4): место 7 лежит там же, где лежало.
 * В режиме голосования плитка отдаёт правую половину счёту, ноль рисуется прочерком,
 * а под именем стоят номера тех, кто за это место поднял руку.
 *
 * Итог круга говорится четырьмя разными фразами, а не одной общей (спека §6): «уходит»,
 * «рук не поднял никто», «город не поднимает» и «прикрыт» — разные события для стола.
 * Пятая фраза — «город отказался голосовать»: это не «никто не уходит», это несостоявшийся
 * выбор, и в архиве он лежит отдельным событием.
 *
 * Отказ города голосовать спрашивается **своей кнопкой**, а не кандидатом в списке: это
 * другой вопрос, а не продолжение круга. Поэтому и руки в нём поднимают все живые заново,
 * включая уже отдавших голос, а считаются они по головам — вес мэра сюда не приходит.
 */
@Composable
fun VoteScreen(
    day: Int,
    ui: VoteUiState,
    players: List<PlayerState>,
    onSetVoters: (candidate: SeatNo, voters: Set<SeatNo>) -> Unit,
    onFinishRound: () -> Unit,
    onAnswerRaiseAll: (Boolean) -> Unit,
    /** Ответ города на вопрос о пропуске. `false` значит «не набралось» — круг цел. */
    onPutSkipToCity: (Set<SeatNo>) -> Boolean,
    onContinue: () -> Unit,
    /** Отменить решённое голосование и пересчитать день заново. */
    onCancel: () -> Unit,
    onRaiseShield: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // `remember` без ключей — намеренно. Ключ (например, номер круга) пересоздал бы
    // `MutableState`, а колбэк, который в него пишет, остался бы с прежним объектом:
    // тап проходил бы, состояние менялось в пустоту, и экран переставал открывать список.
    // Ровно это и случилось на перестрелке. Состояние экрана живёт столько же, сколько сам
    // экран, а сбрасывается чтением ниже, а не сменой ключа.
    var picking: SeatNo? by remember { mutableStateOf(null) }
    // Вопрос о пропуске открыт. Отдельно от `picking`: там выбирают, кто голосует за место,
    // здесь — кто поднял руку за то, чтобы не голосовать вовсе.
    var asking by remember { mutableStateOf(false) }
    // Сколько голов не хватило в последней попытке — экран говорит это словами и возвращает
    // ведущего к кругу. Держится до следующей попытки: круг от этого не меняется.
    var skipMissed: Int? by remember { mutableStateOf<Int?>(null) }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "День $day · голосование",
                    style = MafiaType.label,
                    color = LocalMafiaColors.current.textDim,
                    modifier = Modifier.weight(1f),
                )
                ShieldButton(onRaise = onRaiseShield)
            }

            when {
                ui.finished -> Outcome(
                    day = day,
                    ui = ui,
                    players = players,
                    onCancel = onCancel,
                    onContinue = onContinue,
                )
                ui.awaitingRaiseAll -> RaiseAllQuestion(ui = ui, players = players, onAnswer = onAnswerRaiseAll)
                else -> Round(
                    ui = ui,
                    players = players,
                    onPick = { picking = it },
                    onFinishRound = onFinishRound,
                    skipMissed = skipMissed,
                    onAskSkip = {
                        skipMissed = null
                        asking = true
                    },
                )
            }
        }

        // Круг сменился и выбранный больше не выставлен — список закрывается сам.
        val candidate = picking?.takeIf { !ui.finished && it in ui.standing }
        if (candidate != null) {
            VoterPicker(
                candidate = candidate,
                ui = ui,
                players = players,
                onCancel = { picking = null },
                onConfirm = { voters ->
                    onSetVoters(candidate, voters)
                    picking = null
                },
            )
        }

        if (asking && !ui.finished) {
            SkipPicker(
                ui = ui,
                players = players,
                onCancel = { asking = false },
                onConfirm = { voters ->
                    // Не набралось — вопрос закрывается, круг остаётся ровно таким, каким был,
                    // а экран объясняет, чего не хватило. Набралось — исход покажет `Outcome`.
                    if (!onPutSkipToCity(voters)) skipMissed = voters.size
                    asking = false
                },
            )
        }
    }
}

@Composable
private fun ColumnScope.Round(
    ui: VoteUiState,
    players: List<PlayerState>,
    onPick: (SeatNo) -> Unit,
    onFinishRound: () -> Unit,
    skipMissed: Int?,
    onAskSkip: () -> Unit,
) {
    val title = if (ui.runoff) {
        "Перестрелка · " + ui.standing.joinToString(" и ") { it.value.toString() }
    } else {
        "Голосуем"
    }
    Text(text = title, style = MafiaType.cue, color = LocalMafiaColors.current.text, modifier = Modifier.padding(top = 16.dp))
    Text(
        text = "подано ${ui.votesCast} · живых ${ui.alive.size} · не голосовали ${ui.remainingVoters.size}",
        style = MafiaType.question,
        color = LocalMafiaColors.current.textDim,
        modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
    )

    if (VoteWarning.MoreVotesThanPlayers in ui.warnings) {
        Text(
            text = "Голосов больше, чем игроков за столом",
            style = MafiaType.body,
            color = LocalMafiaColors.current.warn,
            modifier = Modifier.padding(bottom = 12.dp),
        )
    }

    SeatGrid(
        tiles = players.sortedBy { it.seat.value }.map { player ->
            val voters = ui.votersFor(player.seat)
            SeatTile(
                seatNo = player.seat,
                name = player.name,
                dead = !player.alive,
                eligible = player.seat in ui.standing,
                count = ui.tally[player.seat] ?: 0,
                note = voters.takeIf { it.isNotEmpty() }?.joinToString(" · ") { it.value.toString() },
            )
        },
        onTap = onPick,
        modifier = Modifier.weight(1f).fillMaxWidth(),
    )

    if (skipMissed != null) {
        Text(
            text = "Город не отказался голосовать: за пропуск $skipMissed из ${ui.alive.size}, нужно ${ui.skipNeeded}",
            style = MafiaType.body,
            color = LocalMafiaColors.current.warn,
            modifier = Modifier.padding(top = 8.dp),
        )
    }

    Button(
        onClick = onFinishRound,
        modifier = Modifier.fillMaxWidth().height(56.dp).padding(top = 8.dp),
    ) {
        Text("Подвести круг")
    }

    // Кнопки нет вовсе, если стол правила не включал: ведущему нечего предлагать городу.
    if (ui.skipOffered) {
        OutlinedButton(
            onClick = onAskSkip,
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(top = 8.dp),
        ) {
            Text("Город отказывается голосовать")
        }
    }
}

/**
 * Вопрос о пропуске: кто поднял руку за то, чтобы сегодня не голосовать.
 *
 * Здесь стоят **все живые**, включая уже отдавших голос в круге, — это другой вопрос,
 * а не продолжение прежнего, и рука в нём поднимается заново. По той же причине нет
 * ни пометок «→ 5», ни «×2»: чужой голос ничему не мешает, а вес мэра в этом счёте
 * не участвует (спека §6).
 */
@Composable
private fun SkipPicker(
    ui: VoteUiState,
    players: List<PlayerState>,
    onCancel: () -> Unit,
    onConfirm: (Set<SeatNo>) -> Unit,
) {
    var chosen by remember { mutableStateOf(emptySet<SeatNo>()) }
    BackHandler { onCancel() }

    // Отказ города — свой экран (11c) со своими закреплёнными слотами, а не часть 11.
    // В списке §7 его не было, и переключатель до него не доходил.
    GameScreenScale(ScaledGameScreen.CITY_SKIP) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LocalMafiaColors.current.raised)
            .padding(24.dp),
    ) {
        Text(
            text = "Кто за то, чтобы не голосовать",
            style = MafiaType.cue,
            color = LocalMafiaColors.current.text,
        )
        Text(
            text = "за пропуск ${chosen.size} · живых ${ui.alive.size} · нужно ${ui.skipNeeded}",
            style = MafiaType.question,
            color = LocalMafiaColors.current.textDim,
            modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
        )

        SeatGrid(
            tiles = players.sortedBy { it.seat.value }.map { player ->
                SeatTile(
                    seatNo = player.seat,
                    name = player.name,
                    dead = !player.alive,
                    eligible = player.alive,
                    selected = player.seat in chosen,
                )
            },
            onTap = { seat -> chosen = if (seat in chosen) chosen - seat else chosen + seat },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )

        Row(modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(56.dp)) {
                Text("Отмена")
            }
            Spacer(Modifier.width(12.dp))
            Button(onClick = { onConfirm(chosen) }, modifier = Modifier.weight(1f).height(56.dp)) {
                Text("Подвести · ${chosen.size}")
            }
        }
    }
    }
}

/**
 * Кто голосует за этого кандидата. Уже отдавшие руку за кого-то другого стоят дырами
 * с пометкой, куда ушёл их голос, — ведущий видит не только, что место недоступно,
 * но и почему. Отмеченные подтверждаются разом.
 */
@Composable
private fun VoterPicker(
    candidate: SeatNo,
    ui: VoteUiState,
    players: List<PlayerState>,
    onCancel: () -> Unit,
    onConfirm: (Set<SeatNo>) -> Unit,
) {
    // Без ключей по той же причине, что и `picking`: список живёт ровно столько, сколько
    // открыт, и закрывается через `picking = null`, унося состояние с собой.
    var chosen by remember { mutableStateOf(ui.votersFor(candidate).toSet()) }
    BackHandler { onCancel() }

    // Лист выбора голосующих — свой экран (11b) со своими закреплёнными слотами.
    // Прошлый список экранов-исключений его не знал.
    GameScreenScale(ScaledGameScreen.VOTER_PICKER) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LocalMafiaColors.current.raised)
            .padding(24.dp),
    ) {
        Text(
            text = "Кто голосует за ${seatWithName(candidate, players)}",
            style = MafiaType.cue,
            color = LocalMafiaColors.current.text,
        )
        Text(
            text = "отметь все поднятые руки и подтверди разом",
            style = MafiaType.question,
            color = LocalMafiaColors.current.textDim,
            modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
        )

        SeatGrid(
            tiles = players.sortedBy { it.seat.value }.map { player ->
                val votedFor = ui.ballots[player.seat]
                val busy = votedFor != null && votedFor != candidate
                SeatTile(
                    seatNo = player.seat,
                    name = player.name,
                    dead = !player.alive,
                    eligible = player.alive && !busy,
                    selected = player.seat in chosen,
                    note = when {
                        busy -> "→ ${votedFor.value}"
                        (ui.weights[player.seat] ?: 1) > 1 -> "×2"
                        else -> null
                    },
                )
            },
            onTap = { seat -> chosen = if (seat in chosen) chosen - seat else chosen + seat },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )

        Row(modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(56.dp)) {
                Text("Отмена")
            }
            Spacer(Modifier.width(12.dp))
            Button(onClick = { onConfirm(chosen) }, modifier = Modifier.weight(1f).height(56.dp)) {
                Text("Готово · ${chosen.sumOf { ui.weights[it] ?: 1 }}")
            }
        }
    }
    }
}

@Composable
private fun ColumnScope.RaiseAllQuestion(
    ui: VoteUiState,
    players: List<PlayerState>,
    onAnswer: (Boolean) -> Unit,
) {
    Column(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center) {
        Text(text = "Равенство второй раз", style = MafiaType.cue, color = LocalMafiaColors.current.text)
        Text(
            text = "Город поднимает всех: " + ui.raiseAllCandidates.joinToString(" и ") { seatWithName(it, players) } + "?",
            style = MafiaType.question,
            color = LocalMafiaColors.current.textDim,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
    Row(modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Button(onClick = { onAnswer(true) }, modifier = Modifier.weight(1f).height(96.dp)) {
            Text("Да", style = MafiaType.cue)
        }
        Spacer(Modifier.width(12.dp))
        OutlinedButton(onClick = { onAnswer(false) }, modifier = Modifier.weight(1f).height(96.dp)) {
            Text("Нет", style = MafiaType.cue)
        }
    }
}

/**
 * Исход голосования — и единственное место, откуда его можно взять назад.
 *
 * Отмена стоит рядом с «Дальше» той же парой, что и на разборе ночи: ошибка в подсчёте
 * голосов замечается ровно здесь, когда исход назван вслух, и уводить за ней ведущего
 * на другой экран было бы поздно. Оба исхода отменяются одной кнопкой — и голосование,
 * и отказ города: для ведущего это один и тот же «пересчитать день заново».
 */
@Composable
private fun ColumnScope.Outcome(
    day: Int,
    ui: VoteUiState,
    players: List<PlayerState>,
    onCancel: () -> Unit,
    onContinue: () -> Unit,
) {
    val outcome = checkNotNull(ui.outcome)
    Column(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center) {
        Text(text = outcomeTitle(outcome, ui.leaders, players), style = MafiaType.result, color = LocalMafiaColors.current.text)
        outcomeAside(outcome, ui.alive.size)?.let { aside ->
            Text(text = aside, style = MafiaType.body, color = LocalMafiaColors.current.textDim, modifier = Modifier.padding(top = 12.dp))
        }
    }
    Row(modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
            Text("отменить голосование дня $day", style = MafiaType.label)
        }
        Spacer(Modifier.width(12.dp))
        Button(onClick = onContinue, modifier = Modifier.weight(1f).height(56.dp)) {
            Text("Дальше")
        }
    }
}

/**
 * Пять исходов — пять фраз (спека §6). Четыре причины `VoteEnd` и отказ города голосовать,
 * которого среди них нет: «город отказался» — не «никто не уходит», это несостоявшийся
 * выбор. `PROTECTED` называет прикрытого поимённо: `Decided` при защите отдаёт пустой
 * список изгнанных, и без лидеров круга сказать было бы нечего, кроме общего
 * «никто не уходит», — а это уже другая фраза, чужая.
 */
internal fun outcomeTitle(outcome: VoteOutcome, leaders: List<SeatNo>, players: List<PlayerState>): String =
    when (outcome) {
        is VoteOutcome.Skipped -> "Город отказался голосовать"
        is VoteOutcome.Decided -> decidedTitle(outcome.step, leaders, players)
    }

private fun decidedTitle(result: VoteStep.Decided, leaders: List<SeatNo>, players: List<PlayerState>): String =
    when (result.reason) {
        VoteEnd.ELIMINATED -> {
            val who = result.eliminated.joinToString(" и ") { seatWithName(it, players) }
            if (result.eliminated.size == 1) "Уходит $who" else "Уходят $who"
        }
        VoteEnd.NOBODY_VOTED -> "Рук не поднял никто"
        VoteEnd.TIE_UNRESOLVED -> "Равенство второй раз, город не поднимает"
        VoteEnd.PROTECTED -> {
            val who = leaders.joinToString(" и ") { seatWithName(it, players) }
            if (leaders.size == 1) "$who прикрыт" else "$who прикрыты"
        }
    }

/** Правда экрана и правда вслух расходятся только у защиты — и экран об этом предупреждает. */
internal fun outcomeAside(outcome: VoteOutcome, alive: Int): String? = when (outcome) {
    is VoteOutcome.Skipped -> "за пропуск ${outcome.votesFor} из $alive · день закрыт, никто не уходит"
    is VoteOutcome.Decided -> when (outcome.step.reason) {
        VoteEnd.PROTECTED -> "вслух: никто не уходит"
        VoteEnd.NOBODY_VOTED -> "никто не уходит, день закончен"
        VoteEnd.TIE_UNRESOLVED -> "никто не уходит"
        VoteEnd.ELIMINATED -> null
    }
}

private fun seatWithName(seat: SeatNo, players: List<PlayerState>): String {
    val name = players.firstOrNull { it.seat == seat }?.name.orEmpty()
    return if (name.isBlank()) seat.value.toString() else "${seat.value} — $name"
}
