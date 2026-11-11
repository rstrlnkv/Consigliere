package me.strlnkv.mafia.app.night

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.common.AbilityWords
import me.strlnkv.mafia.app.common.FactionGlyph
import me.strlnkv.mafia.app.common.FactionWords
import me.strlnkv.mafia.app.common.GameFontScaleRefusal
import me.strlnkv.mafia.app.common.GameTypeScale
import me.strlnkv.mafia.app.common.LocalGameTypeScale
import me.strlnkv.mafia.app.common.MafiaButton
import me.strlnkv.mafia.app.common.MafiaButtonSize
import me.strlnkv.mafia.app.common.MafiaOutlinedButton
import me.strlnkv.mafia.app.common.PhaseColumn
import me.strlnkv.mafia.app.common.PhaseRibbon
import me.strlnkv.mafia.app.common.phaseWords
import me.strlnkv.mafia.app.common.PinnedSlot
import me.strlnkv.mafia.app.common.RIBBON_SAMPLE
import me.strlnkv.mafia.app.common.RibbonRoleStyle
import me.strlnkv.mafia.app.common.RibbonTitleStyle
import me.strlnkv.mafia.app.common.SeatGrid
import me.strlnkv.mafia.app.common.SeatTile
import me.strlnkv.mafia.app.common.undoWords
import me.strlnkv.mafia.app.common.WakeItem
import me.strlnkv.mafia.app.common.abilityWords
import me.strlnkv.mafia.app.common.actingRulerShown
import me.strlnkv.mafia.app.common.cadenceLabel
import me.strlnkv.mafia.app.common.factionActorNoun
import me.strlnkv.mafia.app.common.factionColor
import me.strlnkv.mafia.app.common.factionWords
import me.strlnkv.mafia.app.common.gameSlotRefusal
import me.strlnkv.mafia.app.common.mafiaButtonTextStyle
import me.strlnkv.mafia.app.common.measuredRowsHeight
import me.strlnkv.mafia.app.common.measuredTextHeight
import me.strlnkv.mafia.app.common.measuredTextWidth
import me.strlnkv.mafia.app.common.phaseColumns
import me.strlnkv.mafia.app.common.pinnedToSlot
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaColors
import me.strlnkv.mafia.app.vote.VoteRhythm
import me.strlnkv.mafia.engine.Ability
import me.strlnkv.mafia.engine.ActionKind
import me.strlnkv.mafia.engine.Actor
import me.strlnkv.mafia.engine.Cadence
import me.strlnkv.mafia.engine.Faction
import me.strlnkv.mafia.engine.NightStep
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.RevealedInfo
import me.strlnkv.mafia.engine.Reveals
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.SeatNo

