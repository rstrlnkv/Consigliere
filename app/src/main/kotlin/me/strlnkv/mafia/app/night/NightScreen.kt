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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import me.strlnkv.mafia.app.common.FactionGlyph
import me.strlnkv.mafia.app.common.GameFontScaleRefusal
import me.strlnkv.mafia.app.common.MafiaButton
import me.strlnkv.mafia.app.common.MafiaButtonSize
import me.strlnkv.mafia.app.common.MafiaOutlinedButton
import me.strlnkv.mafia.app.common.PinnedSlot
import me.strlnkv.mafia.app.common.ReasonNote
import me.strlnkv.mafia.app.common.SeatGrid
import me.strlnkv.mafia.app.common.SeatNames
import me.strlnkv.mafia.app.common.SeatTile
import me.strlnkv.mafia.app.common.ShieldButton
import me.strlnkv.mafia.app.common.factionColor
import me.strlnkv.mafia.app.common.gameSlotRefusal
import me.strlnkv.mafia.app.common.measuredRowsHeight
import me.strlnkv.mafia.app.common.pinnedToSlot
import me.strlnkv.mafia.app.common.seatGridForm
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaColors
import me.strlnkv.mafia.app.theme.MafiaSpring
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
 * Помещается ли текст в эти три слота, решает **замер, а не порог**: высота меряется
 * `TextMeasurer` до раскладки и сравнивается со слотом. Ни `clipToBounds`, ни жёсткая
 * `height` на них не стоят — это и есть молчаливая обрезка, а вместо неё экран отказывает
 * словами и предлагает выход.
 *
 * Движение: выбор плитки — 0 мс. Переход шага — 120 мс кроссфейд только текста реплики;
 * сетка не двигается, потому что тут её не пересобирают — `SeatGrid` получает новый список
 * `tiles` с теми же местами в тех же ячейках.
 *
 * «Закончить ночь» здесь нет ни в каком виде — только кнопка «Доска».
 *
 * **Отмена голосования — здесь, и это не «отмена ночи».** Ведущий узнаёт об ошибке
 * в подсчёте через минуту после того, как ушёл в ночь, и он в этот момент стоит на первом
 * шаге мастера. Строка стоит, только пока [undoVoteDay] есть, и возвращает партию в тот день;
 * «отменить сведение» живёт на разборе и снимает совсем другое событие. Кнопка стоит
 * в шапке, а не в нижнем ряду: там «Дальше», и промах по ней в темноте стоил бы дня.
 *
 * Возврат на шаг назад живёт в том же нижнем ряду, что и «Дальше», и по той же причине:
 * жмут его сразу после промаха по «Дальше», в темноте и не глядя, — то есть тем же пальцем
 * и в той же трети экрана. Стрелка в шапке была бы перехватом телефона, а перехват
 * в темноте это выпущенный телефон.
 */
