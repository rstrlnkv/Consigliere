package me.strlnkv.mafia.app.vote

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.common.GameScreenScale
import me.strlnkv.mafia.app.common.MafiaButton
import me.strlnkv.mafia.app.common.MafiaButtonSize
import me.strlnkv.mafia.app.common.MafiaOutlinedButton
import me.strlnkv.mafia.app.common.ScaledGameScreen
import me.strlnkv.mafia.app.common.SeatGrid
import me.strlnkv.mafia.app.common.SeatNames
import me.strlnkv.mafia.app.common.SeatTile
import me.strlnkv.mafia.app.common.ShieldButton
import me.strlnkv.mafia.app.common.measuredRowsHeight
import me.strlnkv.mafia.app.common.measuredTextHeight
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.SeatNo
import me.strlnkv.mafia.engine.VoteEnd
import me.strlnkv.mafia.engine.VoteStep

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
    names: SeatNames,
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
                    ui = ui,
                    names = names,
                    onCancel = onCancel,
                    onContinue = onContinue,
                )
                ui.awaitingRaiseAll -> RaiseAllQuestion(ui = ui, names = names, onAnswer = onAnswerRaiseAll)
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
                names = names,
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
    // Ширина нужна раньше раскладки: сколько рядов займёт строка, зависит от неё, а слоты
    // обязаны быть посчитаны до того, как сетка встанет на своё место. `maxWidth` здесь —
    // уже ширина за вычетом полей экрана: 312 dp на нарисованных 360.
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val seats = players.size
        val title = VoteRhythm.title(ui.runoff, ui.standing.size)
        val score = VoteRhythm.scoreLine(ui.votesCast, ui.alive.size, ui.remainingVoters.size)

        // Пол в два ряда — из макета: заголовок стоит в слоте на две строки независимо
        // от того, занял он одну или две. Рост сверх пола даёт замер: «Перестрелка ·
        // выставлено 10» при крупном системном шрифте не помещается и в два.
        val titleSlot = maxOf(
            measuredRowsHeight(measurer, density, MafiaType.cue, rows = 2),
            VoteRhythm.titleSlot(title, seats) { text ->
                measuredTextHeight(measurer, density, MafiaType.cue, text, maxWidth)
            },
        )
        val scoreSlot = VoteRhythm.scoreSlot(score, seats) { text ->
            measuredTextHeight(measurer, density, VoteRhythm.scoreStyle, text, maxWidth)
        }
        Column(modifier = Modifier.fillMaxWidth()) {
            // `heightIn`, а не `height`, и никакого `clipToBounds`: закреплённая высота
            // вместе с ножом — это и есть молчаливая обрезка. Слот держит ритм снизу,
            // а если замер промахнулся, текст выйдет за него целым и видимым.
            Box(modifier = Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = titleSlot)) {
                Text(text = title, style = MafiaType.cue, color = LocalMafiaColors.current.text)
            }
            Box(modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = scoreSlot)) {
                Text(text = score, style = VoteRhythm.scoreStyle, color = LocalMafiaColors.current.textDim)
            }
            // Слота под предупреждение здесь больше нет. Он держал строку «Голосов больше,
            // чем игроков за столом», которую с этого экрана **нельзя получить**: голоса
            // вводят поимённо, `castVote` отказывает не-живому и повторному, и сумма весов
            // поданных не превосходит суммы весов живых по построению (доказано перебором
            // всех раскладок в `VoteControllerTest`). Пустой слот стоил высоты на каждом
            // голосовании ради сообщения, которого не бывает.
            Spacer(Modifier.height(16.dp))
        }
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

    MafiaButton(
        text = "Подвести круг",
        onClick = onFinishRound,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    )

    // Кнопки нет вовсе, если стол правила не включал: ведущему нечего предлагать городу.
    if (ui.skipOffered) {
        MafiaOutlinedButton(
            text = "Не голосовать",
            onClick = onAskSkip,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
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
        // Счёт поднятых рук меняется под пальцем ведущего — от «за пропуск 0» до «за
        // пропуск 10», — и вместе с числом знаков меняется число рядов. Слот снят
        // с самой широкой строки счёта, какую этот стол может показать.
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val measurer = rememberTextMeasurer()
            val density = LocalDensity.current
            val score = VoteRhythm.skipScoreLine(chosen.size, ui.alive.size, ui.skipNeeded)
            val scoreSlot = VoteRhythm.skipScoreSlot(score, players.size) { text ->
                measuredTextHeight(measurer, density, VoteRhythm.scoreStyle, text, maxWidth)
            }
            val ruleSlot = measuredTextHeight(measurer, density, MafiaType.micro, VoteRhythm.SKIP_RULE, maxWidth)
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .heightIn(min = scoreSlot),
                ) {
                    Text(text = score, style = VoteRhythm.scoreStyle, color = LocalMafiaColors.current.textDim)
                }
                // Строка стоит всегда и не зависит ни от одного состояния листа, поэтому слот
                // у неё — просто её собственный замер: расти ей неоткуда, кроме системного
                // масштаба, а под ним она вырастет вместе со слотом.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, bottom = 16.dp)
                        .heightIn(min = ruleSlot),
                ) {
                    Text(
                        text = VoteRhythm.SKIP_RULE,
                        style = MafiaType.micro,
                        color = LocalMafiaColors.current.textDim,
                    )
                }
            }
        }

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
            MafiaOutlinedButton(text = "Отмена", onClick = onCancel, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            MafiaButton(
                text = "Подвести · ${chosen.size}",
                onClick = { onConfirm(chosen) },
                modifier = Modifier.weight(1f),
            )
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
    names: SeatNames,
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
        // Лист открывают по нескольким кандидатам за круг, и сетка внутри него обязана
        // стоять на месте между открытиями: «Кто голосует за Александру» и «Кто голосует
        // за Яна» — разной высоты. Набор известен заранее: это выставленные места круга.
        // Имя в винительном, без номера (§9г): номер сетка уже сообщает позицией.
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val measurer = rememberTextMeasurer()
            val density = LocalDensity.current
            val title = VoteRhythm.voterPickerTitle(names.accusative(candidate))
            val titleSlot = VoteRhythm.voterPickerTitleSlot(
                current = title,
                others = VoteRhythm.voterPickerTitles(ui.standing) { seat -> names.accusative(seat) },
            ) { text -> measuredTextHeight(measurer, density, MafiaType.cue, text, maxWidth) }

            Box(modifier = Modifier.fillMaxWidth().heightIn(min = titleSlot)) {
                Text(text = title, style = MafiaType.cue, color = LocalMafiaColors.current.text)
            }
        }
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
            MafiaOutlinedButton(text = "Отмена", onClick = onCancel, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            MafiaButton(
                text = "Готово · ${chosen.sumOf { ui.weights[it] ?: 1 }}",
                onClick = { onConfirm(chosen) },
                modifier = Modifier.weight(1f),
            )
        }
    }
    }
}