/**
 * Мастер ночи. **Плитки прижаты к низу, над кнопками**
 * ([[the-game-screens-on-any-phone#The seat grid stands at the bottom, above the buttons]]): большой палец достаёт нижнюю
 * треть экрана не сгибаясь, верхнюю — только перехватом телефона, а перехват в темноте это выпущенный телефон.
 *
 * Ритм задан в [NightRhythm] и закреплён по высоте весь, до последнего слота. Смысл именно
 * в закреплении: **сетка обязана стоять на одном месте все шесть шагов ночи**, иначе
 * выученная позиция места перестаёт быть выученной. Поэтому реплика, подпись действия
 * и вопрос сидят в слотах 76 / 18 / 26 и **не растут за текущим шагом**, а слот ответа
 * проверки стоит на шагах `CHECK` даже пустым.
 *
 * Закреплено — не значит «назначено числом»: 76 / 18 / 26 это **пол**, а высоту слота даёт
 * замер по всем шагам ночи разом. Слот держит то, что покажет любой из них, — и потому
 * от текущего одинаково не зависит.
 *
 * Помещается ли текст в эти три слота, решает **замер, а не порог**, и меряется он
 * `TextMeasurer` до раскладки — **по обеим осям**. Ширина входит в замер наравне с масштабом:
 * перенос это ответ про ширину, и без неё вопрос «сколько тут строк» задать нельзя. Ни
 * `clipToBounds`, ни жёсткая `height`, ни `maxLines` на слотах не стоят — все трое режут
 * молча, первые два снизу, третий справа.
 *
 * Движения нет нигде: шаг сменяется кадром. Сетка при этом не пересобирается — `SeatGrid`
 * получает новый список `tiles` с теми же местами в тех же ячейках.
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
    players: List<PlayerState>,
    catalog: RoleCatalog,
    /** Партия и ночь — зерно ночного вопроса: одна и та же ночь всегда звучит одинаково. */
    gameId: String,
    night: Int,
    canGoBack: Boolean,
    /** День, голосование которого ещё можно снять, — или `null`, когда снимать нечего. */
    undoVoteDay: Int?,
    onChoose: (SeatNo) -> Unit,
    onNext: () -> Unit,
    canFinishNight: Boolean,
    onFinishNight: () -> Unit,
    onBack: () -> Unit,
    onOpenBoard: () -> Unit,
    onUndoVote: () -> Unit,
    onIgnoreScale: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Task 19, Stage 3, part A: resolved once here, where there is a composition, and handed
    // down to the plain functions this composable calls (`nightCopy`, `checkAnswer`, and
    // `slotRows` below it) — the same shape `abilityWords()` already draws on this line. The
    // screen's own words (the scale refusal, the bottom row, the empty/done copy — part C) are
    // read from the same object below, rather than resolved a second time.
    val nightScreenWords = nightWords()
    val factionWords = factionWords()
    val copy = nightCopy(prompt, catalog, gameId, night, abilityWords(), nightScreenWords, factionWords)
    val columns = phaseColumns(wakeStack, phaseWords())

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // Раскладка решается по столу и экрану — и никогда по тому, какой шаг сейчас
        // открыт: иначе шапка перестраивалась бы посреди ночи, а вместе с ней ехала сетка.
        // Ответ проверки живёт в строке вопроса и своего слота не имеет ([[the-game-screens-on-any-phone#A check's answer lives in the question's slot]]),
        // поэтому спрашивать про состав ночи тут больше нечего. Вместимость слота считается **по измеренной высоте текста**, а не по кеглю,
        // умноженному на масштаб: до Android 14 масштаб линеен, с Android 14 крупные
        // кегли растут медленнее мелких, и число, верное на одной стороне границы, ложно
        // на другой. Замер верен на обеих — и он же, а не константа, входит в ритм ([[the-game-screens-on-any-phone#A slot is measured from its text, not computed from its type size]]).
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        // Шкала — по **измеренной доступной высоте**, а не по модели устройства:
        // режим навигации меняет доступное на 24 dp, и модель про это не знает. Берётся
        // высота до вычета строки отмены голосования: шкала — свойство экрана, а не ночи,
        // и меняться от того, есть ли что отменять, она не должна ([[the-game-screens-on-any-phone#Type and slots shrink together below one measured height]]).
        val scale = GameTypeScale.forAvailableHeight(maxHeight)
        val rows = slotRows(measurer, density, scale, maxWidth, catalog, players, gameId, night, nightScreenWords)
        // Строка «отменить голосование» снимается с экрана **до** расчёта, а не
        // вычитается потом у одной сетки: иначе на низком экране лестница и строка
        // «стол не помещается» считали бы по высоте, которой уже нет, и шапка наехала бы
        // на сетку молча. Внутри ночи величина не меняется — до «Закончить ночь» партия
        // стоит на месте, — поэтому и раскладка на всех шагах ночи одна и та же.
        // Нижний ряд меряется **до** расчёта ритма и той же мерой, что и шапка: на 320 dp
        // при крупном системном шрифте три кнопки в строку не встают, и лишнее забирала
        // `maxLines = 1` у «Дальше» — у главного действия шага. Ряд, выросший до двух
        // этажей, обязан заплатить сам, а не отобрать высоту у шапки (`NightControls`).
        val hasStep = prompt is NightPrompt.Collective || prompt is NightPrompt.Individual
        val controls = controlsFit(measurer, density, maxWidth, nightScreenWords)
        val available =
            NightRhythm.availableFor(maxHeight, undoVoteDay != null, controls.height)
        val layout = NightRhythm.layout(available, players.size, maxWidth, rows)

        // **Вести стол приложение не отказывается ни на одном экране**: уступки кончаются полом касания, а не словами
        // ([[the-game-screens-on-any-phone#A short screen is paid for in a fixed order, and refusal is not in it]]). Единственный оставшийся отказ — про
        // системный масштаб, и показывается он **только когда виноват масштаб**: тот же
        // расчёт прогоняется на 1.0, и если плитку туда загнал шрифт, кнопка «не
        // масштабировать игровые экраны» действительно чинит экран. Если плитка зажата
        // полом и без масштаба — виноват телефон, а не шрифт, и врать ведущему кнопкой
        // нельзя: он получит прокручиваемую сетку, а не отказ.
        val unscaled =
            slotRows(
                measurer, Density(density.density, fontScale = 1f), scale, maxWidth,
                catalog, players, gameId, night, nightScreenWords,
            )
        val strainedUnscaled = NightRhythm.layout(available, players.size, maxWidth, unscaled).strained
        if (layout.strained && !strainedUnscaled) {
            GameFontScaleRefusal(
                title = nightScreenWords.scaleRefusalTitle,
                reason = gameSlotRefusal(
                    listOf(
                        PinnedSlot(nightScreenWords.scaleRefusalCueSlotName, NightRhythm.cueSlot(scale), rows.cueTwoRows),
                        PinnedSlot(nightScreenWords.scaleRefusalActionSlotName, NightRhythm.actionSlot(scale), rows.actionSlot),
                        PinnedSlot(nightScreenWords.scaleRefusalQuestionSlotName, NightRhythm.questionSlot(scale), rows.questionSlot),
                    ),
                    stringResource(R.string.common_game_slot_template),
                    stringResource(R.string.common_game_slot_refusal),
                ) ?: nightScreenWords.scaleRefusalFallback,
                onIgnoreScale = onIgnoreScale,
            )
            return@BoxWithConstraints
        }

        CompositionLocalProvider(LocalGameTypeScale provides scale) {
            Column(modifier = Modifier.fillMaxSize()) {
                Header(
                    columns = columns,
                    fit = layout.fit,
                    cramped = layout.headerCramped,
                    ribbonRoles = rows.ribbonRoles,
                    copy = copy,
                    answer = checkAnswer(prompt, copy, catalog, nightScreenWords, factionWords),
                    undoVoteDay = undoVoteDay,
                    onUndoVote = onUndoVote,
                    modifier = Modifier.weight(1f),
                )

                SeatGrid(
                    tiles = tilesFor(prompt, players, catalog, LocalMafiaColors.current),
                    onTap = onChoose,
                    modifier = Modifier
                        .padding(horizontal = NightRhythm.SIDE_PAD)
                        .fillMaxWidth()
                        // Рамка, а не рост: рост сетки поднят полом касания и бывает больше
                        // того, что ей оставила шапка. Разницу забирал бы `Column` у шапки,
                        // стоящей в `weight(1f)`, — и отрезал бы её с конца, то есть у слота
                        // вопроса. Внутри рамки сетка прокручивается ([[the-game-screens-on-any-phone#Where the concessions end, the grid scrolls inside its frame]]).
                        .height(layout.gridBox),
                    form = layout.grid,
                )

                Spacer(Modifier.height(NightRhythm.GAP_UNDER_GRID))
                Controls(
                    hasStep = hasStep,
                    fit = controls,
                    canGoBack = canGoBack,
                    canFinishNight = canFinishNight,
                    onBack = onBack,
                    onOpenBoard = onOpenBoard,
                    onNext = onNext,
                    onFinishNight = onFinishNight,
                    words = nightScreenWords,
                )
                Spacer(Modifier.height(NightRhythm.BOTTOM_PAD))
            }
        }
    }
}

