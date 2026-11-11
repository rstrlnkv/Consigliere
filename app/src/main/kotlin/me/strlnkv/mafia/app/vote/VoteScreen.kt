package me.strlnkv.mafia.app.vote

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.common.BottomRow
import me.strlnkv.mafia.app.common.FoulSheet
import me.strlnkv.mafia.app.common.GameFontScaleRefusal
import me.strlnkv.mafia.app.common.GameScreenScale
import me.strlnkv.mafia.app.common.GameTypeScale
import me.strlnkv.mafia.app.common.LocalGameTypeScale
import me.strlnkv.mafia.app.common.MafiaButton
import me.strlnkv.mafia.app.common.MafiaButtonSize
import me.strlnkv.mafia.app.common.MafiaOutlinedButton
import me.strlnkv.mafia.app.common.PhaseColumn
import me.strlnkv.mafia.app.common.PhaseRibbon
import me.strlnkv.mafia.app.common.PinnedSlot
import me.strlnkv.mafia.app.common.RIBBON_SAMPLE
import me.strlnkv.mafia.app.common.RibbonTitleStyle
import me.strlnkv.mafia.app.common.RisingSheet
import me.strlnkv.mafia.app.common.ScaledGameScreen
import me.strlnkv.mafia.app.common.SeatGrid
import me.strlnkv.mafia.app.common.SeatGridMetrics
import me.strlnkv.mafia.app.common.SeatNames
import me.strlnkv.mafia.app.common.SeatTile
import me.strlnkv.mafia.app.common.SpeechTimer
import me.strlnkv.mafia.app.common.Stepper
import me.strlnkv.mafia.app.common.undoWords
import me.strlnkv.mafia.app.common.foulScoreLine
import me.strlnkv.mafia.app.common.gameSlotRefusal
import me.strlnkv.mafia.app.common.mafiaButtonTextStyle
import me.strlnkv.mafia.app.common.markColor
import me.strlnkv.mafia.app.common.measuredRowsHeight
import me.strlnkv.mafia.app.common.measuredTextHeight
import me.strlnkv.mafia.app.common.measuredTextWidth
import me.strlnkv.mafia.app.common.rememberSeatTileContent
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.engine.FoulReason
import me.strlnkv.mafia.engine.PlayerState
import me.strlnkv.mafia.engine.Role
import me.strlnkv.mafia.engine.RoleCatalog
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
 * Сетка — та же, что ночью и на раздаче ([[the-game-screens-on-any-phone#A seat keeps its place from step to step and from game to game]]): место 7 лежит там же, где лежало.
 * В режиме голосования плитка отдаёт правую половину счёту, ноль рисуется прочерком,
 * а под именем стоят номера тех, кто за это место поднял руку.
 *
 * Итог круга говорится четырьмя разными фразами, а не одной общей ([[what-the-room-decides#Each end of a vote has its own phrase]]): «уходит»,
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
    /** Нужен слою действий: назвать роль и фракцию места словами. */
    catalog: RoleCatalog,
    onSetVoters: (candidate: SeatNo, voters: Set<SeatNo>) -> Unit,
    /** Сколько рук за кандидата — ввод счётом. Зовётся вместо [onSetVoters], а не вместе. */
    onSetVotes: (candidate: SeatNo, votes: Int) -> Unit,
    onFinishRound: () -> Unit,
    onAnswerRaiseAll: (Boolean) -> Unit,
    /**
     * The city's answer to the skip question. Answers nothing straight back: the call runs
     * through `move` and is only queued, not run, before this returns, so whether it carried
     * is read from [VoteUiState.lastSkipAttempt], published by the model once it actually runs.
     *
     * The second argument is `skipAsk` below — which opening of the ask-skip sheet the call
     * came from — passed straight to `VoteViewModel.putSkipToTheCity`'s `ask` (see its KDoc
     * and [SkipAttempt]).
     */
    onPutSkipToCity: (Set<SeatNo>, ask: Int) -> Unit,
    onContinue: () -> Unit,
    /** Отменить решённое голосование и пересчитать день заново. */
    onCancel: () -> Unit,
    /** Единственный выход из отказа по системному масштабу — снять его с игровых экранов. */
    onIgnoreScale: () -> Unit,
    /**
     * Ведущий даёт фол. День — то место, где их дают: игрок говорит свою минуту, а этот
     * экран стоит перед ведущим все десять минут круга речей.
     */
    onFoul: (SeatNo, FoulReason) -> Unit,
    /** Сколько фолов у места и до какого порога — для метки на плитке и шапки листа. */
    fouls: Map<SeatNo, Int>,
    foulLimit: Int,
    /** Длина речи в секундах; ноль — часов на экране нет. Настройка ведущего, не стола. */
    speechSeconds: Int,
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
    // How many heads a skip attempt missed by — said until the attempt it names is gone. Its
    // lifetime is `ui.lastSkipAttempt`'s, not the round's: a plain miss carries the line into
    // the next round unchanged (nothing about a cancel), but a cancel rebuilds the controller
    // from scratch (`VoteViewModel.cancel`) with a fresh `lastSkipAttempt = null`, and the
    // effect below clears this line right along with it.
    var skipMissed: Int? by remember { mutableStateOf<Int?>(null) }
    // Which opening of the ask-skip sheet the next call belongs to — see `onAskSkip` below and
    // `SkipAttempt.ask`. Without it, reopening the sheet and missing again with the same raised
    // heads publishes a `SkipAttempt` equal to the first, and the effect below — keyed on that
    // value, by design — does not relaunch: the host raises other hands, taps "Done", and this
    // screen says nothing at all.
    var skipAsk by remember { mutableIntStateOf(0) }
    // `onPutSkipToCity` answers nothing straight back (finding F1): `move` only queues the
    // call, so this reacts to the model's own publication of the answer instead. A carried
    // skip needs nothing here — `ui.finished` already switches the screen to `Outcome` — so
    // only a missed attempt has anything to write. This is the one place `ui.lastSkipAttempt`
    // is read for `skipMissed`: a value counted or cached anywhere else would not be the
    // model's own answer to the call this screen made.
    //
    // The `else` matters as much as the fill: it is what ties the line to the attempt's own
    // lifetime rather than to the round's. A cancel rebuilds the controller and publishes a
    // fresh `null` (`VoteViewModel.cancel`), the effect relaunches on that new key, and without
    // the `else` its body would still have nothing to say for a `null` attempt — leaving the
    // stale line standing over the round the cancel returned to. Found by reading, predates the
    // double-tap fix (cd3fc1d..292bac1).
    LaunchedEffect(ui.lastSkipAttempt) {
        val attempt = ui.lastSkipAttempt
        if (attempt != null && !attempt.carried) skipMissed = attempt.votes else skipMissed = null
    }
    // Кому дают фол. Без ключей по той же причине, что и `picking`: лист живёт ровно
    // столько, сколько открыт.
    var fouling: SeatNo? by remember { mutableStateOf<SeatNo?>(null) }
    // Место, над которым открыт слой действий, **и где это место стоит на экране**.
    // Долгое нажатие ведёт сюда, а не сразу в лист фолов: жест один и тот же во всех фазах,
    // значит и открывать он обязан одно и то же — карточку места, с которой уже выбирают,
    // что с местом делать.
    //
    // Прямоугольник нужен затем, что карточка принадлежит месту и встаёт над той плиткой,
    // по которой нажали: без него она вставала над серединой экрана, и карточка четвёртого
    // места открывалась там же, где карточка первого. Найдено на виртуалке.
    var acting: SeatNo? by remember { mutableStateOf<SeatNo?>(null) }
    var actingAt: Rect by remember { mutableStateOf(Rect.Zero) }
    // Task 19, Stage 3: every word this screen and VoteRhythm need, resolved once here —
    // the screen has a composable scope, and the plain functions below take it as a parameter.
    val words = voteWords()

    // Ширина и высота нужны раньше раскладки: по ним считается и шкала, и лестница
    // уступок ([[the-game-screens-on-any-phone#Type and slots shrink together below one measured height]]). Меряется **весь экран**, а не остаток внутри полей, — той же величиной
    // живёт мастер ночи, и разойтись этим двум нельзя: сетка у них общая.
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val available = maxHeight
        val screenWidth = maxWidth
        // Шкала — по **измеренной доступной высоте**, а не по модели устройства ([[the-game-screens-on-any-phone#Type and slots shrink together below one measured height]]).
        // Голосование её не выставляло вовсе: на экране 428 dp высотой плитка набирала
        // имя пятнадцатым кеглем, хотя шкала ниже 640 требует тринадцатого. Провайдится
        // на весь экран, включая листы: сетка внутри них та же самая.
        val scale = GameTypeScale.forAvailableHeight(available)
        CompositionLocalProvider(LocalGameTypeScale provides scale) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(modifier = Modifier.fillMaxSize().padding(VoteRhythm.SCREEN_PAD)) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = VoteRhythm.dayLine(day, words),
                            style = MafiaType.label,
                            color = LocalMafiaColors.current.textDim,
                            modifier = Modifier.weight(1f),
                        )
                        // Часы встают в **уже существующую** строку дня: сетка мест дороже
                        // всего остального на этом экране ([[the-game-screens-on-any-phone#A short screen is paid for in a fixed order, and refusal is not in it]]), и своей строки часам не дают.
                        SpeechTimer(seconds = speechSeconds)
                    }

                    // Лента кругов — один и тот же индикатор на все три состояния дня, как
                    // лента фаз на все шаги ночи (макет 11). Круг остаётся текущим и на экране
                    // исхода: ведущий смотрит на результат этого круга, а не на пустоту после.
                    val circles = VoteRhythm.circles(
                        runoff = ui.runoff,
                        raiseAllReached = ui.raiseAllAsked,
                        finished = ui.finished,
                        words = words,
                    )
                    val ribbon = ribbonSlot(
                        rememberTextMeasurer(),
                        LocalDensity.current,
                        screenWidth - VoteRhythm.SCREEN_PAD * 2,
                    )

                    when {
                        ui.finished -> {
                            VoteRibbon(columns = circles, height = ribbon)
                            Outcome(
                                ui = ui,
                                names = names,
                                words = words,
                                onCancel = onCancel,
                                onContinue = onContinue,
                            )
                        }
                        ui.awaitingRaiseAll -> {
                            VoteRibbon(columns = circles, height = ribbon)
                            RaiseAllQuestion(ui = ui, names = names, words = words, onAnswer = onAnswerRaiseAll)
                        }
                        // Круг ленту рисует сам: только у него есть сетка, у которой лента
                        // забирает высоту, и только он умеет её отдать (`showRibbon`).
                        else -> Round(
                            day = day,
                            ui = ui,
                            players = players,
                            circles = circles,
                            available = available,
                            screenWidth = screenWidth,
                            words = words,
                            onPick = { picking = it },
                            onSetVoters = onSetVoters,
                            onFinishRound = onFinishRound,
                            skipMissed = skipMissed,
                            onAskSkip = {
                                skipMissed = null
                                // A fresh opening of the sheet is a new attempt, whatever heads
                                // it ends up counting (see `skipAsk` above).
                                skipAsk++
                                asking = true
                            },
                            onIgnoreScale = onIgnoreScale,
                            fouls = fouls,
                            onFoul = { seat, bounds ->
                                acting = seat
                                actingAt = bounds
                            },
                        )
                    }
                }

            // Круг сменился и выбранный больше не выставлен — список закрывается сам.
            val candidate = picking?.takeIf { !ui.finished && it in ui.standing }
            // **Два способа собрать круг и два разных листа.** Поимённый спрашивает «кто»,
            // счёт — «сколько», и объединять их в один лист с двумя видами значило бы
            // заводить контрол, который на половине столов показывает не то.
            if (candidate != null && ui.byCount) {
                CountPicker(
                    candidate = candidate,
                    ui = ui,
                    name = names.nominative(candidate),
                    words = words,
                    onCancel = { picking = null },
                    onSet = { votes ->
                        onSetVotes(candidate, votes)
                        picking = null
                    },
                )
            } else if (candidate != null) {
                VoterPicker(
                    candidate = candidate,
                    ui = ui,
                    players = players,
                    names = names,
                    available = available,
                    screenWidth = screenWidth,
                    words = words,
                    onCancel = { picking = null },
                    onConfirm = { voters ->
                        onSetVoters(candidate, voters)
                        picking = null
                    },
                )
            }

            // **Слой действий над плиткой.** Прежде долгое нажатие открывало лист фолов
            // во весь экран — то есть отвечало на вопрос «что с ним сделать» единственным
            // ответом, не задав вопроса. Карточка называет место и показывает, что про него
            // известно, а фол становится одним из действий, а не жестом.
            acting?.takeIf { !ui.finished }?.let { seat ->
                SeatActionLayer(
                    seat = seat,
                    over = actingAt,
                    name = names.nominative(seat),
                    role = players.firstOrNull { it.seat == seat }?.roleId?.let(catalog::role),
                    fouls = fouls[seat] ?: 0,
                    limit = foulLimit,
                    words = words,
                    onFoul = {
                        acting = null
                        fouling = seat
                    },
                    onDismiss = { acting = null },
                )
            }

            fouling?.let { seat ->
                GameScreenScale(ScaledGameScreen.FOUL_SHEET) {
                    FoulSheet(
                        seat = seat,
                        name = names.nominative(seat),
                        fouls = fouls[seat] ?: 0,
                        limit = foulLimit,
                        onPick = { reason ->
                            onFoul(seat, reason)
                            fouling = null
                        },
                        onCancel = { fouling = null },
                    )
                }
            }

            if (asking && !ui.finished) {
                SkipPicker(
                    ui = ui,
                    players = players,
                    available = available,
                    screenWidth = screenWidth,
                    words = words,
                    onCancel = { asking = false },
                    onConfirm = { voters ->
                        // The sheet closes either way: a carried skip shows through `Outcome`
                        // once the model publishes it, and a missed one is picked up by the
                        // `LaunchedEffect` above, not read from this call (finding F1). `skipAsk`
                        // only moves in `onAskSkip`, which does not run again before the sheet
                        // is dismissed, so a double tap on "Done" — both taps land here before
                        // `asking` turns the sheet off — sends the same opening twice, and the
                        // controller answers the second the same as the first (finding this task
                        // fixes was about a repeat from a *different* opening, not this one).
                        onPutSkipToCity(voters, skipAsk)
                        asking = false
                    },
                )
            }
            }
        }
    }
}

