package me.strlnkv.mafia.app.deal

import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.app.common.BottomRow
import me.strlnkv.mafia.app.common.abilityWords
import me.strlnkv.mafia.app.common.MafiaButton
import me.strlnkv.mafia.app.common.MafiaButtonSize
import me.strlnkv.mafia.app.common.MafiaOutlinedButton
import me.strlnkv.mafia.app.common.RoleGlyph
import me.strlnkv.mafia.app.common.SeatGrid
import me.strlnkv.mafia.app.common.SeatTile
import me.strlnkv.mafia.app.common.factionLabel
import me.strlnkv.mafia.app.common.factionWords
import me.strlnkv.mafia.app.common.markColor
import me.strlnkv.mafia.app.common.measuredTextHeight
import me.strlnkv.mafia.app.common.measuredTextWidth
import me.strlnkv.mafia.app.common.roleBriefing
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.engine.DealMode
import me.strlnkv.mafia.engine.Role
import me.strlnkv.mafia.engine.RoleCatalog
import me.strlnkv.mafia.engine.SeatNo

/**
 * Единственный момент, когда приложение уходит из-под контроля ведущего.
 * `FLAG_SECURE` ставится на весь этот экран, а не только на карточку показа: снимок задачи
 * Android сохраняет последний нарисованный кадр окна целиком, и ручной режим тоже держит
 * состав против ролей на экране. Флаг снимается в `onDispose` — это тело выполняется при
 * уходе с экрана любым путём (кнопка «дальше», системное «назад»), и это правильно: экран
 * остаётся секретным, пока он в композиции, а не только пока виден — снимок задачи берёт
 * последний кадр окна, видит его ведущий или нет.
 */
@Composable
fun DealScreen(
    state: DealUiState,
    catalog: RoleCatalog,
    onMarkSeat: (SeatNo) -> Unit,
    onNextRole: () -> Unit,
    onPreviousRole: () -> Unit,
    onMarkShown: (SeatNo) -> Unit,
    onAdvance: () -> Unit,
    onFinish: () -> Unit,
    /**
     * Возврат к составу стола. **Дверь рисуется**: системное «назад» отсюда уже
     * работает, но невидимая дверь — это дверь, которой не пользуются. Рассадка и состав
     * стола рисуют её нижним рядом, и раздача, стоящая между ними и партией, обязана
     * рисовать её тем же способом и на том же месте.
     */
    onBack: () -> Unit,
    /**
     * Показать предложение включить «Не беспокоить». Приходит `true` ровно один раз
     * за всё время жизни приложения — см. [onDoNotDisturbAnswered].
     */
    offerDoNotDisturb: Boolean = false,
    /** Уводит в системные настройки звука, где живёт режим. Вызывается по кнопке, не сам. */
    onOpenDoNotDisturb: () -> Unit = {},
    /** Ответ получен — оба ответа означают «больше не спрашивать». */
    onDoNotDisturbAnswered: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // **Activity берётся у `LocalActivity`, а не кастом контекста.** `LocalContext.current`
    // отдаёт то, что положил ближайший провайдер, и это не обязано быть Activity: при обёртке
    // контекста каст возвращал `null`, флаг молча не вставал, и экран раздачи оказывался
    // открыт снимку задачи — без единого признака на экране.
    val activity = LocalActivity.current
    DisposableEffect(activity) {
        val window = activity?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    Column(modifier = modifier.fillMaxSize().padding(IntroRhythm.SCREEN_PAD)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val title = if (state.mode == DealMode.MANUAL) {
                stringResource(R.string.deal_title_manual)
            } else {
                stringResource(R.string.deal_title_app)
            }
            Text(text = title, style = MafiaType.label, color = LocalMafiaColors.current.textDim, modifier = Modifier.weight(1f))
        }

        if (offerDoNotDisturb) {
            DoNotDisturbOffer(
                onOpen = {
                    onOpenDoNotDisturb()
                    onDoNotDisturbAnswered()
                },
                onSkip = onDoNotDisturbAnswered,
            )
        }

        when (state.mode) {
            DealMode.MANUAL -> IntroNight(
                state = state,
                catalog = catalog,
                onBack = onBack,
                onMarkSeat = onMarkSeat,
                onNextRole = onNextRole,
                onPreviousRole = onPreviousRole,
                onFinish = onFinish,
            )
            DealMode.APP_DEALS -> AppDeal(
                state = state,
                onBack = onBack,
                catalog = catalog,
                onMarkShown = onMarkShown,
                onAdvance = onAdvance,
                onFinish = onFinish,
            )
        }
    }
}