@Composable
fun NightScreen(
    prompt: NightPrompt,
    wakeStack: List<WakeItem>,
    hasCheckStep: Boolean,
    players: List<PlayerState>,
    names: SeatNames,
    catalog: RoleCatalog,
    canGoBack: Boolean,
    /** День, голосование которого ещё можно снять, — или `null`, когда снимать нечего. */
    undoVoteDay: Int?,
    onChoose: (SeatNo) -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
    onOpenBoard: () -> Unit,
    onUndoVote: () -> Unit,
    onRaiseShield: () -> Unit,
    onIgnoreScale: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val copy = nightCopy(prompt, catalog, names)
    val columns = phaseColumns(wakeStack)

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // Раскладка решается по столу и экрану — и никогда по тому, какой шаг сейчас открыт:
        // `hasCheckStep` спрашивает, бывают ли в этой ночи проверки, а не идёт ли проверка
        // сейчас. Иначе шапка перестраивалась бы посреди ночи, а вместе с ней ехала сетка.
        // Вместимость слота считается **по измеренной высоте текста**, а не по кеглю,
        // умноженному на масштаб (§7): до Android 14 масштаб линеен, с Android 14 крупные
        // кегли растут медленнее мелких, и число, верное на одной стороне границы, ложно
        // на другой. Замер верен на обеих — и он же, а не константа, входит в ритм.
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val rows = slotRows(measurer, density)
        // Строка «отменить голосование» снимается с экрана **до** расчёта, а не
        // вычитается потом у одной сетки: иначе на низком экране лестница и строка
        // «стол не помещается» считали бы по высоте, которой уже нет, и шапка наехала бы
        // на сетку молча. Внутри ночи величина не меняется — до «Закончить ночь» партия
        // стоит на месте, — поэтому и раскладка на всех шагах ночи одна и та же.
        val available = NightRhythm.availableFor(maxHeight, undoVoteDay != null)
        val fit = NightRhythm.fit(available, players.size, hasCheckStep, maxWidth, rows)

        // Отказ с выходом показывается **только когда виноват системный масштаб**: тот же
        // расчёт прогоняется на масштабе 1.0, и если там стол помещается, кнопка «не
        // масштабировать игровые экраны» действительно чинит экран. Если не помещается
        // и там — виноват телефон, а не шрифт, и врать ведущему кнопкой нельзя: он получит
        // строку «стол не помещается» и прокручиваемую сетку.
        val unscaled = slotRows(measurer, Density(density.density, fontScale = 1f))
        val fitsUnscaled = NightRhythm.fit(available, players.size, hasCheckStep, maxWidth, unscaled).fits
        if (!fit.fits && fitsUnscaled) {
            GameFontScaleRefusal(
                title = "Мастер ночи не помещается",
                reason = gameSlotRefusal(
                    listOf(
                        PinnedSlot("реплика", NightRhythm.CUE_SLOT, rows.cueTwoRows),
                        PinnedSlot("подпись действия", NightRhythm.ACTION_SLOT, rows.actionSlot),
                        PinnedSlot("вопрос", NightRhythm.QUESTION_SLOT, rows.questionSlot),
                    ),
                ) ?: "Системный шрифт вырос настолько, что сетке мест не осталось высоты.",
                onIgnoreScale = onIgnoreScale,
            )
            return@BoxWithConstraints
        }

        // Слот ответа держится на **всех** шагах ночи, в которой проверки бывают, — и пустует,
        // пока шаг не проверка. Иначе сетка едет между шагами: ровно это и показал прогон
        // на 411 × 731, где на шагах дона и шерифа плитка ужималась с 78 до 57, а первый ряд
        // уезжал на 84 dp вниз. Ритм это уже считал так (`fit` берёт `hasCheckStep`, а не
        // «идёт ли проверка сейчас») — расходилась только отрисовка.
        val showAnswer = copy.answerSlot && prompt is NightPrompt.Individual
        val reserveAnswer = hasCheckStep
        // Слот строки «не помещается» считается по её содержимому и ширине экрана: на 320 dp
        // та же фраза встаёт в три ряда вместо двух (§7а).
        val noticeSpace = if (fit.fits) {
            0.dp
        } else {
            NightRhythm.noticeSlot(maxWidth, LocalDensity.current.fontScale) + NightRhythm.GAP_INSIDE_GROUP
        }

        // Форма сетки считается **здесь и один раз**, и та же самая уезжает в `SeatGrid`:
        // ширину задаёт экран, высоту — остаток (§7а). Пока правило стояло в двух местах,
        // оно разошлось на широком экране, а разъехавшись, дало сетку, съехавшую между
        // шагами, — то единственное, чего §7 не разрешает.
        val gridSpace = (NightRhythm.gridSpace(available, reserveAnswer, fit) - noticeSpace)
            .coerceAtLeast(NightRhythm.MIN_GRID)
        val grid = seatGridForm(players.size, maxWidth - NightRhythm.SIDE_PAD * 2, gridSpace)

        Column(modifier = Modifier.fillMaxSize()) {
            Header(
                columns = columns,
                fit = fit,
                copy = copy,
                undoVoteDay = undoVoteDay,
                onUndoVote = onUndoVote,
                onRaiseShield = onRaiseShield,
                modifier = Modifier.weight(1f),
            )

            if (!fit.fits) {
                // Высоту строка берёт свою, без слота и без `clipToBounds`: место под неё
                // выше уже посчитано, а нож ей не нужен ни при каком промахе расчёта —
                // строку, объясняющую, что ничего не срезано, срезать нельзя.
                ReasonNote(
                    text = NightRhythm.NOTICE,
                    modifier = Modifier.padding(horizontal = NightRhythm.SIDE_PAD),
                )
                Spacer(Modifier.height(NightRhythm.GAP_INSIDE_GROUP))
            }

            if (reserveAnswer) {
                if (showAnswer) {
                    AnswerSlot(prompt = prompt as NightPrompt.Individual, catalog = catalog, names = names)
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
                    .height(grid.height),
                form = grid,
            )

            Spacer(Modifier.height(NightRhythm.GAP_UNDER_GRID))
            Controls(
                hasStep = prompt is NightPrompt.Collective || prompt is NightPrompt.Individual,
                canGoBack = canGoBack,
                onBack = onBack,
                onOpenBoard = onOpenBoard,
                onNext = onNext,
            )
            Spacer(Modifier.height(NightRhythm.BOTTOM_PAD))
        }
    }
}