@Composable
private fun ColumnScope.Round(
    day: Int,
    ui: VoteUiState,
    players: List<PlayerState>,
    circles: List<PhaseColumn>,
    /** Высота **всего экрана**, а не остатка: ею же живёт лестница мастера ночи ([[the-game-screens-on-any-phone#A short screen is paid for in a fixed order, and refusal is not in it]]). */
    available: Dp,
    screenWidth: Dp,
    words: VoteWords,
    onPick: (SeatNo) -> Unit,
    onSetVoters: (candidate: SeatNo, voters: Set<SeatNo>) -> Unit,
    onFinishRound: () -> Unit,
    skipMissed: Int?,
    onAskSkip: () -> Unit,
    onIgnoreScale: () -> Unit,
    fouls: Map<SeatNo, Int>,
    onFoul: (SeatNo, Rect) -> Unit,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val seats = players.size
    // Ширина контента — та, на которой строки и рисуются: 312 dp на нарисованных 360.
    // Сколько рядов займёт строка, зависит от неё, а слоты обязаны быть посчитаны до того,
    // как сетка встанет на своё место.
    val width = screenWidth - VoteRhythm.SCREEN_PAD * 2
    val title = VoteRhythm.title(ui.runoff, ui.standing.size, words)
    // В режиме счёта молчащих не считают: имён у голосов там нет, и список пуст не потому,
    // что все высказались (`VoteController.remainingVoters`).
    val score = VoteRhythm.scoreLine(
        cast = ui.votesCast,
        alive = ui.alive.size,
        notVoted = if (ui.byCount) null else ui.remainingVoters.size,
        words = words,
    )

    val slots = roundSlots(measurer, density, day, title, score, seats, width, ui.skipOffered, ui.byCount, words)
    // Плитка голосования держит счёт, имя и подпись под ним — и просит 62.3 dp
    // на компактной шкале при масштабе 1.0 против 48, которыми её ограничивал общий пол.
    // Подпись резервируется всегда, а не когда она есть: номера голосующих появляются
    // под именем с первой поднятой рукой.
    val tile = rememberSeatTileContent(voting = true, note = true)
    val ladder = VoteRhythm.roundLadder(slots)
    val layout = VoteRhythm.layout(
        available = available,
        seats = seats,
        screenWidth = screenWidth,
        chrome = ladder.map { fit -> VoteRhythm.roundChrome(fit, slots) },
        tileFloor = tile.floor,
    )
    val fit = ladder[layout.step]

    // **Отказ показывается только когда виноват масштаб** — то же правило, что у мастера
    // ночи. Тот же расчёт прогоняется на 1.0, и если без системного масштаба стол встаёт,
    // кнопка «не масштабировать игровые экраны» действительно чинит экран. Если сетка
    // зажата и без масштаба — виноват телефон, и врать ведущему кнопкой нельзя: он получит
    // прокручиваемую сетку, а не отказ.
    if (layout.strained) {
        val plain = Density(density.density, fontScale = 1f)
        val plainSlots = roundSlots(measurer, plain, day, title, score, seats, width, ui.skipOffered, ui.byCount, words)
        val plainTile = rememberSeatTileContent(voting = true, note = true, density = plain)
        val plainStrained = VoteRhythm.layout(
            available = available,
            seats = seats,
            screenWidth = screenWidth,
            chrome = VoteRhythm.roundLadder(plainSlots).map { step -> VoteRhythm.roundChrome(step, plainSlots) },
            tileFloor = plainTile.floor,
        ).strained
        if (!plainStrained) {
            GameFontScaleRefusal(
                title = words.scaleRefusalTitle,
                reason = gameSlotRefusal(
                    listOf(
                        PinnedSlot(words.scaleRefusalTitleSlotName, fit.titleSlot, slots.title),
                        PinnedSlot(words.scaleRefusalSeatTileName, SeatGridMetrics.FLOOR, tile.height),
                    ),
                    stringResource(R.string.common_game_slot_template),
                    stringResource(R.string.common_game_slot_refusal),
                ) ?: words.scaleRefusalFallback,
                onIgnoreScale = onIgnoreScale,
                modifier = Modifier.weight(1f),
            )
            return
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        if (fit.showRibbon) VoteRibbon(columns = circles, height = slots.ribbon)
        // `heightIn`, а не `height`, и никакого `clipToBounds`: закреплённая высота
        // вместе с ножом — это и есть молчаливая обрезка. Слот держит ритм снизу,
        // а если замер промахнулся, текст выйдет за него целым и видимым.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = fit.gapAboveTitle)
                .heightIn(min = fit.titleSlot),
        ) {
            Text(text = title, style = LocalGameTypeScale.current.cue, color = LocalMafiaColors.current.text)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = VoteRhythm.GAP_ABOVE_SCORE)
                .heightIn(min = slots.score),
        ) {
            Text(
                text = score,
                style = VoteRhythm.scoreStyle(LocalGameTypeScale.current),
                color = LocalMafiaColors.current.textDim,
            )
        }
        // Третья строка шапки — вопрос, как у мастера ночи и у обоих листов дня. Слот у неё
        // один на все круги: строка не меняется, и расти ей неоткуда, кроме масштаба.
        if (fit.showQuestion) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = VoteRhythm.GAP_ABOVE_QUESTION)
                    .heightIn(min = slots.question),
            ) {
                Text(
                    text = words.question,
                    style = LocalGameTypeScale.current.question,
                    color = LocalMafiaColors.current.textDim,
                )
            }
        }
        // Слота под предупреждение «голосов больше, чем игроков за столом» здесь нет:
        // с этого экрана его **нельзя получить**. Голоса вводят поимённо, `castVote`
        // отказывает не-живому и повторному, и сумма весов поданных не превосходит суммы
        // весов живых по построению (доказано перебором в `VoteControllerTest`).
        Spacer(Modifier.height(fit.gapUnderHeader))
    }

    SeatGrid(
        tiles = players.map { player ->
            val voters = ui.votersFor(player.seat)
            SeatTile(
                seatNo = player.seat,
                name = player.name,
                dead = !player.alive,
                eligible = player.seat in ui.standing,
                count = ui.tally[player.seat] ?: 0,
                note = voters.takeIf { it.isNotEmpty() }?.joinToString(" · ") { it.value.toString() },
                // Короткая форма на случай, когда мест в списке больше, чем влезает
                // в плитку: седьмая рука уже не помещается, а обрезанный список врёт
                // не про длину, а про состав (`SeatNoteLine`).
                noteShort = voters.takeIf { it.isNotEmpty() }?.let { VoteRhythm.handsNote(it, words) },
                fouls = fouls[player.seat] ?: 0,
            )
        },
        onTap = onPick,
        // **Долгое нажатие открывает карточку места, а не выдаёт фол сразу.** Жест один,
        // а что он откроет, решает экран ([[signs-and-glyphs#A seat tile is read over a shoulder]]):
        // ночью роль встаёт плашкой на плитке, пока палец прижат; днём открывается карточка,
        // которая называет роль и держит «+ Фол».
        onLongPress = onFoul,
        // Форма приходит посчитанной, а не выводится сеткой из отданной ей рамки: иначе
        // день и ночь считали бы одну и ту же геометрию порознь и разошлись бы молча
        // на одном и том же столе. `weight` при этом остаётся: он отдаёт сетке ровно
        // тот остаток, который есть на самом деле, — и в зажатом случае сетка
        // прокручивается, а кнопки круга остаются на экране.
        modifier = Modifier.weight(1f).fillMaxWidth(),
        // Растушёвка нужна и тогда, когда резерв под строку промаха отдан лестницей,
        // а строка висит: сетка на эти 52 dp ниже своего роста, и без растушёвки нижний
        // ряд обрывается ровно так же, как при зажатой раскладке. Считает это экран,
        // а не расчёт: расчёт знает про резерв, а про то, висит ли строка сейчас, — нет.
        form = layout.grid.copy(
            scrolls = layout.grid.scrolls || (skipMissed != null && !fit.reserveMissedSkip),
        ),
    )

    // Место под строку промаха занято всегда — пока лестница не дошла до последней ступени
    // и не отдала этот резерв. Отданный, он не двигает ни одного места: сетка стоит выше
    // строки и прижата к верху своего места, поэтому она становится ниже и прокручивается,
    // а плитки остаются там же, где были.
    if (ui.skipOffered && fit.reserveMissedSkip) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = VoteRhythm.GAP_ABOVE_BUTTON)
                .heightIn(min = slots.missedSkip),
        ) {
            MissedSkip(skipMissed = skipMissed, ui = ui, words = words)
        }
    } else if (ui.skipOffered && skipMissed != null) {
        // Резерв отдан — значит и зазор над строкой берётся только вместе со строкой:
        // пустой отступ стоил бы 8 dp круглые сутки ради строки, которой сейчас нет,
        // и на 320 × 480 ровно этих восьми не хватало нижнему ряду сетки.
        Box(modifier = Modifier.fillMaxWidth().padding(top = VoteRhythm.GAP_ABOVE_BUTTON)) {
            MissedSkip(skipMissed = skipMissed, ui = ui, words = words)
        }
    }

    if (fit.showUndo) {
        // **В режиме счёта ряда нет вовсе.** «Отдано N из M» считает поимённые голоса,
        // которых там не бывает: строка показывала «Отдано 0 из 4» рядом с «подано 2»,
        // а кнопка снятия не имела чего снимать. Сетку это не двигает — слот тоже нулевой.
        if (!ui.byCount) UndoRow(ui = ui, height = slots.undoRow, words = words, onSetVoters = onSetVoters)
    }

    RoundButtons(
        inRow = fit.buttonsInRow,
        skipOffered = ui.skipOffered,
        words = words,
        onFinishRound = onFinishRound,
        onAskSkip = onAskSkip,
    )
}