@Composable
private fun ColumnScope.RaiseAllQuestion(
    ui: VoteUiState,
    names: SeatNames,
    onAnswer: (Boolean) -> Unit,
) {
    Column(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center) {
        Text(text = "Равенство второй раз", style = MafiaType.cue, color = LocalMafiaColors.current.text)
        Text(
            text = "Город поднимает всех: " + ui.raiseAllCandidates.joinToString(" и ") { names.accusative(it) } + "?",
            style = MafiaType.question,
            color = LocalMafiaColors.current.textDim,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
    Row(modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
        // Ступень L — единственная её кнопка в приложении: рост 96 стоял здесь и до
        // лесенки, только своим числом и с кеглем реплики. Кегль теперь тоже ступени —
        // 22 вместо 34: лесенка держит высоту и кегль одной парой, и вынуть из неё
        // половину значило бы завести шкалу, которой никто не следует (§4).
        MafiaButton(
            text = "Да",
            onClick = { onAnswer(true) },
            size = MafiaButtonSize.L,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        MafiaOutlinedButton(
            text = "Нет",
            onClick = { onAnswer(false) },
            size = MafiaButtonSize.L,
            modifier = Modifier.weight(1f),
        )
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
    ui: VoteUiState,
    names: SeatNames,
    onCancel: () -> Unit,
    onContinue: () -> Unit,
) {
    val outcome = checkNotNull(ui.outcome)
    Column(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center) {
        Text(text = outcomeTitle(outcome, ui.leaders, names), style = MafiaType.result, color = LocalMafiaColors.current.text)
        outcomeAside(outcome, ui.alive.size)?.let { aside ->
            Text(text = aside, style = MafiaType.body, color = LocalMafiaColors.current.textDim, modifier = Modifier.padding(top = 12.dp))
        }
    }
    Row(modifier = Modifier.fillMaxWidth()) {
        // S — тот же рост, что у этой подписи в мастере ночи: отмена там и отмена здесь
        // это одно действие, и разной высоты у него быть не должно. Две строки — не
        // украшение: на узком телефоне половина ряда не держит подпись в одну, и обрезать
        // её было бы хуже, чем дать ряду вырасти.
        MafiaOutlinedButton(
            text = "отменить голосование",
            onClick = onCancel,
            size = MafiaButtonSize.S,
            maxLines = 2,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        MafiaButton(text = "Дальше", onClick = onContinue, modifier = Modifier.weight(1f))
    }
}

/**
 * Пять исходов — пять фраз (спека §6). Четыре причины `VoteEnd` и отказ города голосовать,
 * которого среди них нет: «город отказался» — не «никто не уходит», это несостоявшийся
 * выбор. `PROTECTED` называет прикрытого поимённо: `Decided` при защите отдаёт пустой
 * список изгнанных, и без лидеров круга сказать было бы нечего, кроме общего
 * «никто не уходит», — а это уже другая фраза, чужая.
 */
internal fun outcomeTitle(outcome: VoteOutcome, leaders: List<SeatNo>, names: SeatNames): String =
    when (outcome) {
        is VoteOutcome.Skipped -> "Город отказался голосовать"
        is VoteOutcome.Decided -> decidedTitle(outcome.step, leaders, names)
    }

private fun decidedTitle(result: VoteStep.Decided, leaders: List<SeatNo>, names: SeatNames): String =
    when (result.reason) {
        VoteEnd.ELIMINATED -> {
            val who = result.eliminated.joinToString(" и ") { names.nominative(it) }
            if (result.eliminated.size == 1) "Уходит $who" else "Уходят $who"
        }
        VoteEnd.NOBODY_VOTED -> "Рук не поднял никто"
        VoteEnd.TIE_UNRESOLVED -> "Равенство второй раз, город не поднимает"
        // «Под защитой», а не «$who прикрыт»: с именем вместо номера род стал виден,
        // и «Лена прикрыт» читалось бы ошибкой. Оборот без рода и без числа заодно
        // избавил строку от второй ветки на двоих прикрытых.
        VoteEnd.PROTECTED -> "Под защитой: " + leaders.joinToString(" и ") { names.nominative(it) }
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