/**
 * Замер трёх закреплённых слотов: по одной строке каждого стиля.
 *
 * Меряется строка, а не текст шага: решение обязано зависеть от стиля и системного масштаба,
 * но не от того, какое слово стоит на экране сейчас, — иначе шапка перестраивалась бы
 * посреди ночи, а §7 держится ровно на том, что она не перестраивается.
 */
@Composable
private fun slotRows(measurer: TextMeasurer, density: Density): NightRhythm.SlotRows =
    NightRhythm.SlotRows(
        cueRow = measuredRowsHeight(measurer, density, MafiaType.cue, rows = 1),
        action = measuredRowsHeight(measurer, density, MafiaType.label, rows = 1),
        question = measuredRowsHeight(measurer, density, MafiaType.question, rows = 1),
    )

/**
 * Шапка: лента фаз с кнопкой ширмы, реплика, подпись действия, вопрос — и воздух под ними.
 *
 * **Ширма поднимается и кнопкой, и жестом, и кнопка здесь главнее.** Жест — смахивание вниз
 * по шапке — хорош ровно тем, что у него нет цели, в которую надо попасть: кто-то идёт
 * за спиной, ведущий не смотрит на телефон, и по кнопке в этот момент промахиваются.
 * Но **жесту нельзя научиться, не зная о нём**, а на раздаче и голосовании ширму поднимают
 * кнопкой «Скрыть» в верхнем углу. Одно действие, вызываемое по-разному на соседних экранах,
 * в темноте стоит дороже, чем сэкономленное место, — поэтому кнопка стоит на всех трёх,
 * а жест остаётся вторым способом для тех, кто его нашёл.
 *
 * Жест живёт на шапке, а не на всём экране, чтобы не спорить с сеткой и кнопками под ней:
 * вертикальное смахивание по плиткам означало бы «выбрал не то место», а это дороже.
 *
 * **Кнопка не стоила ритму ни одного dp**: она делит строку с лентой фаз, а не заводит свою.
 * Лента и так уезжает за правый край и прокручивается — её ширина ничего не обещает, —
 * а высота строки по-прежнему `fit.ribbon`, и сетка под шапкой не сдвинулась.
 */