/**
 * Лента кругов дня — тот же `PhaseRibbon`, что держит шаги ночи.
 *
 * Поля она рисует себе сама, и здесь их ноль: колонка экрана уже отступила на 24 dp,
 * а отступ от отступа сдвинул бы ленту относительно заголовка под ней.
 *
 * `headsOnly` тут не выбор раскладки, а факт: у круга голосования нет ролей, которые можно
 * было бы показать под заголовком, — и полоса ролей поэтому нулевая. Ступень ленты «только
 * заголовки», которой ночь платит на низком экране, дню отдавать нечего: он на ней стоит
 * с самого начала.
 */
@Composable
private fun VoteRibbon(columns: List<PhaseColumn>, height: Dp) {
    PhaseRibbon(
        columns = columns,
        headsOnly = true,
        rolesHeight = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = VoteRhythm.GAP_ABOVE_RIBBON)
            .height(height),
        sidePad = 0.dp,
    )
}

/**
 * Сколько рук записано — и как снять последнюю.
 *
 * **Кнопка снимает один голос, а не круг.** «Отменить голосование» на экране исхода
 * пересчитывает день заново; эта возвращает к неголосовавшим одно место — то, чью руку
 * записали последней. Просчёт случается в момент, а не через три места, и путь к нему
 * должен быть в одно нажатие, а не в четыре (открыть кандидата, найти место, снять
 * отметку, подтвердить).
 *
 * **Снятие идёт тем же `onSetVoters`, каким шла отметка.** Второго пути записи голоса
 * заводить нельзя: контроллер и так умеет «вот полный список рук за этого кандидата»,
 * и снятие — это тот же список без одного места. Отдельный `retractVote` наружу дал бы
 * два способа менять один и тот же круг, и разойтись они смогли бы молча.
 *
 * Кнопки нет, пока снимать нечего, а **ряд стоит всегда**: пропадающий ряд двигал бы сетку
 * под пальцем ведущего ровно в тот момент, когда он подаёт первый голос.
 */