/**
 * **Предложение включить «Не беспокоить» — один раз за всё время, и только здесь**.
 *
 * Всплывающее уведомление приложение подавить не может: такого API нет, и баннер ляжет
 * поверх роли, которую в этот момент держит игрок. Единственное, что можно сделать честно, —
 * сказать об этом ведущему там, где это важно, и один раз.
 *
 * Не диалог: диалог отнимает экран и требует ответа, а ответ «не сейчас» здесь равноценен
 * «включил» — оба означают «больше не спрашивай». Строка с двумя кнопками спрашивает
 * ровно столько, сколько стоит вопрос.
 *
 * Кнопка уводит в системные настройки звука, а не включает режим сама: включить «Не беспокоить»
 * за пользователя приложение не вправе, и разрешения на это оно не просит.
 */
@Composable
private fun DoNotDisturbOffer(onOpen: () -> Unit, onSkip: () -> Unit) {
    val colors = LocalMafiaColors.current
    Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(
            text = stringResource(R.string.deal_dnd_message),
            style = MafiaType.note,
            color = colors.textDim,
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MafiaOutlinedButton(text = stringResource(R.string.deal_dnd_open_settings), onClick = onOpen, size = MafiaButtonSize.XS)
            MafiaOutlinedButton(text = stringResource(R.string.deal_dnd_not_now), onClick = onSkip, size = MafiaButtonSize.XS)
        }
    }
}

/**
 * Ночь знакомства: не «место 1 — какая роль?», а «просыпается мафия — кто это?».
 * Порядок вопросов — порядок пробуждения, его считает модель у `NightPlanner`.
 *
 * Плотность та же, что у мастера ночи: реплика роли крупно, под ней вопрос,
 * дальше та же `SeatGrid`, что на ночи и голосовании. Места, названные за прошлые роли,
 * стоят дырами: одно место — одна роль, и предлагать его снова незачем.
 */
