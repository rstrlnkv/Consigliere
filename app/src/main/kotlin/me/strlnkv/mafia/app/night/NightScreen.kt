package me.strlnkv.mafia.app.night

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import me.strlnkv.mafia.app.common.FactionGlyph
import me.strlnkv.mafia.app.common.MafiaButton
import me.strlnkv.mafia.app.common.MafiaOutlinedButton
import me.strlnkv.mafia.app.common.ReasonNote
import me.strlnkv.mafia.app.common.SeatGrid
import me.strlnkv.mafia.app.common.SeatTile
import me.strlnkv.mafia.app.common.factionColor
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.RevealedInfo
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.SeatNo

/**
 * Мастер ночи. **Плитки прижаты к низу, над кнопками** (§7): большой палец достаёт нижнюю
 * треть экрана не сгибаясь, верхнюю — только перехватом телефона, а перехват в темноте это
 * выпущенный телефон.
 *
 * Ритм задан в [NightRhythm] и закреплён по высоте весь, до последнего слота. Смысл именно
 * в закреплении: **сетка обязана стоять на одном месте все шесть шагов ночи**, иначе
 * выученная позиция места перестаёт быть выученной. Поэтому реплика, подпись действия
 * и вопрос сидят в слотах 76 / 18 / 26 и не растут за содержимым, а слот ответа проверки
 * стоит на шагах `CHECK` даже пустым.
 *
 * Движение: выбор плитки — 0 мс. Переход шага — 120 мс кроссфейд только текста реплики;
 * сетка не двигается, потому что тут её не пересобирают — `SeatGrid` получает новый список
 * `tiles` с теми же местами в тех же ячейках.
 *
 * «Закончить ночь» здесь нет ни в каком виде — только кнопка «Доска».
 */
@Composable
fun NightScreen(
    prompt: NightPrompt,
    wakeStack: List<WakeItem>,
    hasCheckStep: Boolean,
    players: List<PlayerState>,
    catalog: RoleCatalog,
    onChoose: (SeatNo) -> Unit,
    onNext: () -> Unit,
    onOpenBoard: () -> Unit,
    onRaiseShield: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val copy = nightCopy(prompt, catalog)
    val columns = phaseColumns(wakeStack)
    val longestColumn = columns.maxOfOrNull { it.items.size } ?: 0

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // Раскладка решается по столу и экрану — и никогда по тому, какой шаг сейчас открыт:
        // `hasCheckStep` спрашивает, бывают ли в этой ночи проверки, а не идёт ли проверка
        // сейчас. Иначе шапка перестраивалась бы посреди ночи, а вместе с ней ехала сетка.
        val fit = NightRhythm.fit(maxHeight, players.size, hasCheckStep, longestColumn)

        // Слот ответа держится на всех шагах, когда высоты не хватило: воздуха, который
        // поглотил бы его появление, там уже нет, и без брони сетка прыгала бы на проверке.
        val showAnswer = copy.answerSlot && prompt is NightPrompt.Individual
        val reserveAnswer = showAnswer || (!fit.fits && hasCheckStep)
        val answerSpace = if (reserveAnswer) NightRhythm.ANSWER_SLOT + NightRhythm.GAP_UNDER_ANSWER else 0.dp
        val noticeSpace = if (fit.fits) 0.dp else NightRhythm.NOTICE_SLOT + NightRhythm.GAP_INSIDE_GROUP

        // Сетка занимает то, что осталось, но не больше своего полного роста. Прокручивается
        // она сама: рамка сетки остаётся на месте, едет только её содержимое — поэтому
        // и на коротком экране сетка стоит там же все шесть шагов ночи.
        val gridSpace = maxHeight -
            NightRhythm.headerAndControls(fit.gapAroundGroup, fit.cueSlot, fit.ribbon) -
            answerSpace - noticeSpace
        val gridHeight = NightRhythm.gridHeight(players.size)
            .coerceAtMost(gridSpace.coerceAtLeast(NightRhythm.MIN_GRID))

        Column(modifier = Modifier.fillMaxSize()) {
            Header(
                columns = columns,
                fit = fit,
                copy = copy,
                onRaiseShield = onRaiseShield,
                modifier = Modifier.weight(1f),
            )

            if (!fit.fits) {
                // Короче двух строк `note` на 360 dp: слот 42 dp, и строка, объясняющая, что
                // ничего не срезано, обрезанной быть не может.
                ReasonNote(
                    text = "Стол не помещается целиком. Ничего не срезано — сетка прокручивается.",
                    modifier = Modifier
                        .padding(horizontal = NightRhythm.SIDE_PAD)
                        .height(NightRhythm.NOTICE_SLOT)
                        .clipToBounds(),
                )
                Spacer(Modifier.height(NightRhythm.GAP_INSIDE_GROUP))
            }

            if (reserveAnswer) {
                if (showAnswer) {
                    AnswerSlot(prompt = prompt as NightPrompt.Individual, catalog = catalog)
                } else {
                    Spacer(Modifier.height(NightRhythm.ANSWER_SLOT))
                }
                Spacer(Modifier.height(NightRhythm.GAP_UNDER_ANSWER))
            }

            SeatGrid(
                tiles = tilesFor(prompt, players, catalog, LocalMafiaColors.current),
                onTap = onChoose,
                modifier = Modifier
                    .padding(horizontal = NightRhythm.SIDE_PAD)
                    .fillMaxWidth()
                    .height(gridHeight),
            )

            Spacer(Modifier.height(NightRhythm.GAP_UNDER_GRID))
            Controls(hasStep = prompt !is NightPrompt.None, onOpenBoard = onOpenBoard, onNext = onNext)
            Spacer(Modifier.height(NightRhythm.BOTTOM_PAD))
        }
    }
}