@Composable
private fun ColumnScope.UndoRow(
    ui: VoteUiState,
    height: Dp,
    words: VoteWords,
    onSetVoters: (candidate: SeatNo, voters: Set<SeatNo>) -> Unit,
) {
    val last = ui.lastBallot
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = VoteRhythm.GAP_ABOVE_BUTTON)
            .heightIn(min = height),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = VoteRhythm.castLine(ui.ballots.size, ui.alive.size, words),
            style = VoteRhythm.castStyle,
            color = LocalMafiaColors.current.textDim,
        )
        if (last != null) {
            MafiaOutlinedButton(
                text = undoWords().vote,
                onClick = { onSetVoters(last.second, ui.votersFor(last.second).toSet() - last.first) },
                size = MafiaButtonSize.XS,
            )
        }
    }
}

/** Чего не хватило городу в последней попытке отказаться. Пусто, пока попытки не было. */
@Composable
private fun MissedSkip(skipMissed: Int?, ui: VoteUiState, words: VoteWords) {
    if (skipMissed == null) return
    Text(
        text = VoteRhythm.missedSkipLine(skipMissed, ui.alive.size, ui.skipNeeded, words),
        style = MafiaType.body,
        color = LocalMafiaColors.current.warn,
    )
}

/**
 * Кнопки круга: столбиком, как нарисовано, и в один ряд на последней ступени лестницы ([[the-game-screens-on-any-phone#A short screen is paid for in a fixed order, and refusal is not in it]]).
 *
 * Ряд — не новый вид кнопок: той же парой стоят «Отмена» и «Готово» на листе выбора
 * и на отказе города. Ступень стоит ровно то, что стоит убранная строка, — 64 dp,
 * и это больше, чем даёт вся остальная лестница круга.
 */
@Composable
private fun RoundButtons(
    inRow: Boolean,
    skipOffered: Boolean,
    words: VoteWords,
    onFinishRound: () -> Unit,
    onAskSkip: () -> Unit,
) {
    if (skipOffered && inRow) {
        RoundButtonsInRow(words = words, onFinishRound = onFinishRound, onAskSkip = onAskSkip)
        return
    }
    MafiaButton(
        text = words.finishRound,
        onClick = onFinishRound,
        modifier = Modifier.fillMaxWidth().padding(top = VoteRhythm.GAP_ABOVE_BUTTON),
    )
    // Кнопки отказа нет вовсе, если стол правила не включал: ведущему нечего предлагать городу.
    if (skipOffered) {
        MafiaOutlinedButton(
            text = words.declineToVote,
            onClick = onAskSkip,
            modifier = Modifier.fillMaxWidth().padding(top = VoteRhythm.GAP_ABOVE_BUTTON),
        )
    }
}

/**
 * Та же пара в один ряд — последняя ступень лестницы круга.
 *
 * Отдельной функцией, а не веткой внутри [RoundButtons]: главное действие на экране одно,
 * и залитая кнопка у него одна ([[buttons-and-shapes#At most one filled button on a screen]]). Две залитых в одном теле — это ровно то, что ловит
 * `ButtonRegistryTest`, и ловит правильно: читающему тело не видно, что они исключают
 * друг друга.
 */