/**
 * Замер закреплённых слотов — **по всем шагам этой ночи разом**.
 *
 * Раньше мерился образец в одну строку каждого стиля, и довод был верным: решение обязано
 * зависеть от стиля и системного масштаба, но не от того, какое слово стоит на экране сейчас.
 * Верным был довод, а не расчёт: образец отвечает «во сколько dp встанет **одна** строка»,
 * а сколько их будет, подразумевалось единицей — и на 320 dp при крупном системном шрифте
 * «Прикрывает · один раз за партию» в одну строку не встаёт. Подразумеваемая единица означала
 * обрезку по правому краю, молча.
 *
 * Максимум по всем шагам ночи довод сохраняет целиком: слот от текущего шага по-прежнему
 * не зависит — он держит то, что покажет любой из них. Это тот же приём, каким считает свой
 * заголовок голосование (`pinnedHeaderSlot`), и та же мысль ([[the-game-screens-on-any-phone#A pinned slot reserves the most it will ever show]]):
 * резервируется максимум, а не фактическое.
 *
 * Ширина в замер входит наравне с масштабом: перенос — это ответ про ширину, и без неё
 * вопрос «сколько тут строк» задать нельзя.
 */
@Composable
private fun slotRows(
    measurer: TextMeasurer,
    density: Density,
    scale: GameTypeScale,
    width: Dp,
    catalog: RoleCatalog,
    players: List<PlayerState>,
    gameId: String,
    night: Int,
    nightWords: NightWords,
): NightRhythm.SlotRows {
    val colors = LocalMafiaColors.current
    val words = abilityWords()
    val faction = factionWords()
    // Замер не зависит ни от шага, ни от чего-либо ещё, что меняется под пальцем: состав
    // стола заморожен на рассадке, ширина и масштаб — свойства экрана. Пересчитывать сотню
    // строк на каждый тап по плитке незачем.
    // Ночь входит в ключ: со сменой ночи меняются фразы, а с ними и самая длинная из них.
    val lines = remember(measurer, density, scale, width, catalog, players, colors, gameId, night, words, nightWords, faction) {
        measuredLines(measurer, density, scale, width, catalog, players, colors, gameId, night, words, nightWords, faction)
    }
    return remember(lines, measurer, density, scale, width) {
    NightRhythm.SlotRows(
        scale = scale,
        cueRow = measuredRowsHeight(measurer, density, scale.cue, rows = 1),
        action = lines.action,
        question = lines.question,
        cue = lines.cue,
        cueNoVerb = lines.cueNoVerb,
        // Лента меряется тем же замерщиком и в тот же расчёт: её высота была числом 36,
        // то есть двумя строками по 18 **при масштабе 1.0**. На 1.5 строка занимает около 27,
        // и вторая роль выглядела срезанной пополам — хотя формально колонка прокручивалась.
        // `measuredTextHeight`, а не `measuredRowsHeight`: второй меряет **закреплённый** слот
        // и снимает у стиля добавочные поля шрифта. Строка ленты закреплённой не является —
        // она рисуется обычным `Text` со своим интерлиньяжем, и мерить её надо так же,
        // как рисуют ([[the-game-screens-on-any-phone#A slot is measured from its text, not computed from its type size]]), иначе полоса ужмётся на пять dp воздуха.
        ribbonHeadRow = measuredTextHeight(measurer, density, RibbonTitleStyle, RIBBON_SAMPLE, width),
        ribbonRow = measuredTextHeight(measurer, density, RibbonRoleStyle, RIBBON_SAMPLE, width),
    )
    }
}

/** Что намерено у трёх закреплённых строк шапки. */
private data class MeasuredLines(val cue: Dp, val cueNoVerb: Dp, val action: Dp, val question: Dp)

/**
 * Сколько высоты просит каждая из трёх строк на самом высоком из шагов ночи.
 *
 * Ширина берётся та же, на которой строку и рисуют: шапка стоит в полях [NightRhythm.SIDE_PAD]
 * с обеих сторон, а строка ответа проверки уступает начало знаку фракции — и знак этот занимает
 * ширину, которой строке уже не досталось.
 *
 * Тексты собираются **теми же функциями, что и рисуются** (`nightCopy`, `checkAnswer`,
 * [actionLine]): второй набор строк, написанный ради замера, разошёлся бы с первым молча —
 * ровно так, как разошлись бы два определения группы.
 */
private fun measuredLines(
    measurer: TextMeasurer,
    density: Density,
    scale: GameTypeScale,
    width: Dp,
    catalog: RoleCatalog,
    players: List<PlayerState>,
    colors: MafiaColors,
    // Зерно вопроса. Замер обходит **все** шаги ночи и обязан видеть те же фразы,
    // какие увидит ведущий: слот меряется по самой длинной из них.
    gameId: String,
    night: Int,
    words: AbilityWords,
    nightWords: NightWords,
    factionWords: FactionWords,
): MeasuredLines {
    val room = width - NightRhythm.SIDE_PAD * 2
    val cueStyle = scale.cue.pinnedToSlot()
    val verbStyle = cueStyle.copy(fontWeight = FontWeight.Normal)
    val labelStyle = scale.label.pinnedToSlot()

    var cue = 0.dp
    var cueNoVerb = 0.dp
    var action = 0.dp
    var question = 0.dp

    for (prompt in nightSteps(catalog, players)) {
        val copy = nightCopy(prompt, catalog, gameId, night, words, nightWords, factionWords)
        val who = measuredTextHeight(measurer, density, cueStyle, copy.who, room)
        val verb = copy.wakeVerb?.let { measuredTextHeight(measurer, density, verbStyle, it, room) } ?: 0.dp
        cue = maxOf(cue, verb + who)
        cueNoVerb = maxOf(cueNoVerb, who)

        actionLine(copy, colors)?.let { line ->
            action = maxOf(action, measuredTextHeight(measurer, density, labelStyle, line, room))
        }

        val answer = checkAnswer(prompt, copy, catalog, nightWords, factionWords)
        // Знак фракции стоит слева от ответа и занимает ширину до строки, а не в ней.
        val lead = if (answer?.faction != null) ANSWER_GLYPH + ANSWER_GLYPH_GAP else 0.dp
        val questionStyle = scale.question.copy(fontWeight = questionInk(answer, colors).weight).pinnedToSlot()
        val text = answer?.text ?: copy.question
        val qh = measuredTextHeight(measurer, density, questionStyle, text, room - lead)

        question = maxOf(question, qh)
    }

    return MeasuredLines(cue = cue, cueNoVerb = cueNoVerb, action = action, question = question)
}