@Composable
private fun Header(
    columns: List<PhaseColumn>,
    fit: NightRhythm.NightFit,
    copy: NightCopy,
    undoVoteDay: Int?,
    onUndoVote: () -> Unit,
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

        Row(
            modifier = Modifier.fillMaxWidth().height(fit.ribbon),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PhaseRibbon(
                columns = columns,
                singleRow = fit.ribbonSingleRow,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            // Поле 24 — то же, что у всей шапки; свои 12 кнопка добирает сама, и «Скрыть»
            // встаёт от края ровно там же, где на раздаче и голосовании.
            ShieldButton(onRaise = onRaiseShield, modifier = Modifier.padding(end = NightRhythm.SIDE_PAD))
        }

        Spacer(Modifier.height(fit.gapAroundGroup))

        // Кроссфейд — только по тексту реплики: слоты под ним неподвижны, и переезжать
        // нечему. Ключ — вся реплика целиком, иначе «Просыпается» мигало бы на каждом шаге.
        AnimatedContent(
            targetState = copy,
            transitionSpec = {
                fadeIn(MafiaSpring.FAST_EFFECTS.spec()) togetherWith fadeOut(MafiaSpring.FAST_EFFECTS.spec())
            },
            label = "night-cue",
            modifier = Modifier.padding(horizontal = NightRhythm.SIDE_PAD),
        ) { shown ->
            Column {
                CueSlot(shown, slot = fit.cueSlot, showWakeVerb = fit.showWakeVerb)
                Spacer(Modifier.height(NightRhythm.GAP_INSIDE_GROUP))
                ActionSlot(shown, slot = fit.actionSlot)
            }
        }

        Spacer(Modifier.height(fit.gapAroundGroup))
        QuestionSlot(copy, slot = fit.questionSlot)

        // Отмена голосования стоит в воздухе под вопросом, а не в нижнем ряду: внизу
        // «Дальше», и палец идёт туда вслепую весь мастер. Она же и не исчезает между
        // шагами — до «Закончить ночь» партия не меняется, и снять голосование можно
        // с любого шага ночи; появляющаяся и пропадающая кнопка двигала бы шапку.
        // Размер S — тот же, что у «отменить сведение» на разборе (§4). Номер дня из подписи
        // убран по §9г — его говорит шапка экрана, — и две отмены разводит теперь имя события:
        // здесь снимают голосование, там сведение ночи. Слова разные, экраны разные, и на
        // каждом из них стоит ровно одна из двух.
        if (undoVoteDay != null) {
            Spacer(Modifier.height(NightRhythm.GAP_INSIDE_GROUP))
            MafiaOutlinedButton(
                text = "отменить голосование",
                onClick = onUndoVote,
                size = MafiaButtonSize.S,
                modifier = Modifier.padding(horizontal = NightRhythm.SIDE_PAD),
            )
        }

        Spacer(Modifier.weight(1f))
    }
}

/**
 * Реплика читается как её произносят: **«Просыпается» тише и сверху, имя группы в полный
 * вес снизу** (§7). Ведущий поднимает глаза на середине фразы и должен поймать именно имя.
 *
 * Слот 76 dp — два ряда по 38, и он **не режет**: замер §7 говорит, что самое длинное слово
 * реплики («Просыпается», 227 dp при доступных 312) переносов не даёт, а если системный
 * масштаб растит строку выше слота, экран отказывает словами — до того, как что-то срежется.
 */