@Composable
private fun RoundButtonsInRow(words: VoteWords, onFinishRound: () -> Unit, onAskSkip: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().padding(top = VoteRhythm.GAP_ABOVE_BUTTON)) {
        // Три строки, а не одна: на половине ширины «Не голосовать» в строку не встаёт,
        // и при `maxLines = 1` от подписи оставалось «Не» — обрезок молча, ровно тот,
        // против которого написано правило ([[the-game-screens-on-any-phone#Nothing is clipped in silence]]). Кнопка держит рост минимумом и растёт с подписью;
        // выросшую высоту берёт и расчёт ([VoteRhythm.buttonHeight]).
        MafiaOutlinedButton(
            text = words.declineToVote,
            onClick = onAskSkip,
            maxLines = 3,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(VoteRhythm.BUTTON_GAP))
        MafiaButton(
            text = words.finishRound,
            onClick = onFinishRound,
            maxLines = 3,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * Самая высокая подпись кнопки круга на ширине [width].
 *
 * Меряется **обе подписи**, а не та, что кажется длиннее: в ряду половинной ширины
 * «Не голосовать» переносится на две строки, «Подвести круг» — тоже, и какая из них выше
 * при этом системном масштабе, решает замер. Из ширины кнопки вычитаются её собственные
 * поля: подпись живёт в них, а не во всей кнопке.
 */
@Composable
private fun buttonLabel(measurer: TextMeasurer, density: Density, width: Dp, words: VoteWords): Dp {
    val room = (width - MafiaButtonSize.M.padding * 2).coerceAtLeast(0.dp)
    return listOf(words.finishRound, words.declineToVote).maxOf { label ->
        measuredTextHeight(measurer, density, mafiaButtonTextStyle(MafiaButtonSize.M, filled = true), label, room)
    }
}

/**
 * Полоса ленты кругов по замеру её заголовка.
 *
 * Меряется **тем же стилем и тем же образцом, что и лента ночи** (`RibbonTitleStyle`,
 * `RIBBON_SAMPLE`), а складывается тем же кодом (`VoteRhythm.ribbonSlot`). Лента одна
 * на день и ночь, и второй способ посчитать её высоту разошёлся бы с первым молча.
 */
private fun ribbonSlot(measurer: TextMeasurer, density: Density, width: Dp): Dp =
    VoteRhythm.ribbonSlot(measuredTextHeight(measurer, density, RibbonTitleStyle, RIBBON_SAMPLE, width))

/**
 * Замеры шапки круга — все разом и по одному месту.
 *
 * Отдельной функцией потому, что считается дважды: раз при этом системном масштабе и раз
 * при 1.0, чтобы отличить «виноват шрифт» от «виноват телефон». Два расчёта по одному
 * коду — единственный способ не дать им разойтись.
 */
@Composable
private fun roundSlots(
    measurer: TextMeasurer,
    density: Density,
    day: Int,
    title: String,
    score: String,
    seats: Int,
    width: Dp,
    skipOffered: Boolean,
    byCount: Boolean,
    words: VoteWords,
): VoteRhythm.RoundSlots {
    val scale = LocalGameTypeScale.current
    // Ширмы больше нет, и вычитать из строки дня нечего: она получает всю ширину.
    // Замер под неё остаётся — «День 1 · голосование» на 320 dp при масштабе 1.5 всё равно
    // может встать в два ряда, и слот обязан это выдержать.
    // Ширина, на которой рисуется «Отдано N из M»: ряд она делит с кнопкой снятия,
    // и мерить строку по всему экрану значило бы недосчитать ряда. Ширина кнопки —
    // её подпись плюс собственные поля, то есть ровно то, чем она встанет.
    val undoButton = measuredTextWidth(
        measurer,
        density,
        mafiaButtonTextStyle(MafiaButtonSize.XS, filled = false),
        undoWords().vote,
    ) + MafiaButtonSize.XS.padding * 2
    val castRoom = (width - undoButton - VoteRhythm.BUTTON_GAP).coerceAtLeast(0.dp)
    return VoteRhythm.RoundSlots(
        dayRow = VoteRhythm.dayRowHeight(
            measuredTextHeight(
                measurer,
                density,
                MafiaType.label,
                VoteRhythm.dayLine(day, words),
                width,
            ),
        ),
        ribbon = ribbonSlot(measurer, density, width),
        title = VoteRhythm.titleSlot(title, seats, words) { text ->
            measuredTextHeight(measurer, density, scale.cue, text, width)
        },
        // Пол в два ряда — из макета: заголовок стоит в слоте на две строки независимо
        // от того, занял он одну или две. Лестница отдаёт этот пол, а закрепление
        // по замеру остаётся: между кругами сетка не ездит и после уступки.
        titleFloor = measuredRowsHeight(measurer, density, scale.cue, rows = 2),
        score = VoteRhythm.scoreSlot(score, seats, words) { text ->
            measuredTextHeight(measurer, density, VoteRhythm.scoreStyle(scale), text, width)
        },
        question = measuredTextHeight(measurer, density, scale.question, words.question, width),
        undoRow = if (byCount) {
            0.dp
        } else {
            VoteRhythm.undoRowHeight(
                VoteRhythm.castSlot(VoteRhythm.castLine(0, seats, words), seats, words) { text ->
                    measuredTextHeight(measurer, density, VoteRhythm.castStyle, text, castRoom)
                },
            )
        },
        missedSkip = if (skipOffered) {
            VoteRhythm.missedSkipSlot(seats, words) { text ->
                measuredTextHeight(measurer, density, MafiaType.body, text, width)
            }
        } else {
            0.dp
        },
        button = VoteRhythm.buttonHeight(buttonLabel(measurer, density, width, words)),
        buttonInRow = VoteRhythm.buttonHeight(
            buttonLabel(measurer, density, (width - VoteRhythm.BUTTON_GAP) / 2, words),
        ),
        skipOffered = skipOffered,
    )
}

/**
 * Вопрос о пропуске: кто поднял руку за то, чтобы сегодня не голосовать.
 *
 * Здесь стоят **все живые**, включая уже отдавших голос в круге, — это другой вопрос,
 * а не продолжение прежнего, и рука в нём поднимается заново. По той же причине нет
 * ни пометок «→ 5», ни «×2»: чужой голос ничему не мешает, а вес мэра в этом счёте
 * не участвует ([[what-computes-what#The town may refuse to vote]]).
 */
@Composable
private fun SkipPicker(
    ui: VoteUiState,
    players: List<PlayerState>,
    available: Dp,
    screenWidth: Dp,
    words: VoteWords,
    onCancel: () -> Unit,
    onConfirm: (Set<SeatNo>) -> Unit,
) {
    PickerSheet(
        // Отказ города — свой экран (11c) со своими закреплёнными слотами, а не часть 11.
        // В списке `ScaledGameScreen` ([[the-game-screens-on-any-phone#Which screens may ignore the system font scale]]) его не было, и переключатель до него не доходил.
        screen = ScaledGameScreen.CITY_SKIP,
        players = players,
        available = available,
        screenWidth = screenWidth,
        // Отдавать этому листу нечего — ступень одна. Но сетка на нём та же, и мерить её
        // надо так же ([[the-game-screens-on-any-phone#A short screen is paid for in a fixed order, and refusal is not in it]]): порядок стоит везде, где стоит сетка мест, а не только на мастере ночи.
        tileHasNote = false,
        initialChosen = emptySet(),
        words = words,
        onCancel = onCancel,
        onConfirm = onConfirm,
        confirmLabel = { chosen -> String.format(words.finishRoundCountTemplate, chosen.size) },
        header = { measure, chosen ->
            val title = words.skipQuestionTitle
            // Счёт поднятых рук меняется под пальцем ведущего — от «за пропуск 0» до «за
            // пропуск 10», — и вместе с числом знаков меняется число рядов. Слот снят
            // с самой широкой строки счёта, какую этот стол может показать.
            val score = VoteRhythm.skipScoreLine(chosen.size, ui.alive.size, ui.skipNeeded, words)
            val titleSlot = measure.text(measure.scale.cue, title)
            val scoreSlot = VoteRhythm.skipScoreSlot(score, players.size, words) { text ->
                measure.text(VoteRhythm.scoreStyle(measure.scale), text)
            }
            val ruleSlot = measure.text(MafiaType.micro, words.skipRule)
            SheetHeader(
                height = titleSlot + VoteRhythm.GAP_ABOVE_SCORE + scoreSlot +
                    VoteRhythm.SKIP_RULE_GAP + ruleSlot,
            ) {
                Box(modifier = Modifier.fillMaxWidth().heightIn(min = titleSlot)) {
                    Text(text = title, style = measure.scale.cue, color = LocalMafiaColors.current.text)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = VoteRhythm.GAP_ABOVE_SCORE)
                        .heightIn(min = scoreSlot),
                ) {
                    Text(
                        text = score,
                        style = VoteRhythm.scoreStyle(measure.scale),
                        color = LocalMafiaColors.current.textDim,
                    )
                }
                // Строка стоит всегда и не зависит ни от одного состояния листа, поэтому слот
                // у неё — просто её собственный замер: расти ей неоткуда, кроме системного
                // масштаба, а под ним она вырастет вместе со слотом.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = VoteRhythm.SKIP_RULE_GAP, bottom = VoteRhythm.GAP_UNDER_HEADER)
                        .heightIn(min = ruleSlot),
                ) {
                    Text(
                        text = words.skipRule,
                        style = MafiaType.micro,
                        color = LocalMafiaColors.current.textDim,
                    )
                }
            }
        },
        tile = { player, chosen ->
            SeatTile(
                seatNo = player.seat,
                name = player.name,
                dead = !player.alive,
                eligible = player.alive,
                selected = player.seat in chosen,
            )
        },
    )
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
    available: Dp,
    screenWidth: Dp,
    words: VoteWords,
    onCancel: () -> Unit,
    onConfirm: (Set<SeatNo>) -> Unit,
) {
    PickerSheet(
        // Лист выбора голосующих — свой экран (11b) со своими закреплёнными слотами.
        // Прошлый список экранов-исключений его не знал.
        screen = ScaledGameScreen.VOTER_PICKER,
        players = players,
        available = available,
        screenWidth = screenWidth,
        // Плитка листа держит имя и подпись «→ 5» под ним — пол считается по ним, а не по 48.
        tileHasNote = true,
        initialChosen = ui.votersFor(candidate).toSet(),
        words = words,
        onCancel = onCancel,
        onConfirm = onConfirm,
        confirmLabel = { chosen -> String.format(words.confirmCountTemplate, chosen.sumOf { ui.weights[it] ?: 1 }) },
        header = { measure, _ ->
            // Лист открывают по нескольким кандидатам за круг, и сетка внутри него обязана
            // стоять на месте между открытиями: «Кто голосует за Александру» и «Кто голосует
            // за Яна» — разной высоты. Набор известен заранее: это выставленные места круга.
            // Имя в винительном, без номера ([[how-the-words-are-chosen#A name stands where a seat number would]]): номер сетка уже сообщает позицией.
            val title = pickerTitle(candidate, names, words)
            val titleSlot = VoteRhythm.voterPickerTitleSlot(
                current = title,
                others = VoteRhythm.voterPickerTitles(ui.standing) { seat -> pickerTitle(seat, names, words) },
            ) { text -> measure.text(measure.scale.cue, text) }
            val hint = words.markAllHandsHint
            val hintSlot = measure.text(measure.scale.question, hint)
            SheetHeader(height = titleSlot + VoteRhythm.GAP_ABOVE_SCORE + hintSlot) {
                Box(modifier = Modifier.fillMaxWidth().heightIn(min = titleSlot)) {
                    Text(text = title, style = measure.scale.cue, color = LocalMafiaColors.current.text)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = VoteRhythm.GAP_ABOVE_SCORE, bottom = VoteRhythm.GAP_UNDER_HEADER)
                        .heightIn(min = hintSlot),
                ) {
                    Text(text = hint, style = measure.scale.question, color = LocalMafiaColors.current.textDim)
                }
            }
        },
        tile = { player, chosen ->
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
    )
}