@Composable
private fun IntroNight(
    state: DealUiState,
    catalog: RoleCatalog,
    onBack: () -> Unit,
    onMarkSeat: (SeatNo) -> Unit,
    onNextRole: () -> Unit,
    onPreviousRole: () -> Unit,
    onFinish: () -> Unit,
) {
    val question = state.currentQuestion
    if (question == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.deal_no_questions), style = MafiaType.body, color = LocalMafiaColors.current.textDim)
        }
        return
    }

    val role = catalog.role(question.roleId)

    // Ширина нужна до раскладки: сколько рядов займёт реплика, зависит от неё, а слот обязан
    // быть посчитан раньше, чем сетка встанет на своё место. `maxWidth` здесь — это уже
    // ширина за вычетом полей экрана: 312 dp на нарисованных 360.
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        // Шаблон реплики резолвится тут, а не внутри `cue`/`cueSlot`: обе функции — плоские,
        // без `Context`, и вызываются также из `remember`, чей расчёт не композируем
        // (Task 19, Stage 3, тот же приём, каким `MainViewModel.unreadable` получает слово
        // от вызывающего с областью видимости).
        val cueTemplate = stringResource(R.string.deal_cue_wakes)
        // Слот реплики закреплён по высоте — по той же причине, по какой всегда занято место
        // под строку отказа ниже: появившийся ряд сдвигает сетку под пальцем ведущего, и
        // следующий тап попадает не в то место. «Просыпается Мафия» на 360 dp встаёт в два ряда,
        // «Просыпается Дон» — в один, и без слота верх сетки ездил между шагами на 38 dp.
        //
        // Высота снимается замером, а не назначается числом: она зависит и от ширины экрана,
        // и от системного масштаба, и обе кривые приложению не принадлежат ([[the-game-screens-on-any-phone#A slot is measured from its text, not computed from its type size]]).
        //
        // Меряется вся ночь знакомства разом, а не текущий шаг: список вопросов заморожен вместе
        // с составом на рассадке и за ночь не меняется, поэтому слот один и тот же на всех шагах.
        val cueSlot = remember(measurer, density, role.name, state.questions, question, maxWidth, cueTemplate) {
            IntroRhythm.cueSlot(
                cueTemplate = cueTemplate,
                roleName = role.name,
                otherRoles = state.questions.filter { it != question }.map { catalog.role(it.roleId).name },
            ) { text -> measuredTextHeight(measurer, density, MafiaType.cue, text, maxWidth) }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // `heightIn`, а не `height`, и никакого `clipToBounds`: закреплённая высота вместе
            // с ножом — это и есть молчаливая обрезка. Слот держит ритм снизу, а если замер
            // промахнулся, текст выйдет за него целым и видимым.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = IntroRhythm.CUE_TOP)
                    .heightIn(min = cueSlot),
            ) {
                Text(
                    text = IntroRhythm.cue(cueTemplate, role.name),
                    style = MafiaType.cue,
                    color = LocalMafiaColors.current.text,
                )
            }
            Text(
                text = if (question.count == 1) {
                    stringResource(R.string.deal_who_is_it)
                } else {
                    stringResource(R.string.deal_who_is_it_marked, state.markedNow.size, question.count)
                },
                style = MafiaType.question,
                color = LocalMafiaColors.current.textDim,
                modifier = Modifier.padding(top = IntroRhythm.QUESTION_TOP),
            )

            // Место под отказ занято всегда, даже когда отказа нет: иначе появившаяся строка
            // сдвигает сетку под пальцем ведущего, и следующий тап попадает не в то место.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = IntroRhythm.REFUSAL_SLOT)
                    .padding(top = IntroRhythm.REFUSAL_TOP),
            ) {
                state.error?.let { message ->
                    Text(text = message, style = MafiaType.body, color = LocalMafiaColors.current.warn)
                }
            }

            SeatGrid(
                tiles = state.seats.map { seat ->
                    SeatTile(
                        seatNo = seat.no,
                        name = seat.name,
                        faction = if (seat.no in state.markedNow) role.faction else null,
                        eligible = seat.no !in state.namedEarlier,
                        selected = seat.no in state.markedNow,
                    )
                },
                onTap = onMarkSeat,
                // Рамкой сетке служит остаток колонки, а внутри рамки она прижата к низу
                // ([[the-game-screens-on-any-phone#The seat grid stands at the bottom, above the buttons]]): до правки `weight(1f)` отдавал ей остаток, а вставала
                // она в его верх — на 448 × 997 со столом на четыре под сеткой оставалось
                // 374 dp пустоты, и та же сетка на соседнем шаге той же ночи стояла внизу.
                modifier = Modifier.weight(1f).padding(top = IntroRhythm.GRID_TOP),
            )

            // Возврат на первом вопросе ведёт из ночи знакомства обратно к составу стола,
            // дальше — на предыдущий вопрос. Одна кнопка на два адреса, потому что для
            // ведущего это одно действие: шаг назад. Вслух она поэтому и зовётся по адресу.
            BottomRow(
                onBack = if (state.questionIndex > 0) onPreviousRole else onBack,
                backLabel = if (state.questionIndex > 0) {
                    stringResource(R.string.deal_previous_role)
                } else {
                    stringResource(R.string.deal_table_setup)
                },
                modifier = Modifier
                    .padding(top = IntroRhythm.GAP_UNDER_GRID, bottom = IntroRhythm.BOTTOM_PAD),
            ) {
                MafiaButton(
                    text = if (state.isLastQuestion) stringResource(R.string.deal_done) else stringResource(R.string.deal_next),
                    onClick = { if (state.isLastQuestion) onFinish() else onNextRole() },
                    enabled = if (state.isLastQuestion) state.manualCanFinish else state.currentRoleIsFull,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun AppDeal(
    state: DealUiState,
    catalog: RoleCatalog,
    onBack: () -> Unit,
    onMarkShown: (SeatNo) -> Unit,
    onAdvance: () -> Unit,
    onFinish: () -> Unit,
) {
    val seat = state.currentSeat
    if (seat == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.deal_no_seats), style = MafiaType.body, color = LocalMafiaColors.current.textDim)
        }
        return
    }

    val role = state.appAssignments[seat.no]
    val alreadyShown = seat.no in state.shownSeats

    // Локальное состояние композиции, а не поле ViewModel: скрытие роли обязано случиться
    // в том же кадре, что и отпускание пальца, а не после того, как пересборка догонит
    // StateFlow. Долгое нажатие — не тап: видимость привязана к тому, что палец физически
    // на экране, и пропадает в момент любого его исчезновения — отпускания или отмены жеста
    // (палец увели за пределы карточки без подъёма). `tryAwaitRelease` возвращает false
    // при отмене, но revealing гасится в обоих случаях одинаково.
    // Открыта не «роль», а «роль вот этого места»: `remember` без ключей, а смена места гасит
    // показ чтением, а не пересозданием состояния. Ключ `seat.no` подменял бы `MutableState`
    // на каждом переходе к следующему игроку, а `DisposableEffect` ниже ключуется на
    // `lifecycleOwner`, который не меняется, — наблюдатель остался бы навсегда с объектом
    // первого места и со второго игрока гасил бы роль в пустоту. Ровно та же поломка, что
    // была на голосовании (`VoteScreen`) и на рассадке (`SeatingScreen`).
    var revealedSeat: SeatNo? by remember { mutableStateOf(null) }
    val revealing = revealedSeat == seat.no

    val lifecycleOwner = LocalLifecycleOwner.current
    // Сброс при любом прерывании жизненного цикла: звонок среди раздачи
    // не должен вернуть телефон с открытой ролью на экране.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) revealedSeat = null
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        // Зона удержания — **всё, что осталось от экрана**, и это не «пока не дошли руки».
        //
        // Зона удержания не ступень лестницы кнопок ([[buttons-and-shapes#The button ladder]]):
        // лестница кончается на L, а зона берёт ту высоту, что осталась экрану. Макет 05
        // рисует 220 dp, то есть фиксированную высоту, и здесь это неверно: у карточки
        // роли нет закреплённых слотов, она гибкая и переносит текст.
        // Поэтому зона и не имеет своей ступени.
        //
        // Гибкая высота держит и второе обещание, ради которого всё затевалось: **карточка
        // не морфит.** Ожидание и палец на экране получают одну и ту же коробку — та же
        // цепочка модификаторов, меняется только содержимое. Фиксированная высота дала бы
        // либо два разных размера на два состояния, либо пустой низ под короткой карточкой
        // мирного.
        //
        // 220 dp из макета — не потеря: на нарисованных 360 × 800 остаток ровно такого
        // порядка. Число там описывало результат, а не задавало его.
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(top = 24.dp)
                .background(LocalMafiaColors.current.raised, RoundedCornerShape(CARD_RADIUS))
                .pointerInput(seat.no) {
                    detectTapGestures(
                        onPress = {
                            revealedSeat = seat.no
                            onMarkShown(seat.no)
                            tryAwaitRelease()
                            revealedSeat = null
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            when {
                revealing && role != null ->
                    RoleCard(role = catalog.role(role), catalog = catalog, modifier = Modifier.padding(24.dp))
                alreadyShown ->
                    Text(
                        text = stringResource(R.string.deal_pass_it_on),
                        style = MafiaType.question,
                        color = LocalMafiaColors.current.textDim,
                    )
                else ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                        Text(
                            // К человеку обращаются по имени, и номер места тут не второе имя,
                            // а замена ему: «Игрок 3» остаётся только пустому стулу ([[how-the-words-are-chosen#A name stands where a seat number would]]).
                            text = stringResource(
                                R.string.deal_take_the_phone,
                                seat.name.ifBlank { stringResource(R.string.deal_player_number, seat.no.value) },
                            ),
                            style = MafiaType.question,
                            color = LocalMafiaColors.current.text,
                        )
                        Text(
                            text = stringResource(R.string.deal_hold_to_reveal),
                            style = MafiaType.body,
                            color = LocalMafiaColors.current.textDim,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
            }
        }

        BottomRow(
            onBack = onBack,
            backLabel = stringResource(R.string.deal_table_setup),
            modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
        ) {
            MafiaButton(
                text = if (state.isLastSeat) stringResource(R.string.deal_finish_dealing) else stringResource(R.string.deal_passed),
                onClick = { if (state.isLastSeat) onFinish() else onAdvance() },
                enabled = alreadyShown,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * Радиус карточки показа роли — **28**, крупнее, чем у листа ([[buttons-and-shapes#Each component has its own pair of radii]]).
 * В коде было 12, то есть радиус поля ввода: разница не в аккуратности, а в том,
 * что карточка — поверхность, на которую смотрят, а не элемент, в который вводят.
 *
 * Заливку она при этом получает и в покое, и это не спор с правилом о свете ([[light-colour-and-type#Light is the budget]]): `raised` — приподнятая
 * поверхность, а не костяная заливка кнопки, и света у единственной залитой кнопки экрана
 * она не отнимает. Правило «не морфит и заливки не получает» из макета 05 — **про нажатие**,
 * и оно держится отдельным тестом.
 */
private val CARD_RADIUS = 28.dp

@Composable
/**
 * Карточка показа роли: **что ты делаешь, что умеешь сверх этого и что о тебе знают другие**
 * (макет 05b).
 *
 * У игрока две секунды и один взгляд, и за них он должен понять не только кто он, но и что
 * ему делать ночью. Одного имени роли для этого не хватает: «Дон» ничего не говорит тому,
 * кто сел за стол сегодня, — поэтому под именем стоит инструкция, а не украшение.
 *
 * Вторая из трёх поверхностей со знаком роли ([[signs-and-glyphs#Where a role sign may stand]]): карточка в руках одного человека. Знак
 * опознаёт фракцию издалека, слово называет роль точно, и заменять друг друга они не должны —
 * поэтому здесь оба. Размер знака здесь 64 dp, и он тут единственный: на доске
 * и в редакторе тот же знак мельче (размеры стоят у вызовов `RoleGlyph`).
 *
 * **Своих слов у карточки нет ни одного.** Имя роли и её фракция берутся у каталога, три
 * строки инструкции — у `roleBriefing`, вывод проверки внутри «Знай» — у того же словаря,
 * которым ведущий ответит на проверку ночью. Второй словарь тут разошёлся бы с первым молча.
 *
 * `catalog` — тот же экземпляр, что и у `DealScreen`: имя проверяемой роли в «Знай» должно
 * стоять на языке этого стола, а не на языке сборки (Task 19, Stage 2 repair).
 */
private fun RoleCard(role: Role, catalog: RoleCatalog, modifier: Modifier = Modifier) {
    val colors = LocalMafiaColors.current
    val words = abilityWords()
    val faction = factionWords()
    val briefing = roleBriefing(role, catalog, words, faction)

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        RoleGlyph(role = role, size = 64.dp)
        Text(
            text = role.name,
            style = MafiaType.result,
            color = colors.text,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 16.dp),
        )
        Text(
            text = factionLabel(role.faction, faction).uppercase(),
            style = FactionLine,
            color = markColor(role.faction, colors),
            modifier = Modifier.padding(top = 6.dp),
        )
        Spacer(
            Modifier
                .padding(top = 22.dp)
                .fillMaxWidth()
                .height(1.dp)
                .drawBehind { drawRect(colors.hairline) },
        )
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            BriefingRow(words.briefingTonight, briefing.tonight, colors.text)
            // Раздел «Дополнительно» отсутствует у роли с одной заявкой, и это отсутствие
            // настоящее. Два других стоят всегда: пропавший узел неотличим от «здесь ничего
            // и не было».
            briefing.extra?.let { BriefingRow(words.briefingExtra, it, colors.text) }
            BriefingRow(words.briefingKnow, briefing.know, colors.textDim)
        }
    }
}

/**
 * Раздел инструкции: **заголовок строкой, текст под ним**.
 *
 * Прежде метка стояла колонкой слева, и у этого была цена, которую видно только на живой
 * роли: столбец меток съедал ширину у текста на всех трёх строках сразу — ради выравнивания
 * трёх слов, — а длинная фраза от этого переносилась лишний раз. У игрока две секунды и один
 * взгляд, и читать он должен сверху вниз, а не змейкой через две колонки.
 *
 * Заодно исчез замер: столбец приходилось мерить по самой широкой из трёх меток, потому что
 * иначе он ездил бы от роли к роли. Заголовку над текстом мерить нечего.
 */
@Composable
private fun BriefingRow(label: String, text: String, color: Color) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label.uppercase(),
            style = BriefingLabel,
            color = LocalMafiaColors.current.textDim,
        )
        Text(
            text = text,
            style = MafiaType.body,
            color = color,
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}

/**
 * Метка ряда: `micro` с разрядкой. Стиль объявлен один раз, потому что им и меряют ширину
 * столбца, и рисуют текст, — слот, померенный одним стилем и нарисованный другим, это два
 * слота (та же причина, что у `pinnedToSlot`).
 */
private val BriefingLabel = MafiaType.micro.copy(letterSpacing = 0.1.em)

/** Фракция под именем роли: `label` с разрядкой макета. */
private val FactionLine = MafiaType.label.copy(letterSpacing = 0.14.em)