@Composable
private fun CueSlot(copy: NightCopy, slot: Dp, showWakeVerb: Boolean) {
    val colors = LocalMafiaColors.current
    // Второй ступенью сжатия уходит именно глагол, а не имя: имя группы — то, ради чего
    // ведущий поднимает глаза, а «Просыпается» он и так произносит наизусть (§7а).
    val verb = copy.wakeVerb.takeIf { showWakeVerb }
    // `heightIn`, а не `height`, и никакого `clipToBounds`: закреплённая высота вместе
    // с ножом — это и есть молчаливая обрезка, против которой написан весь §7. Слот держит
    // ритм снизу, а если замер выше промахнулся, текст выйдет за него целым и видимым.
    Column(modifier = Modifier.fillMaxWidth().heightIn(min = slot)) {
        if (verb != null) {
            Text(
                text = verb,
                style = MafiaType.cue.copy(fontWeight = FontWeight.Normal).pinnedToSlot(),
                color = colors.textDim,
                maxLines = 1,
            )
        }
        Text(
            text = copy.who,
            style = MafiaType.cue.pinnedToSlot(),
            color = colors.text,
            maxLines = if (verb == null) 1 else 1,
        )
    }
}

/** Подпись действия: «Стреляет», и следом тише — чьё место сейчас спрашивают. */
@Composable
private fun ActionSlot(copy: NightCopy, slot: Dp) {
    val colors = LocalMafiaColors.current
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = slot),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (copy.action != null) {
            Text(
                text = copy.action,
                style = MafiaType.label.copy(fontWeight = FontWeight.SemiBold).pinnedToSlot(),
                color = colors.text,
                maxLines = 1,
            )
        }
        if (copy.actionTail != null) {
            Text(
                text = " · " + copy.actionTail,
                style = MafiaType.label.pinnedToSlot(),
                color = colors.textDim,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun QuestionSlot(copy: NightCopy, slot: Dp) {
    Text(
        text = copy.question,
        style = MafiaType.question.pinnedToSlot(),
        color = LocalMafiaColors.current.textDim,
        maxLines = 1,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = slot)
            .padding(horizontal = NightRhythm.SIDE_PAD),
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
private fun AnswerSlot(prompt: NightPrompt.Individual, catalog: RoleCatalog, names: SeatNames) {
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
                // §9г: проверенного называют именем, а не координатой — «Шериф проверил
                // Глеба». Номер сетка и так показывает выбранной плиткой.
                text = "${prompt.roleName} проверил ${names.accusative(prompt.chosen)}".uppercase(),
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
 * кнопки, а тем, что «Дальше» занимает большую часть ширины и стоит там, где палец её ждёт (§10).
 *
 * Заливка ровно одна: «Дальше». Ночь, в которой шагов нет, показывает те же кнопки —
 * и тогда главное действие «Доска», потому что свести ночь можно только там.
 *
 * **Ряд стал трёхступенчатым: возврат и «Доска» — S (40), «Дальше» — M (56).** Высоту ряда
 * задаёт «Дальше», поэтому слот [NightRhythm.CONTROLS] остался тем же 56, и сетка над ним
 * не сдвинулась ни на пиксель — это и есть главное требование §7.
 *
 * «Доска» ушла с M на S не ради опрятности, а по ширине: 320 dp дают под ряд 272, «Дальше»
 * просит 111 на текст с паддингами, и три кнопки M там не помещаются — «Дальше» обрезалась
 * до «Даль». Обрезанное главное действие хуже, чем контур на 16 dp ниже. Заодно ступенька
 * стала честнее: **заливка и высота теперь совпадают** — главное действие ровно одно
 * и по цвету, и по росту, а не одно по цвету против двух равновеликих контуров (§4, §10).
 *
 * Стрелка, а не слово: «Назад» стоит ещё 30 dp ширины, и платить за него пришлось бы
 * опять «Дальше». Значка здесь нет — «←» это знак шрифта, такой же, как «·» в подписи
 * действия и «—» на месте нуля голосов; иконки §7 по-прежнему оставляет трём фракционным
 * знакам. Ширина возврата задана явно: `ButtonDefaults.MinWidth` — 58 dp, и под одну
 * стрелку это ровно на десяток больше, чем нужно.
 *
 * На первом шаге возврат недоступен, но **не исчезает**: пропадающая кнопка сдвинула бы
 * два оставшихся действия ровно на первом шаге ночи и переучивала бы палец каждую ночь.
 * Недоступная — контур `hairline` и текст `textInert`, как везде (§4).
 */
@Composable
private fun ColumnScope.Controls(
    hasStep: Boolean,
    canGoBack: Boolean,
    onBack: () -> Unit,
    onOpenBoard: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = NightRhythm.SIDE_PAD),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MafiaOutlinedButton(
            text = "←",
            onClick = onBack,
            enabled = canGoBack,
            size = MafiaButtonSize.S,
            modifier = Modifier.width(BACK_WIDTH),
        )
        Spacer(Modifier.width(12.dp))
        if (hasStep) {
            MafiaOutlinedButton(text = "Доска", onClick = onOpenBoard, size = MafiaButtonSize.S)
            Spacer(Modifier.width(12.dp))
            MafiaButton(text = "Дальше", onClick = onNext, modifier = Modifier.weight(1f))
        } else {
            MafiaButton(text = "Доска", onClick = onOpenBoard, modifier = Modifier.weight(1f))
        }
    }
}

/** Ширина возврата: одна стрелка и зона касания, а не `ButtonDefaults.MinWidth` в 58 dp. */
private val BACK_WIDTH = 48.dp

/**
 * Текст шапки, собранный из шага. Отдельный тип, а не три ветки вёрстки: слоты одни и те же
 * на всех шагах ночи, и разводить их по веткам значит однажды дать одной ветке лишние 4 dp.
 */
internal data class NightCopy(
    val wakeVerb: String?,
    val who: String,
    val action: String?,
    val actionTail: String?,
    val question: String,
    val answerSlot: Boolean,
)

/**
 * **Два состояния без шага, и слова у них разные.** Шага нет и в ночи знакомства, и на выходе
 * из мастера, но сказать про них одно и то же значит соврать в половине случаев: в первой
 * действий правда не было, во второй ведущий только что ввёл заявки, доска их показывает,
 * и они ждут «Закончить ночь».
 */
internal fun nightCopy(prompt: NightPrompt, catalog: RoleCatalog, names: SeatNames): NightCopy = when (prompt) {
    is NightPrompt.Empty -> NightCopy(
        wakeVerb = null,
        who = "Действий этой ночью нет",
        action = null,
        actionTail = null,
        question = "Открой доску, чтобы свести ночь",
        answerSlot = false,
    )

    is NightPrompt.Done -> NightCopy(
        wakeVerb = null,
        who = "Заявки собраны",
        action = null,
        actionTail = null,
        question = "Открой доску, чтобы закончить ночь",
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
                // Кто именно из носителей роли встал сейчас — имя, а не номер (§9г):
                // где он сидит, сетка под репликой показывает подсвеченной плиткой.
                append(names.nominative(prompt.actorSeat))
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

/**
 * Плитки мастера ночи.
 *
 * **Фракция сюда не попадает ни у одного места.** Значок фракции на плитке — 10 dp в углу,
 * и синий ромб выдаёт мафию не хуже слова: плитка читается через плечо соседа, ровно поэтому
 * §5 запретил на ней знак роли. Открытая фракция обходила этот запрет с другой стороны —
 * и заодно обесценивала проверку: «мафии нет» ничего не сообщает ведущему, который видит
 * цвет на плитке.
 *
 * Фракция появляется на плитке **двумя способами, и оба временные**: линейкой по нижнему краю
 * у того, кто действует на этом шаге ([SeatTile.actingColor], он независим от `faction`),
 * и ответом проверки — на той плитке, которую только что проверили. Открытый стол живёт
 * на доске, в разборе ночи и на конце партии: доска и разбор — для ведущего, конец партии —
 * для всех.
 *
 * `roleName` при этом остаётся: он рисуется только под долгим нажатием и исчезает
 * при отпускании (§5), то есть его показывают, а не оставляют висеть.
 */
internal fun tilesFor(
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
        NightPrompt.Empty, NightPrompt.Done -> {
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