/**
 * Замерочный набор шапки листа: всё, чем меряют строку, — и ничего больше.
 *
 * Существует потому, что шапку **обязан считать тот, кто её рисует**. Слот заголовка нужен
 * лестнице уступок до отрисовки, а нарисован он будет после; посчитай его дважды — и два
 * числа разойдутся молча, а сетка уедет между шагами ([[the-game-screens-on-any-phone#Pinned header slots hold the seat grid still]]).
 */
private class SheetMeasure(
    val scale: GameTypeScale,
    private val measurer: TextMeasurer,
    private val density: Density,
    private val width: Dp,
) {
    /** Высота строки [text] стилем [style] в ширину листа. */
    fun text(style: TextStyle, text: String): Dp = measuredTextHeight(measurer, density, style, text, width)
}

/**
 * Шапка листа: её рост и её отрисовка — **одним объектом**, потому что это одно и то же,
 * посчитанное для двух разных нужд.
 *
 * @param height всё, что шапка занимает, кроме зазора под ней: его добавляет
 *   [VoteRhythm.pickerChrome].
 */
private class SheetHeader(val height: Dp, val content: @Composable ColumnScope.() -> Unit)

/**
 * Лист поверх круга — общий скелет обоих: выбора голосующих (11b) и отказа города (11c).
 *
 * Порядок на экране один и тот же и не обсуждается: шапка, **сетка мест во весь остаток**,
 * пустой ряд вместо чужого, ряд «Отмена — подтвердить». Различий у листов ровно пять, и все
 * пять — параметры: какой это экран для шкалы ([[the-game-screens-on-any-phone#Which screens may ignore the system font scale]]), что в шапке, что написано на плитке, что
 * на кнопке и с чего начинается набор отмеченных.
 *
 * До этого скелет стоял двумя копиями по сто двадцать строк, и разошлись бы они на первой
 * же правке ритма — а правка ритма листа это правка того, **где стоит сетка**: обе копии
 * держат пустой ряд, которого на листе нет, чтобы плитка осталась под тем же пальцем,
 * которым лист открыли. Разъехавшись, они дали бы сетку, прыгающую при открытии листа, —
 * ровно то, против чего этот ряд и резервируется.
 */