/**
 * Шапка: лента фаз, реплика, подпись действия, вопрос — и воздух под ними.
 *
 * **Ширмы в приложении нет.** Она была задумана как быстрое затемнение экрана — кто-то идёт
 * за спиной, — поднималась смахиванием вниз по этой самой шапке и кнопкой «Скрыть» в углу.
 * Решением владельца вырезана целиком: за партию ведущий телефон и так кладёт экраном вниз,
 * а второй способ сделать то же самое стоил кнопки в шапке, жеста, который спорит
 * с прокруткой, и отдельного состояния навигации.
 *
 * Ответ проверки приходит без задержки: задержка не прячет его от соседа,
 * она прячет его от **ведущего**,
 * и ровно в тот момент, когда он читает
 * ([[motion-spec#What is refused, and why]]).
 */
@Composable
private fun Header(
    columns: List<PhaseColumn>,
    fit: NightRhythm.NightFit,
    /** Сумма слотов больше экрана — шапка прокручивается, а не теряет последний слот. */
    cramped: Boolean,
    ribbonRoles: Dp,
    copy: NightCopy,
    answer: CheckAnswer?,
    undoVoteDay: Int?,
    onUndoVote: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            // **Прокрутка вместо потерянного слота.** Шапка стоит в `weight(1f)`, то есть
            // получает ровно то, что осталось от экрана, — и когда сумма её слотов больше,
            // `Column` отрезает лишнее с конца, у вопроса. Это и есть та молчаливая обрезка,
            // против которой написан раздел [[the-game-screens-on-any-phone#Nothing is clipped in silence]], и `heightIn(min =)` её не ловит по построению.
            //
            // Прокрутка включается только там, где иначе что-то пропало бы (`headerCramped`):
            // [[the-game-screens-on-any-phone#Where the concessions end, the grid scrolls inside its frame]].
            .then(if (cramped) Modifier.verticalScroll(rememberScrollState()) else Modifier),
    ) {
        Spacer(Modifier.height(NightRhythm.TOP_GAP + NightRhythm.TOP_PAD))

        Row(
            modifier = Modifier.fillMaxWidth().height(fit.ribbon),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PhaseRibbon(
                columns = columns,
                headsOnly = fit.ribbonHeadsOnly,
                rolesHeight = ribbonRoles,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }

        Spacer(Modifier.height(fit.gapAroundGroup))

        Column(modifier = Modifier.padding(horizontal = NightRhythm.SIDE_PAD)) {
            CueSlot(copy, slot = fit.cueSlot, showWakeVerb = fit.showWakeVerb)
            Spacer(Modifier.height(NightRhythm.GAP_INSIDE_GROUP))
            ActionSlot(copy, slot = fit.actionSlot)
        }

        Spacer(Modifier.height(fit.gapAroundGroup))
        QuestionSlot(copy = copy, answer = answer, slot = fit.questionSlot)

        // Отмена голосования стоит в воздухе под вопросом, а не в нижнем ряду: внизу
        // «Дальше», и палец идёт туда вслепую весь мастер. Она же и не исчезает между
        // шагами — до «Закончить ночь» партия не меняется, и снять голосование можно
        // с любого шага ночи; появляющаяся и пропадающая кнопка двигала бы шапку.
        // Размер S ([[buttons-and-shapes#The button ladder]]); на разборе отмена — стрелка общего `BottomRow`.
        // Номер дня из подписи убран ([[how-the-words-are-chosen#A caption does not retell its screen]]): его говорит шапка экрана. Две отмены разводит теперь имя события:
        // здесь снимают голосование, там сведение ночи. Слово здесь на кнопке, там лишь в `contentDescription` стрелки; экраны разные, и на
        // каждом из них стоит ровно одна из двух.
        if (undoVoteDay != null) {
            Spacer(Modifier.height(NightRhythm.GAP_INSIDE_GROUP))
            MafiaOutlinedButton(
                text = undoWords().day,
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
 * вес снизу** ([[the-game-screens-on-any-phone#The night's line is laid out as it is spoken]]). Ведущий поднимает глаза на середине фразы и должен поймать именно имя.
 *
 * Слот 76 dp — два ряда по 38, и он **не режет**: замер говорит, что самое длинное слово реплики («Просыпается»,
 * 227 dp при доступных 312) переносов не даёт, а если системный масштаб растит строку выше слота, слот растёт вместе с
 * замером ([[the-game-screens-on-any-phone#A slot is measured from its text, not computed from its type size]]); словами экран отказывает, только когда виноват один масштаб.
 */
@Composable
private fun CueSlot(copy: NightCopy, slot: Dp, showWakeVerb: Boolean) {
    val colors = LocalMafiaColors.current
    // Второй ступенью сжатия ([[the-game-screens-on-any-phone#A short screen is paid for in a fixed order, and refusal is not in it]])
    // уходит именно глагол, а не имя: имя группы — то, ради чего ведущий поднимает глаза, а «Просыпается» он и так произносит наизусть.
    val verb = copy.wakeVerb.takeIf { showWakeVerb }
    // `heightIn`, а не `height`, и никакого `clipToBounds`: закреплённая высота вместе
    // с ножом — это и есть молчаливая обрезка, против которой написан весь раздел [[the-game-screens-on-any-phone#Nothing is clipped in silence]]. Слот держит
    // ритм снизу, а если замер выше промахнулся, текст выйдет за него целым и видимым.
    Column(modifier = Modifier.fillMaxWidth().heightIn(min = slot)) {
        if (verb != null) {
            Text(
                text = verb,
                style = LocalGameTypeScale.current.cue.copy(fontWeight = FontWeight.Normal).pinnedToSlot(),
                color = colors.textDim,
            )
        }
        Text(
            text = copy.who,
            style = LocalGameTypeScale.current.cue.pinnedToSlot(),
            color = colors.text,
        )
    }
}

/**
 * Подпись действия: «Защищает», и следом тише — **как часто** эту способность можно применить.
 *
 * Хвостом здесь стояло имя действующего, и это был третий раз подряд: реплика над подписью
 * называет его, линейка под сеткой называла его же. Частота — единственное, чего на экране
 * нет больше нигде, и держать «один раз за партию» в голове весь вечер приходилось ведущему.
 */
@Composable
private fun ActionSlot(copy: NightCopy, slot: Dp) {
    val colors = LocalMafiaColors.current
    val line = actionLine(copy, colors)
    Box(
        modifier = Modifier.fillMaxWidth().heightIn(min = slot),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (line != null) {
            Text(text = line, style = LocalGameTypeScale.current.label.pinnedToSlot())
        }
    }
}

/**
 * Подпись действия одной строкой: «Прикрывает» полным весом и «· один раз за партию» тише.
 *
 * **Одним `Text` с двумя начертаниями, а не `Row` из двух `Text`.** `Row` ширину делит,
 * а не переносит: половины стояли с `maxLines = 1` и резались по правому краю каждая своя.
 * Строка это одна, и переноситься она обязана как одна — тогда её и померить можно целиком.
 */
internal fun actionLine(copy: NightCopy, colors: MafiaColors): AnnotatedString? {
    // Пустой хвост — то же, что его отсутствие: иначе строка кончается висячим «·».
    // Проверка стоит и здесь, и на месте сборки: разделитель печатается тут, и защищать
    // его обязано то место, которое его печатает.
    val tail = copy.actionTail?.takeIf { it.isNotBlank() }
    if (copy.action == null && tail == null) return null
    return buildAnnotatedString {
        if (copy.action != null) {
            withStyle(SpanStyle(color = colors.text, fontWeight = FontWeight.SemiBold)) {
                append(copy.action)
            }
        }
        if (tail != null) {
            withStyle(SpanStyle(color = colors.textDim)) {
                append(" · ")
                append(tail)
            }
        }
    }
}

/**
 * **Вопрос и ответ проверки — одна строка**, слот 26 dp ([[the-game-screens-on-any-phone#A check's answer lives in the question's slot]]).
 *
 * Отдельная карточка ответа стоила 122 dp резерва на всю ночь: появляющаяся карточка
 * сдвигает сетку между шагами, а сетка обязана стоять на месте все шесть шагов. Слитый
 * слот стоит 26 — те же, что стоял вопрос, — и сдвигать ему нечего.
 *
 * **Ответ не повышает голос.** Первая редакция слитого слота оставила от карточки её кегль,
 * 26 sp полужирным, и это неверно дважды: по световому бюджету и потому, что ответ обязан
 * быть **одинаковым для обоих исходов**, чтобы игроки не читали ведущего по яркости экрана ([[what-the-room-decides#The answer to a check is set in one voice for both outcomes]]).
 * Ответ говорит тем же голосом, что и вопрос: тот же кегль, та же гарнитура, та же высота
 * строки. Смену состояния несут две тихие вещи — **появляется знак**, которого у вопроса
 * нет, и текст переходит с `textDim` на `text`.
 *
 * Имя проверенного в ответе не повторяется: ведущий только что нажал плитку, и она
 * инвертирована. Ответ говорит ровно то, чего в сетке нет.
 */
@Composable
private fun QuestionSlot(copy: NightCopy, answer: CheckAnswer?, slot: Dp) {
    val colors = LocalMafiaColors.current
    // Ответ проверки приходит в тот же слот, что и вопрос: строка одна, и занимает её
    // то, что сейчас важнее.
    val shown = answer?.text ?: copy.question
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = slot)
            .padding(horizontal = NightRhythm.SIDE_PAD),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // У проверок на точную роль знака нет вовсе ([[what-the-room-decides#The answer to a check is set in one voice for both outcomes]]):
        // иначе разница между «нашёл» и «не нашёл» видна по площади светлого пятна ещё до того, как прочтено слово.
        if (answer?.faction != null) {
            FactionGlyph(
                faction = answer.faction,
                color = factionColor(answer.faction),
                glyphSize = ANSWER_GLYPH,
                modifier = Modifier.padding(end = ANSWER_GLYPH_GAP),
            )
        }
        val ink = questionInk(answer, colors)
        Text(
            text = shown,
            style = LocalGameTypeScale.current.question.copy(fontWeight = ink.weight).pinnedToSlot(),
            color = ink.color,
        )
    }
}

/** Знак фракции в строке ответа — 12 dp против 10 на плитке (`FACTION_GLYPH_FRAME`). */
private val ANSWER_GLYPH = 12.dp

/**
 * Воздух между знаком и словом. Числом стоит здесь, а не в модификаторе, потому что его
 * вычитает и замер: ширину, ушедшую под знак, строка ответа не получает.
 */
private val ANSWER_GLYPH_GAP = 8.dp

/**
 * Голос строки: вес и светлота.
 *
 * Считается **из одного признака — есть ответ или нет**, и это не оптимизация, а само
 * требование ([[what-the-room-decides#The answer to a check is set in one voice for both outcomes]]): ответ обязан быть одинаковым для обоих исходов, чтобы игроки не читали
 * ведущего по яркости экрана. Пока решение жило двумя тернарными выражениями в вёрстке,
 * добавить туда `when (faction)` стоило одной строки и никем не ловилось.
 */
internal data class QuestionInk(val weight: FontWeight, val color: Color)

internal fun questionInk(answer: CheckAnswer?, colors: MafiaColors): QuestionInk =
    if (answer == null) {
        QuestionInk(FontWeight.Normal, colors.textDim)
    } else {
        QuestionInk(FontWeight.Medium, colors.text)
    }

/**
 * Ответ проверки: слово и знак — или `null`, пока цель не выбрана и в строке стоит вопрос.
 *
 * Отдельным типом, а не парой веток в вёрстке: строка одна, и разводить её по веткам значит однажды дать одной ветке
 * другой кегль — ровно то, чем ответ и выдал бы ведущего ([[what-the-room-decides#The answer to a check is set in one voice for both outcomes]]).
 */
internal data class CheckAnswer(val text: String, val faction: Faction?)

internal fun checkAnswer(
    prompt: NightPrompt,
    copy: NightCopy,
    catalog: RoleCatalog,
    words: NightWords,
    factionWords: FactionWords,
): CheckAnswer? {
    if (!copy.answerSlot || prompt !is NightPrompt.Individual) return null
    val revealed = prompt.checkResult ?: return null
    return CheckAnswer(
        text = checkVerdict(revealed, catalog, words, factionWords),
        faction = (revealed as? RevealedInfo.OfFaction)?.faction,
    )
}

/**
 * Управление шагом — M (56), прижато к нижнему краю. Слепое попадание держится не высотой кнопки, а тем, что «Дальше»
 * занимает большую часть ширины и стоит там, где палец её ждёт ([[what-the-room-decides#The step control is held by its place, not its height]]).
 *
 * Заливка ровно одна: «Дальше». Когда шагов не осталось, на том же месте стоит «Закончить», а «Доска» остаётся контуром:
 * ночь заканчивают здесь, а не на доске ([[what-the-room-decides#The board is a journal, and the night is ended from its last step]]).
 *
 * **Ряд — одна ступень: возврат, «Доска» и «Дальше» — все M**, поэтому ряд, которым пользуются вслепую,
 * читается одной полосой, а не лесенкой. Высоту ряда задаёт его ступень (`NightControls.ControlsFit.height`), а [NightRhythm.CONTROLS] — резерв одноэтажного ряда; сетка над ним не сдвинулась
 * ([[the-game-screens-on-any-phone#Pinned header slots hold the seat grid still]]).
 *
 * На 320 dp три кнопки M при нарисованных паддингах не помещаются, и «Дальше» обрезалась до «Даль». Теперь ряд платит
 * зазорами и паддингом подписей, затем вторым этажом (`NightControls.fit`), и подпись не обрезается никогда.
 * Главное действие говорит заливкой и шириной, а не ростом: заливка ровно одна
 * ([[buttons-and-shapes#At most one filled button on a screen]]),
 * а место и ширину держит само «Дальше», как сказано в начале.
 *
 * Стрелка, а не слово: «Назад» стоит ещё 30 dp ширины, и платить за него пришлось бы
 * опять «Дальше». Значка здесь нет — «←» это знак шрифта, такой же, как «·» в подписи
 * действия и «—» на месте нуля голосов.
 * Ширина возврата задана явно (`NightControls.BACK_WIDTH`): круг вровень
 * со ступенью по высоте, а не минимальная ширина кнопки M3.
 *
 * На первом шаге возврат недоступен, но **не исчезает**: пропадающая кнопка сдвинула бы
 * два оставшихся действия ровно на первом шаге ночи и переучивала бы палец каждую ночь.
 * Недоступная — контур `hairline` и текст `textInert`, как везде ([[buttons-and-shapes#A dead button instead of an error]]).
 */
@Composable
private fun ColumnScope.Controls(
    hasStep: Boolean,
    fit: NightControls.ControlsFit,
    canGoBack: Boolean,
    canFinishNight: Boolean,
    onBack: () -> Unit,
    onOpenBoard: () -> Unit,
    onNext: () -> Unit,
    onFinishNight: () -> Unit,
    words: NightWords,
) {
    val back: @Composable () -> Unit = {
        MafiaOutlinedButton(
            text = "←",
            onClick = onBack,
            enabled = canGoBack,
            // Ступень M, как у двух соседей: ряд, которым пользуются вслепую, читается
            // одной полосой, а не лесенкой из трёх высот (`NightControls.BACK_WIDTH`).
            size = MafiaButtonSize.M,
            modifier = Modifier.width(NightControls.BACK_WIDTH),
        )
    }

    if (!hasStep) {
        // **Последний шаг ночи, и здесь её и заканчивают** ([[what-the-room-decides#The board is a journal, and the night is ended from its last step]]).
        // «Дальше» на этом месте становится «Закончить»: доска, где кнопка стояла раньше, — журнал, и открывать
        // журнал ради действия значит платить два касания за каждую ночь вечера.
        //
        // Подпись «Закончить», а не «Закончить ночь»: полный ряд просит 332 dp при 312,
        // а слово «ночь» тут ничего не добавляет — над кнопкой стоит «Заявки собраны».
        //
        // Ряд держит **высоту своей ступени**, а не своей кнопки: иначе ночь, дошедшая
        // до «Заявки собраны», ужала бы нижний ряд и сдвинула сетку над ним.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = fit.height)
                .padding(horizontal = NightRhythm.SIDE_PAD),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            back()
            Spacer(Modifier.width(fit.gap))
            MafiaOutlinedButton(
                text = words.openBoardLabel,
                onClick = onOpenBoard,
                size = MafiaButtonSize.M,
                padding = fit.boardPadding,
            )
            Spacer(Modifier.width(fit.gap))
            MafiaButton(
                text = words.finish,
                onClick = onFinishNight,
                enabled = canFinishNight,
                modifier = Modifier.weight(1f),
                padding = fit.nextPadding,
            )
        }
        return
    }

    // Третья ступень: «Дальше» уходит на свой этаж во всю ширину. Ряд стал выше на этаж (`NightControls.STACKED_HEIGHT` минус `NightRhythm.CONTROLS`),
    // и он уже вычтен из доступного (`NightRhythm.availableFor`) — платит сетка,
    // как и за всякую другую уступку ([[the-game-screens-on-any-phone#A short screen is paid for in a fixed order, and refusal is not in it]]), а не шапка молчаливой обрезкой.
    if (fit.stacked) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = NightRhythm.SIDE_PAD),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            back()
            Spacer(Modifier.width(fit.gap))
            MafiaOutlinedButton(
                text = words.openBoardLabel,
                onClick = onOpenBoard,
                size = MafiaButtonSize.M,
                modifier = Modifier.weight(1f),
                padding = fit.boardPadding,
            )
        }
        Spacer(Modifier.height(NightControls.GAP))
        MafiaButton(
            text = words.next,
            onClick = onNext,
            modifier = Modifier.fillMaxWidth().padding(horizontal = NightRhythm.SIDE_PAD),
            padding = fit.nextPadding,
        )
        return
    }

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = NightRhythm.SIDE_PAD),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        back()
        Spacer(Modifier.width(fit.gap))
        MafiaOutlinedButton(
            text = words.openBoardLabel,
            onClick = onOpenBoard,
            size = MafiaButtonSize.M,
            padding = fit.boardPadding,
        )
        Spacer(Modifier.width(fit.gap))
        MafiaButton(
            text = words.next,
            onClick = onNext,
            modifier = Modifier.weight(1f),
            padding = fit.nextPadding,
        )
    }
}

/**
 * Ступень нижнего ряда — по **замеренным** подписям на **той же ширине**, на которой ряд
 * и рисуют.
 *
 * Меряется не то, что стоит на экране сейчас, а обе подписи ряда сразу: ряд от шага ночи
 * не зависит, и зависеть не должен — иначе он менял бы высоту под пальцем ведущего, а
 * вместе с ней ездила бы сетка над ним.
 */
@Composable
private fun controlsFit(
    measurer: TextMeasurer,
    density: Density,
    width: Dp,
    words: NightWords,
): NightControls.ControlsFit {
    val board = mafiaButtonTextStyle(MafiaButtonSize.M, filled = false)
    val next = mafiaButtonTextStyle(MafiaButtonSize.M, filled = true)
    return NightControls.fit(
        rowWidth = width - NightRhythm.SIDE_PAD * 2,
        board = measuredTextWidth(measurer, density, board, words.openBoardLabel),
        // Меряется **самая широкая** подпись заливки, а не та, что стоит сейчас: «Дальше»
        // шесть знаков, «Закончить» девять, и ступень, посчитанная по «Дальше», обрезала бы
        // «Закончить» ровно на последнем шаге ночи. Ступень задаёт высоту, а высота входит
        // в ритм, — считать её по текущему шагу значило бы двигать сетку под пальцем.
        next = maxOf(
            measuredTextWidth(measurer, density, next, words.next),
            measuredTextWidth(measurer, density, next, words.finish),
        ),
    )
}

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
internal fun nightCopy(
    prompt: NightPrompt,
    catalog: RoleCatalog,
    gameId: String,
    night: Int,
    words: AbilityWords,
    nightWords: NightWords,
    factionWords: FactionWords,
): NightCopy = when (prompt) {
    is NightPrompt.Empty -> NightCopy(
        wakeVerb = null,
        who = nightWords.emptyWho,
        action = null,
        actionTail = null,
        // **Не «открой доску»**: ночь заканчивают кнопкой в этом же ряду, и доска с тех пор только журнал
        // ([[what-the-room-decides#The board is a journal, and the night is ended from its last step]]). Строка пережила перенос кнопки и посылала ведущего
        // туда, где действия больше нет, — найдено на телефоне, за живым столом это
        // стоило бы двух лишних касаний и секунды растерянности.
        question = nightWords.emptyQuestion,
        answerSlot = false,
    )

    is NightPrompt.Done -> NightCopy(
        wakeVerb = null,
        who = nightWords.doneWho,
        action = null,
        actionTail = null,
        question = nightWords.doneQuestion,
        answerSlot = false,
    )

    is NightPrompt.Collective -> {
        val singular = factionActorIsSingular(prompt.faction)
        NightCopy(
            wakeVerb = wakeVerb(singular, nightWords),
            who = factionActorNoun(prompt.faction, factionWords),
            action = actionLabel(prompt.action, singular, nightWords),
            actionTail = null,
            // Фракция ходит целиком: носителя у шага нет, и позиция в зерно идёт нулём.
            question = nightQuestion(
                role = prompt.step.roleId,
                action = prompt.action,
                night = night,
                gameId = gameId,
                seat = 0,
                words = nightWords,
            ),
            answerSlot = false,
        )
    }

    is NightPrompt.Individual -> {
        val ability = catalog.role(prompt.step.roleId).abilities[prompt.step.abilityIndex]
        val action = ability.action
        NightCopy(
            wakeVerb = wakeVerb(singular = true, words = nightWords),
            who = prompt.roleName,
            action = actionLabel(action, singular = true, words = nightWords),
            actionTail = buildString {
                // Частота, а не имя действующего: имя реплика над подписью уже назвала,
                // а «один раз за партию» ведущий иначе держит в голове весь вечер ([[the-game-screens-on-any-phone#The night's line is laid out as it is spoken]]).
                //
                // **`EVERY_NIGHT` не печатается вовсе.** Хвост заводился ради новости, а
                // «каждую ночь» ночью — умолчание: оно ничего не сообщает и занимает одну
                // из двух секунд, которые ведущий тратит на подпись. Соседние шаги от этого
                // выглядели набранными по разным правилам — «Стреляет» против «Проверяет ·
                // каждую ночь». Правило не новое: `AbilityText.cadenceSentence` вывел его
                // для карточки роли раньше и теми же словами.
                if (ability.cadence != Cadence.EVERY_NIGHT) append(cadenceLabel(ability.cadence, words))
                if (prompt.total > 1) {
                    if (isNotEmpty()) append(" · ")
                    append(nightWords.positionOfTemplate.format(prompt.position, prompt.total))
                }
                // **Пустой хвост — это отсутствие хвоста.** `buildString` отдаёт пустую
                // строку, а не `null`, и подпись печатала висячий разделитель: «Идёт ·»
                // на каждом шаге роли, которая ходит каждую ночь и ходит одна. Найдено
                // на телефоне: в числах разницы между «» и `null` не видно.
            }.ifEmpty { null },
            question = nightQuestion(
                role = prompt.step.roleId,
                action = action,
                night = night,
                gameId = gameId,
                seat = prompt.actorSeat.value,
                words = nightWords,
            ),
            answerSlot = action == ActionKind.CHECK,
        )
    }
}

/**
 * Все шаги, которые мастер покажет за эту ночь, — тем же типом, каким он их и показывает.
 *
 * Нужны они замеру закреплённых слотов: слот держит **всё, что в нём когда-либо встанет**,
 * и набор известен заранее — состав стола заморожен на рассадке, а роль на столе знает свои
 * способности. Собирать набор строк отдельно от `nightCopy` значило бы завести второе место
 * правды: расходятся такие пары молча.
 *
 * Места здесь — первые попавшиеся: строки шапки номеров не называют вовсе ([[how-the-words-are-chosen#A name stands where a seat number would]]), а число
 * носителей в них входит («2 из 2») и берётся из состава.
 *
 * Ответ проверки живёт в строке вопроса и потому входит в тот же набор: у проверки на фракцию
 * это три слова словаря, у проверки на точную роль — любое имя роли со стола.
 */
internal fun nightSteps(catalog: RoleCatalog, players: List<PlayerState>): List<NightPrompt> {
    val seats = players.map { it.seat }
    val holders = players.mapNotNull { it.roleId }.groupingBy { it }.eachCount()
    val prompts = mutableListOf<NightPrompt>(NightPrompt.Empty, NightPrompt.Done)

    for ((roleId, count) in holders) {
        if (!catalog.contains(roleId)) continue
        val role = catalog.role(roleId)
        val actors = seats.take(count)
        if (actors.isEmpty()) continue

        role.abilities.forEachIndexed { index, ability ->
            // Ведомая способность своего шага не имеет: цель ей достаётся от ведущей,
            // и ведущего про неё не спрашивают (`NightPlanner`). Строк у неё поэтому тоже нет.
            if (ability.sharesTargetWith != null) return@forEachIndexed
            val step = NightStep(
                roleId = roleId,
                abilityIndex = index,
                actor = ability.actor,
                actorSeats = actors,
            )
            if (ability.actor == Actor.FACTION) {
                prompts += NightPrompt.Collective(
                    step = step,
                    faction = role.faction,
                    action = ability.action,
                    wakingSeats = actors,
                    allowedTargets = emptyList(),
                    chosen = null,
                )
            } else {
                for (revealed in checkOutcomes(ability, holders.keys)) {
                    prompts += NightPrompt.Individual(
                        step = step,
                        roleName = role.name,
                        actorSeat = actors.first(),
                        // Последний носитель: хвост подписи говорит «2 из 2», и из всех
                        // положений это самое длинное.
                        position = count,
                        total = count,
                        allowedTargets = emptyList(),
                        chosen = null,
                        checkResult = revealed,
                    )
                }
            }
        }
    }
    return prompts
}

/** Чем может кончиться шаг: `null` — цель ещё не выбрана, и в строке стоит вопрос. */
private fun checkOutcomes(ability: Ability, roles: Set<RoleId>): List<RevealedInfo?> = when {
    ability.action != ActionKind.CHECK -> listOf(null)
    ability.reveals == Reveals.EXACT_ROLE -> listOf(null) + roles.map(RevealedInfo::OfRole)
    else -> listOf(null) + Faction.entries.map(RevealedInfo::OfFaction)
}

/**
 * Плитки мастера ночи.
 *
 * **Фракция сюда не попадает ни у одного места.** Значок фракции на плитке — 10 dp в углу,
 * и синий ромб выдаёт мафию не хуже слова: плитка читается через плечо соседа ([[signs-and-glyphs#A seat tile is read over a shoulder]]),
 * ровно поэтому на ней запрещён знак роли. Открытая фракция обходила этот запрет с другой стороны —
 * и заодно обесценивала проверку: «мафии нет» ничего не сообщает ведущему, который видит
 * цвет на плитке.
 *
 * Фракция попадает на плитку одним способом, и он временный: линейкой по нижнему краю
 * у тех, кто действует на этом шаге ([SeatTile.actingColor], он независим от `faction`).
 * Ответ проверки на плитку не ложится: его знак стоит в слоте вопроса. Открытый стол живёт
 * на доске, в разборе ночи и на конце партии: доска и разбор — для ведущего, конец партии —
 * для всех.
 *
 * **Линейку получает тот, кого реплика не назвала** (`actingRulerShown`, [[the-seat-tile#The acting ruler marks the seats the line does not name]]). Реплика
 * произносит имя группы или имя роли, и адресом это слово бывает ровно тогда, когда носитель
 * у него один: телохранитель на столе один, и линейка сообщала бы тот же факт третий раз — на
 * плитке, которая в этот момент несёт своё состояние (себя не защищают, значит она недопустимая
 * цель). Двое докторов носят одно слово на двоих, и тогда линейка — единственное, чем экран
 * отвечает «у кого спрашивают сейчас».
 *
 * Считается поэтому не размер действующей группы, а `namedByCue` — сколько мест носит слово
 * реплики: у коллективного шага это встающая группа, у одиночного — `total`, то есть все
 * носители роли на шаге (тот же `step.actorSeats`, что даёт хвосту подписи «2 из 2»).
 * Линейку при этом получают только `actingSeats` — на одиночном шаге это одно место,
 * то, у которого спрашивают сейчас. Здесь решается только «кому цвет вообще класть»; спор
 * линейки с состоянием разбирает `seatTileInk`.
 *
 * `roleName` при этом остаётся: он рисуется только под долгим нажатием и исчезает
 * при отпускании ([[signs-and-glyphs#A seat tile is read over a shoulder]]), то есть его показывают, а не оставляют висеть.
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
    val namedByCue: Int

    when (prompt) {
        NightPrompt.Empty, NightPrompt.Done -> {
            allowed = emptyList()
            chosen = null
            actingSeats = emptyList()
            actingFaction = null
            namedByCue = 0
        }
        is NightPrompt.Collective -> {
            allowed = prompt.allowedTargets
            chosen = prompt.chosen
            actingSeats = prompt.wakingSeats
            actingFaction = prompt.faction
            // Реплика говорит «Мафия» — имя всей встающей группы, и носят его все её места.
            namedByCue = prompt.wakingSeats.size
        }
        is NightPrompt.Individual -> {
            allowed = prompt.allowedTargets
            chosen = prompt.chosen
            actingSeats = listOf(prompt.actorSeat)
            actingFaction = catalog.role(prompt.step.roleId).faction
            // Реплика говорит «Доктор» — имя роли, и носят его все носители на шаге, а не
            // одно спрашиваемое место. Это то же число, что стоит в хвосте подписи: «2 из 2».
            namedByCue = prompt.total
        }
    }

    val ruler = actingRulerShown(namedByCue)

    // Сортировать нечего: `GameState.players` приходит по порядку мест, и обещает это
    // фасад движка (`Game.start`). Своя сортировка здесь была бы вторым местом,
    // где записано одно правило.
    return players.map { player ->
        val role = player.roleId?.let(catalog::role)
        SeatTile(
            seatNo = player.seat,
            name = player.name,
            dead = !player.alive,
            eligible = player.alive && player.seat in allowed,
            selected = chosen == player.seat,
            actingColor = if (ruler && actingFaction != null && player.seat in actingSeats) {
                factionColor(actingFaction, colors)
            } else {
                null
            },
            roleName = role?.name,
        )
    }
}