/**
 * Шапка: лента фаз, реплика, подпись действия, вопрос — и воздух под ними.
 *
 * Ширма снимается смахиванием вниз по шапке, а не кнопкой (§9а). Причина в том, **когда**
 * её опускают: кто-то идёт за спиной, ведущий не смотрит на телефон, и по кнопке в этот
 * момент промахиваются. У жеста цели, в которую надо попасть, нет.
 *
 * Жест живёт на шапке, а не на всём экране, чтобы не спорить с сеткой и кнопками под ней:
 * вертикальное смахивание по плиткам означало бы «выбрал не то место», а это дороже.
 */
@Composable
private fun Header(
    columns: List<PhaseColumn>,
    fit: NightRhythm.NightFit,
    copy: NightCopy,
    onRaiseShield: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectVerticalDragGestures { _, dragAmount -> if (dragAmount > 0f) onRaiseShield() }
            },
    ) {
        Spacer(Modifier.height(NightRhythm.TOP_PAD))

        PhaseRibbon(
            columns = columns,
            singleRow = fit.ribbonSingleRow,
            modifier = Modifier.fillMaxWidth().height(fit.ribbon),
        )

        Spacer(Modifier.height(fit.gapAroundGroup))

        // Кроссфейд — только по тексту реплики: слоты под ним неподвижны, и переезжать
        // нечему. Ключ — вся реплика целиком, иначе «Просыпается» мигало бы на каждом шаге.
        AnimatedContent(
            targetState = copy,
            transitionSpec = { fadeIn(tween(120)) togetherWith fadeOut(tween(120)) },
            label = "night-cue",
            modifier = Modifier.padding(horizontal = NightRhythm.SIDE_PAD),
        ) { shown ->
            Column {
                CueSlot(shown, slot = fit.cueSlot, showWakeVerb = fit.showWakeVerb)
                Spacer(Modifier.height(NightRhythm.GAP_INSIDE_GROUP))
                ActionSlot(shown)
            }
        }

        Spacer(Modifier.height(fit.gapAroundGroup))
        QuestionSlot(copy)
        Spacer(Modifier.weight(1f))
    }
}

/**
 * Реплика читается как её произносят: **«Просыпается» тише и сверху, имя группы в полный
 * вес снизу** (§7). Ведущий поднимает глаза на середине фразы и должен поймать именно имя.
 *
 * Слот 76 dp — два ряда по 38, и он обрезает, а не растёт: замеры §7 говорят, что самое
 * длинное слово реплики («Просыпается», 227 dp при доступных 312) переносов не даёт.
 */