@Composable
private fun PickerSheet(
    screen: ScaledGameScreen,
    players: List<PlayerState>,
    available: Dp,
    screenWidth: Dp,
    tileHasNote: Boolean,
    initialChosen: Set<SeatNo>,
    words: VoteWords,
    onCancel: () -> Unit,
    onConfirm: (Set<SeatNo>) -> Unit,
    confirmLabel: (Set<SeatNo>) -> String,
    header: @Composable (SheetMeasure, Set<SeatNo>) -> SheetHeader,
    tile: (PlayerState, Set<SeatNo>) -> SeatTile,
) {
    // Без ключей намеренно: лист живёт ровно столько, сколько открыт, и закрывается снятием
    // состояния снаружи, унося отмеченное с собой.
    var chosen by remember { mutableStateOf(initialChosen) }
    BackHandler { onCancel() }

    GameScreenScale(screen) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(LocalMafiaColors.current.raised)
                .padding(VoteRhythm.SCREEN_PAD),
        ) {
            val measure = SheetMeasure(
                scale = LocalGameTypeScale.current,
                measurer = rememberTextMeasurer(),
                density = LocalDensity.current,
                width = screenWidth - VoteRhythm.SCREEN_PAD * 2,
            )
            val head = header(measure, chosen)
            val tileContent = rememberSeatTileContent(voting = false, note = tileHasNote)
            // Тот же ряд круга, который лист держит пустым, — считается его же кодом,
            // чтобы два экрана не разошлись на первой правке ритма.
            val undoRow = VoteRhythm.undoRowHeight(
                VoteRhythm.castSlot(VoteRhythm.castLine(0, players.size, words), players.size, words) { text ->
                    measure.text(VoteRhythm.castStyle, text)
                },
            )
            val layout = VoteRhythm.layout(
                available = available,
                seats = players.size,
                screenWidth = screenWidth,
                chrome = listOf(VoteRhythm.pickerChrome(header = head.height, undoRow = undoRow)),
                tileFloor = tileContent.floor,
            )

            head.content(this)

            SeatGrid(
                tiles = players.map { player -> tile(player, chosen) },
                onTap = { seat -> chosen = if (seat in chosen) chosen - seat else chosen + seat },
                modifier = Modifier.weight(1f).fillMaxWidth(),
                form = layout.grid,
            )

            // **Пустой ряд вместо чужого.** Лист открывают нажатием по плитке круга, и после
            // открытия плитки обязаны остаться под тем же пальцем. У круга под сеткой стоит ряд
            // «Отдано N из M» со снятием голоса; у листа его нет, и сетка, прижатая к низу своей
            // рамки, уезжала вниз ровно на его высоту — замер на телефоне владельца дал 48.1 dp.
            //
            // Резерв стоит **в разметке**, а не в `chrome`: `chrome` кормит лестницу уступок,
            // то есть решает, какого размера плитка, а не где стоит рамка. Рамка сетки — это
            // `weight(1f)`, и кончается она там, где начинается то, что под ней. Первую попытку
            // я сделал в `chrome` и проверил замером на устройстве: сетка не сдвинулась ни на
            // пиксель.
            Spacer(Modifier.height(VoteRhythm.sheetGridReserve(undoRow)))

            Row(modifier = Modifier.fillMaxWidth().padding(top = VoteRhythm.PICKER_BUTTON_GAP)) {
                MafiaOutlinedButton(text = words.cancel, onClick = onCancel, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(12.dp))
                MafiaButton(
                    text = confirmLabel(chosen),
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
    words: VoteWords,
    onAnswer: (Boolean) -> Unit,
) {
    Column(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center) {
        Text(text = words.tieAgainTitle, style = MafiaType.cue, color = LocalMafiaColors.current.text)
        Text(
            text = raiseAllQuestionText(ui.raiseAllCandidates, names, words),
            style = MafiaType.question,
            color = LocalMafiaColors.current.textDim,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
    Row(modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
        // Ступень L — единственная её кнопка в приложении: рост 96 стоял здесь и до
        // лесенки, только своим числом и с кеглем реплики. Кегль теперь тоже ступени —
        // 22 вместо 34: лесенка держит высоту и кегль одной парой, и вынуть из неё
        // половину значило бы завести шкалу, которой никто не следует ([[buttons-and-shapes#The button ladder]]).
        MafiaButton(
            text = words.yes,
            onClick = { onAnswer(true) },
            size = MafiaButtonSize.L,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        MafiaOutlinedButton(
            text = words.no,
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
    words: VoteWords,
    onCancel: () -> Unit,
    onContinue: () -> Unit,
) {
    val outcome = checkNotNull(ui.outcome)
    Column(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center) {
        Text(text = outcomeTitle(outcome, ui.leaders, names, words), style = MafiaType.result, color = LocalMafiaColors.current.text)
        outcomeAside(outcome, ui.alive.size, words)?.let { aside ->
            Text(text = aside, style = MafiaType.body, color = LocalMafiaColors.current.textDim, modifier = Modifier.padding(top = 12.dp))
        }
    }
    // **Одна строка, и отмена в ней — знаком, а не словом.**
    //
    // Пока «переиграть день» стояла в нижнем ряду словом во всю половину, она занимала
    // ту же полосу, что «Подвести круг» на предыдущем экране: 2486..2652 px на телефоне
    // владельца, совпадение до пикселя. Ведущий подводит круг, поднимает глаза объявить
    // исход и жмёт вслепую туда же — и отменяет весь день.
    //
    // Знак слева ту же ловушку закрывает геометрией: «Подвести круг» стоит во всю ширину,
    // её центр — 636 px, а знак занимает 71..238. Слепое нажатие в центр приходит
    // на «Дальше», как и на всех прочих экранах партии. Ряд при этом остался одной строкой
    // и той же геометрии, что нижний ряд ночи (`BottomRow`).
    BottomRow(onBack = onCancel, backLabel = undoWords().day) {
        MafiaButton(text = words.next, onClick = onContinue, modifier = Modifier.weight(1f))
    }
}

/**
 * Заголовок листа выбора голосующих для одного кандидата.
 *
 * Живёт функцией, а не строкой в разметке, потому что заголовок считается **дважды**:
 * один раз для открытого кандидата и один раз для всех выставленных мест круга — слот
 * заголовка закреплён на весь круг, иначе сетка листа ездит между открытиями. Две записи
 * одного выбора конструкции разошлись бы молча, и разошлись бы ровно на прозвище.
 */
internal fun pickerTitle(seat: SeatNo, names: SeatNames, words: VoteWords): String =
    names.accusative(seat)
        ?.let { VoteRhythm.voterPickerTitle(it, words) }
        ?: VoteRhythm.voterPickerTitleNominal(names.nominative(seat), words)

/**
 * Вопрос про поднятие всех — перечисление, и потому оно всё в одном падеже.
 *
 * Двоеточие тут стояло и раньше, и после него законно стоит именительный: имена в списке
 * называют, а не дополняют глагол. Пока у всех имён есть вторая форма, фраза говорит ею —
 * так она читается привычнее; хватает одного прозвища, чтобы весь список перешёл
 * в именительный, потому что список в двух падежах читают вслух со спотыканием.
 */
internal fun raiseAllQuestionText(candidates: List<SeatNo>, names: SeatNames, words: VoteWords): String {
    val declinable = candidates.all { names.declinable(it) }
    val listed = candidates.joinToString(" ${words.andConjunction} ") { seat ->
        if (declinable) checkNotNull(names.accusative(seat)) else names.nominative(seat)
    }
    return String.format(words.raiseAllQuestionTemplate, listed)
}

/**
 * Пять исходов — пять фраз ([[what-the-room-decides#Each end of a vote has its own phrase]]). Четыре причины `VoteEnd` и отказ города голосовать,
 * которого среди них нет: «город отказался» — не «никто не уходит», это несостоявшийся
 * выбор. `PROTECTED` называет прикрытого поимённо: `Decided` при защите отдаёт пустой
 * список изгнанных, и без лидеров круга сказать было бы нечего, кроме общего
 * «никто не уходит», — а это уже другая фраза, чужая.
 */
internal fun outcomeTitle(outcome: VoteOutcome, leaders: List<SeatNo>, names: SeatNames, words: VoteWords): String =
    when (outcome) {
        is VoteOutcome.Skipped -> words.skippedTitle
        is VoteOutcome.Decided -> decidedTitle(outcome.step, leaders, names, words)
    }

private fun decidedTitle(result: VoteStep.Decided, leaders: List<SeatNo>, names: SeatNames, words: VoteWords): String =
    when (result.reason) {
        VoteEnd.ELIMINATED -> {
            val who = result.eliminated.joinToString(" ${words.andConjunction} ") { names.nominative(it) }
            val template = if (result.eliminated.size == 1) words.leavesSingularTemplate else words.leavesPluralTemplate
            String.format(template, who)
        }
        VoteEnd.NOBODY_VOTED -> words.nobodyRaisedHands
        VoteEnd.TIE_UNRESOLVED -> words.tieUnresolvedTitle
        // «Под защитой», а не «$who прикрыт»: с именем вместо номера род стал виден,
        // и «Лена прикрыт» читалось бы ошибкой. Оборот без рода и без числа заодно
        // избавил строку от второй ветки на двоих прикрытых.
        VoteEnd.PROTECTED -> String.format(
            words.protectedTemplate,
            leaders.joinToString(" ${words.andConjunction} ") { names.nominative(it) },
        )
    }

/** Правда экрана и правда вслух расходятся только у защиты — и экран об этом предупреждает. */
internal fun outcomeAside(outcome: VoteOutcome, alive: Int, words: VoteWords): String? = when (outcome) {
    is VoteOutcome.Skipped -> String.format(words.skippedAsideTemplate, outcome.votesFor, alive)
    is VoteOutcome.Decided -> when (outcome.step.reason) {
        VoteEnd.PROTECTED -> words.asideProtected
        VoteEnd.NOBODY_VOTED -> words.asideNobodyVoted
        VoteEnd.TIE_UNRESOLVED -> words.asideTieUnresolved
        VoteEnd.ELIMINATED -> null
    }
}

/**
 * Карточка места поверх круга: **кто это, что про него известно и что с ним можно сделать**.
 *
 * Открывается долгим нажатием — тем же жестом, каким открывался лист фолов. Жест сохранён,
 * ответ на него изменился: лист фолов был единственным ответом на незаданный вопрос, а
 * вопрос у ведущего в этот момент шире — «кто на седьмом месте и что у него». Карточка
 * задаёт вопрос вслух и оставляет фол одним из ответов.
 *
 * **Роль названа.** Экран этот стоит перед ведущим, а не перед столом: он сам открывает
 * карточку, телефон у него в руке. Ночью роли и так открыты на доске, и прятать их днём
 * значило бы заставлять ведущего вспоминать состав.
 *
 * **Карточка стоит выше центра.** По центру она вставала ровно на середину сетки, то есть
 * закрывала собой то место, про которое рассказывает. Подъём — [CARD_RISE], и он не
 * «немного повыше на глаз»: это высота ряда плиток вместе с зазором, то есть ровно столько,
 * чтобы плитка выехала из-под карточки целиком.
 */
@Composable
private fun BoxScope.SeatActionLayer(
    seat: SeatNo,
    /** Где стоит плитка, по которой нажали, — в координатах корня. */
    over: Rect,
    name: String,
    role: Role?,
    fouls: Int,
    limit: Int,
    words: VoteWords,
    onFoul: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalMafiaColors.current
    BackHandler { onDismiss() }

    // Карточка принадлежит месту, по которому нажали, и встаёт над ним кадром: движения
    // в приложении нет ([[motion-spec#The state of it]]).

    // Подложка гасит остальные плитки и закрывает слой касанием: слой открыт жестом,
    // и закрываться он обязан тем, что под рукой, а не поиском кнопки.

    val dim = SCRIM

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.shield.copy(alpha = dim))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
                onClickLabel = words.closeSeatCard,
            ),
    )

    // **Карточка встаёт над своей плиткой.** Прежде она стояла в середине экрана, поднятая
    // на рост плитки, — и на столе, где места идут в два ряда, карточка нижнего места
    // открывалась вверху, далеко от него. Решение владельца звучало «немного выше карточки
    // на поле», и «карточки» тут значит той самой, а не любой.
    //
    // Считается от верхнего края плитки: карточка садится над ним с зазором сетки и своей
    // высотой. Если места не хватает — верх плитки близко к шапке, — карточка опускается
    // под плитку тем же зазором: закрыть собой соседей она может, а уехать за край экрана
    // не имеет права.
    val density = LocalDensity.current
    var cardHeight by remember { mutableStateOf(0) }
    val cardY = with(density) {
        val gap = SeatGridMetrics.GAP.toPx()
        val above = over.top - gap - cardHeight
        if (above >= 0f) above else (over.bottom + gap)
    }

    Column(
        modifier = Modifier
            .align(Alignment.TopStart)
            .offset { IntOffset(x = 0, y = cardY.roundToInt()) }
            .onSizeChanged { cardHeight = it.height }
            .padding(horizontal = 32.dp)
            .clip(RoundedCornerShape(CARD_RADIUS))
            .background(colors.raised)
            .padding(20.dp),
    ) {
        Text(
            text = "${seat.value} · $name",
            style = MafiaType.question,
            color = colors.text,
        )
        // Фракция и роль одной строкой и цветом фракции: два слова про одно, и разводить
        // их по строкам значило бы обещать, что это разные сведения.
        Text(
            text = if (role == null) words.roleNotAssigned else "${voteFactionWord(role.faction, words)} · ${role.name}",
            style = MafiaType.micro,
            color = if (role == null) colors.textInert else markColor(role.faction, colors),
            modifier = Modifier.padding(top = 4.dp),
        )
        Text(
            text = foulScoreLine(
                fouls,
                limit,
                stringResource(R.string.common_foul_score_not_counted),
                stringResource(R.string.common_foul_score_template),
            ),
            style = MafiaType.micro,
            color = colors.textDim,
            modifier = Modifier.padding(top = 12.dp),
        )
        MafiaButton(
            text = words.giveFoul,
            onClick = onFoul,
            size = MafiaButtonSize.S,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        )
    }
}

/** Скругление карточки — то же 28, что у карточки показа роли ([[buttons-and-shapes#Each component has its own pair of radii]]). */
private val CARD_RADIUS = 28.dp

/** Насколько гаснут плитки под слоем. Та же доля, что у подложки листа. */
private const val SCRIM = 0.6f


/**
 * Сколько рук за кандидата — лист ввода счётом.
 *
 * **Счётчик, а не поле ввода.** Число тут маленькое (живых за столом от четырёх до
 * двадцати четырёх), меняется на единицу и вводится в темноте: клавиатура закрыла бы
 * пол-экрана ради двух нажатий, а промах по цифре ведущий бы не заметил.
 *
 * Потолок считается от чужих голосов: сумма поднятых рук не может превысить число живых,
 * и место, за которое уже отдали три из пяти, больше двух не примет. Считает это
 * контроллер, а счётчик лишь не даёт нажать выше — отказ, который видно до нажатия,
 * дешевле отказа после.
 */
@Composable
private fun BoxScope.CountPicker(
    candidate: SeatNo,
    ui: VoteUiState,
    name: String,
    words: VoteWords,
    onCancel: () -> Unit,
    onSet: (Int) -> Unit,
) {
    val colors = LocalMafiaColors.current
    val current = ui.tally[candidate] ?: 0
    val others = ui.tally.filterKeys { it != candidate }.values.sum()
    var votes by remember(candidate) { mutableIntStateOf(current) }

    RisingSheet(visible = true, onDismiss = onCancel, hugContent = true) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
        ) {
            Text(
                text = "${candidate.value} · $name",
                style = MafiaType.question,
                color = colors.text,
                modifier = Modifier.padding(top = 8.dp),
            )
            Text(
                text = words.handsRaisedHint,
                style = MafiaType.micro,
                color = colors.textDim,
                modifier = Modifier.padding(top = 4.dp),
            )

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Stepper(
                    value = votes,
                    onChange = { votes = it },
                    min = 0,
                    max = (ui.alive.size - others).coerceAtLeast(0),
                )
            }

            MafiaButton(
                text = words.done,
                onClick = { onSet(votes) },
                size = MafiaButtonSize.M,
                modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
            )
        }
    }
}