@Composable
private fun CueSlot(copy: NightCopy, slot: Dp, showWakeVerb: Boolean) {
    val colors = LocalMafiaColors.current
    // Второй ступенью сжатия уходит именно глагол, а не имя: имя группы — то, ради чего
    // ведущий поднимает глаза, а «Просыпается» он и так произносит наизусть (§7а).
    val verb = copy.wakeVerb.takeIf { showWakeVerb }
    Column(modifier = Modifier.fillMaxWidth().height(slot).clipToBounds()) {
        if (verb != null) {
            Text(
                text = verb,
                style = MafiaType.cue.copy(fontWeight = FontWeight.Normal),
                color = colors.textDim,
                maxLines = 1,
            )
        }
        Text(
            text = copy.who,
            style = MafiaType.cue,
            color = colors.text,
            maxLines = if (verb == null) 1 else 1,
        )
    }
}

/** Подпись действия: «Стреляет», и следом тише — чьё место сейчас спрашивают. */
@Composable
private fun ActionSlot(copy: NightCopy) {
    val colors = LocalMafiaColors.current
    Row(
        modifier = Modifier.fillMaxWidth().height(NightRhythm.ACTION_SLOT).clipToBounds(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (copy.action != null) {
            Text(
                text = copy.action,
                style = MafiaType.label.copy(fontWeight = FontWeight.SemiBold),
                color = colors.text,
                maxLines = 1,
            )
        }
        if (copy.actionTail != null) {
            Text(
                text = " · " + copy.actionTail,
                style = MafiaType.label,
                color = colors.textDim,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun QuestionSlot(copy: NightCopy) {
    Text(
        text = copy.question,
        style = MafiaType.question,
        color = LocalMafiaColors.current.textDim,
        maxLines = 1,
        modifier = Modifier
            .fillMaxWidth()
            .height(NightRhythm.QUESTION_SLOT)
            .padding(horizontal = NightRhythm.SIDE_PAD)
            .clipToBounds(),
    )
}

/**
 * Ответ проверки — самое опасное чтение приложения (§8).
 *
 * Карточка **идентична для обоих исходов**: та же высота, тот же кегль, та же задержка,
 * тот же тактильный отклик; отличаются два слова и форма значка. Игроки читают ведущего
 * по времени, а не по словам, поэтому вспышки, звука и второго цвета здесь нет.
 *
 * Слот стоит на всех шагах `CHECK`, включая те, где цель ещё не выбрана: карточка,
 * приезжающая снизу вместе с ответом, сдвинула бы сетку ровно в тот момент, когда
 * ведущий на неё смотрит.
 *
 * Для крёстного `revealed` уже приходит `RevealedInfo.OfFaction(RED)` — экран не дописывает
 * «на самом деле чёрный»: врать убедительно это работа ведущего, а лишняя строка — ещё одна
 * вещь, на которую он среагирует.
 */
@Composable
private fun AnswerSlot(prompt: NightPrompt.Individual, catalog: RoleCatalog) {
    val colors = LocalMafiaColors.current
    val revealed = prompt.checkResult

    Column(
        modifier = Modifier
            .padding(horizontal = NightRhythm.SIDE_PAD)
            .fillMaxWidth()
            .height(NightRhythm.ANSWER_SLOT)
            .border(1.dp, colors.border, RoundedCornerShape(18.dp))
            .padding(horizontal = 16.dp)
            .clipToBounds(),
        verticalArrangement = Arrangement.Center,
    ) {
        if (revealed != null && prompt.chosen != null) {
            Text(
                text = "${prompt.roleName} проверил место ${prompt.chosen.value}".uppercase(),
                style = MafiaType.micro.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.16.em),
                color = colors.textDim,
                maxLines = 1,
            )
            Spacer(Modifier.height(7.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (revealed is RevealedInfo.OfFaction) {
                    FactionGlyph(
                        faction = revealed.faction,
                        color = factionColor(revealed.faction),
                        modifier = Modifier.padding(end = 13.dp),
                    )
                }
                Text(
                    text = revealedText(revealed, catalog),
                    style = MafiaType.answer,
                    color = colors.text,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Управление шагом — M (56), прижато к нижнему краю. Слепое попадание держится не высотой
 * кнопки, а тем, что «Дальше» занимает две трети ширины и стоит там, где палец её ждёт (§10).
 *
 * Заливка ровно одна: «Дальше». Ночь, в которой шагов нет, показывает единственную кнопку —
 * и тогда главное действие «Доска», потому что свести ночь можно только там.
 */
@Composable
private fun ColumnScope.Controls(hasStep: Boolean, onOpenBoard: () -> Unit, onNext: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = NightRhythm.SIDE_PAD),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (hasStep) {
            MafiaOutlinedButton(text = "Доска", onClick = onOpenBoard)
            Spacer(Modifier.width(12.dp))
            MafiaButton(text = "Дальше", onClick = onNext, modifier = Modifier.weight(1f))
        } else {
            MafiaButton(text = "Доска", onClick = onOpenBoard, modifier = Modifier.weight(1f))
        }
    }
}

/**
 * Текст шапки, собранный из шага. Отдельный тип, а не три ветки вёрстки: слоты одни и те же
 * на всех шагах ночи, и разводить их по веткам значит однажды дать одной ветке лишние 4 dp.
 */
private data class NightCopy(
    val wakeVerb: String?,
    val who: String,
    val action: String?,
    val actionTail: String?,
    val question: String,
    val answerSlot: Boolean,
)

private fun nightCopy(prompt: NightPrompt, catalog: RoleCatalog): NightCopy = when (prompt) {
    is NightPrompt.None -> NightCopy(
        wakeVerb = null,
        who = "Действий этой ночью нет",
        action = null,
        actionTail = null,
        question = "Открой доску, чтобы свести ночь",
        answerSlot = false,
    )

    is NightPrompt.Collective -> {
        val singular = factionActorIsSingular(prompt.faction)
        NightCopy(
            wakeVerb = wakeVerb(singular),
            who = factionActorNoun(prompt.faction),
            action = actionLabel(prompt.action, singular),
            actionTail = null,
            question = questionFor(prompt.action),
            answerSlot = false,
        )
    }

    is NightPrompt.Individual -> {
        val action = catalog.role(prompt.step.roleId).abilities[prompt.step.abilityIndex].action
        NightCopy(
            wakeVerb = wakeVerb(singular = true),
            who = prompt.roleName,
            action = actionLabel(action, singular = true),
            actionTail = buildString {
                append("место ")
                append(prompt.actorSeat.value)
                if (prompt.total > 1) {
                    append(" · ")
                    append(prompt.position)
                    append(" из ")
                    append(prompt.total)
                }
            },
            question = questionFor(action),
            answerSlot = action == ActionKind.CHECK,
        )
    }
}

private fun tilesFor(
    prompt: NightPrompt,
    players: List<PlayerState>,
    catalog: RoleCatalog,
    colors: MafiaColors,
): List<SeatTile> {
    val allowed: List<SeatNo>
    val chosen: SeatNo?
    val actingSeats: List<SeatNo>
    val actingFaction: Faction?

    when (prompt) {
        is NightPrompt.None -> {
            allowed = emptyList()
            chosen = null
            actingSeats = emptyList()
            actingFaction = null
        }
        is NightPrompt.Collective -> {
            allowed = prompt.allowedTargets
            chosen = prompt.chosen
            actingSeats = prompt.wakingSeats
            actingFaction = prompt.faction
        }
        is NightPrompt.Individual -> {
            allowed = prompt.allowedTargets
            chosen = prompt.chosen
            actingSeats = listOf(prompt.actorSeat)
            actingFaction = catalog.role(prompt.step.roleId).faction
        }
    }

    return players.sortedBy { it.seat.value }.map { player ->
        val role = player.roleId?.let(catalog::role)
        SeatTile(
            seatNo = player.seat,
            name = player.name,
            faction = role?.faction,
            dead = !player.alive,
            eligible = player.alive && player.seat in allowed,
            selected = chosen == player.seat,
            actingColor = if (actingFaction != null && player.seat in actingSeats) {
                factionColor(actingFaction, colors)
            } else {
                null
            },
            roleName = role?.name,
        )
    }
}
