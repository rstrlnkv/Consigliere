package me.strlnkv.mafia.app.setup

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import me.strlnkv.mafia.app.common.BottomRow
import me.strlnkv.mafia.app.common.rowMotion
import me.strlnkv.mafia.app.common.ChoicePill
import me.strlnkv.mafia.app.common.MafiaButton
import me.strlnkv.mafia.app.common.MafiaButtonSize
import me.strlnkv.mafia.app.common.MafiaOutlinedButton
import me.strlnkv.mafia.app.common.ScrollingName
import me.strlnkv.mafia.app.common.SeatColumn
import me.strlnkv.mafia.app.common.SeatView
import me.strlnkv.mafia.app.common.ViewToggle
import me.strlnkv.mafia.app.common.rememberSeatColumn
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaSpring
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.app.theme.motionSpec
import me.strlnkv.mafia.data.ClubPlayer

/**
 * Рассадка — **первый экран новой партии** и два вида одного стола, переключаются они в шапке.
 *
 * Партия начинается с людей, а не с ролей: ведущий сперва видит, кто пришёл, и уже потом
 * решает, сколько мафии на этот состав. Поэтому число мест задаётся здесь — счётчиком внизу
 * экрана, — а состав стола его читает готовым.
 *
 * «Список» — умолчание и самый быстрый способ **завести** людей: номер, поле имени,
 * ручки ▲▼ для порядка. «Стол» — схема, на которой их **рассаживают** так, как они
 * сидят: фишку берут пальцем и меняют местами с другой.
 *
 * **Клуб приходит в поле подсказкой, а не кнопкой в каждой строке.** Кнопка «Из клуба»
 * стояла на всех шестнадцати строках и называла не действие, а набор, из которого выбирают, —
 * знаком такое не лечится (§5). Вместо неё две вещи: поле само предлагает клубных, чьё имя
 * подходит к набранному, а разовое «Заполнить из клуба» наверху называет действие один раз
 * и словом. Ввод при этом остаётся свободным: за столом сидят и гости.
 *
 * Форма стола живёт только внутри вида «Стол»: списку её задавать нечего.
 */
@Composable
fun SeatingScreen(
    onBack: () -> Unit,
    state: SeatingUiState,
    clubPlayers: List<ClubPlayer>,
    onAssignClubPlayer: (Int, ClubPlayer) -> Unit,
    onAssignGuest: (Int, String) -> Unit,
    onAssignNickname: (Int, String) -> Unit,
    onFillFromClub: () -> Unit,
    onMove: (Int, Int) -> Unit,
    onSwap: (Int, Int) -> Unit,
    onViewChange: (SeatView) -> Unit,
    onShapeChange: (TableShape) -> Unit,
    onAddSeat: () -> Unit,
    onRemoveSeat: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Кто из клуба уже за столом. Считается на весь экран, а не на строку: подсказка
    // не должна предлагать человека, которого модель всё равно не посадит вторым местом.
    val seatedIds = state.slots.mapNotNull { it.playerId }.toSet()

    // **Пока клавиатура поднята, набор мест уходит с экрана.**
    //
    // Приложение стоит под `safeDrawingPadding`, и клавиатура забирает у экрана свою
    // высоту целиком. Остаток делят список и низ, а низ здесь ростом 178 dp — счётчик
    // мест, «Заполнить из клуба» и отчёт под ней. На 411 × 891 списку оставалось 196 dp:
    // полторы строки места из восьми, которые ведущий и вводит. Ни один из трёх контролов
    // с поднятой клавиатурой не трогают — мест не прибавляют посреди набора имени,
    // а «Заполнить из клуба» заполняет весь список разом и клавиатуре предшествует.
    //
    // Кнопки внизу остаются: ими из набора выходят, и убрать их значило бы запереть
    // ведущего в списке.
    val keyboardUp = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    Column(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp)) {
            // **Переключатель знаками и в углу шапки.** Словами он был `Segmented`,
            // растянутый по ширине, и занимал строку, которая на этом экране нужна счётчику
            // мест. Знаки заучивать не приходится: их два, они соседи, и один всегда выбран —
            // значение второго читается из первого.
            //
            // Строка «занято N из M» уехала вниз, к кнопке «Заполнить из клуба»: это отчёт
            // о том, что кнопка делает, и стоять он должен рядом с ней, а не над списком.
            //
            // Вид «Стол» предлагается только там, где схема этот стол несёт. На пятнадцати
            // игроках переключателя нет вовсе, а не мёртвого сегмента: спрятанный контрол
            // молчит, но мёртвый обещал бы, что схема появится, если что-то поправить, —
            // а поправить нечего, схема таких столов пока не умеет.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Рассадка",
                    style = MafiaType.cue,
                    color = LocalMafiaColors.current.text,
                    modifier = Modifier.weight(1f),
                )
                if (state.canShowTable) {
                    ViewToggle(current = state.shownView, onSelect = onViewChange)
                }
            }

            state.error?.let { message ->
                Text(
                    text = message,
                    style = MafiaType.body,
                    color = LocalMafiaColors.current.warn,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            // Контрол стоит там, где кончается его власть: форма стола появляется только
            // в виде «Стол» и исчезает вместе с ним.
            //
            // Внутри вида стоят **все четыре формы всегда**, а несущие этот стол включены.
            // Довод макета 04d: форма, пропавшая из ряда, — это форма, которую ведущий будет
            // искать. Прежде ряд исчезал целиком, когда несущая форма оставалась одна, и это
            // ровно та же ошибка одной ступенью выше.
            if (state.shownView == SeatView.TABLE) {
                // **Две оси вместо плоского ряда из четырёх.** «С торцами» и «Только
                // напротив» — это один и тот же длинный стол, за которым сели двумя
                // способами, и стоя рядом с кругом и квадратом они читались как две
                // разные мебели. Вопросов два: какой стол и как за ним сели.
                val forms = TableForm.entries.filter { form ->
                    state.tableShapes.any { it.form == form }
                }
                Segmented(
                    options = TableForm.entries.map { it to formTitle(it) },
                    selected = state.shape.form,
                    onSelect = { form -> onShapeChange(tableShapeOf(form, state.shape.seating)) },
                    enabled = { it in forms },
                    modifier = Modifier.padding(top = 12.dp),
                )

                // Вторая ось стоит только у прямоугольного: за круглым столом торцов нет,
                // и вопрос там не прячется, а не задаётся. Ряд, который спрашивает то,
                // на что нет ответа, — хуже отсутствующего.
                if (state.shape.form == TableForm.OBLONG) {
                    Segmented(
                        options = TableSeating.entries.map { it to seatingTitle(it) },
                        selected = state.shape.seating ?: TableSeating.WHOLE,
                        onSelect = { how -> onShapeChange(tableShapeOf(TableForm.OBLONG, how)) },
                        enabled = { tableShapeOf(TableForm.OBLONG, it) in state.tableShapes },
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }

        }

        // Столбец номера считается один раз на весь список — по самому широкому номеру
        // стола и по текущему системному масштабу.
        val seatColumn = rememberSeatColumn(state.slots.indices.map { it + 1 })

        when (state.shownView) {
            SeatView.LIST -> LazyColumn(
                modifier = Modifier.weight(1f).padding(horizontal = 24.dp).padding(top = 16.dp),
            ) {
                // Строки девять и десять брали разную ширину, пока номер стоял под
                // `widthIn(min = 32)`: при 28 sp двузначный номер просит 33.6, — и поле
                // имени переезжало вправо ровно там, где список надо читать вниз.
                itemsIndexed(state.slots, key = { index, _ -> index }) { index, slot ->
                    // Добавленное и убранное место приходит и уходит движением (MOTION_SPEC A5).
                    Column(modifier = rowMotion()) {
                        SeatRow(
                            seatNo = index + 1,
                            numberColumn = seatColumn,
                            slot = slot,
                            clubPlayers = clubPlayers,
                            seatedIds = seatedIds,
                            onAssignClubPlayer = { player -> onAssignClubPlayer(index, player) },
                            onAssignGuest = { name -> onAssignGuest(index, name) },
                            onAssignNickname = { nickname -> onAssignNickname(index, nickname) },
                            onMoveUp = { if (index > 0) onMove(index, index - 1) },
                            onMoveDown = { if (index < state.slots.lastIndex) onMove(index, index + 1) },
                        )
                        // Между строками, а не после каждой: хвостовая линия под последним
                        // местом закрывала список снизу и читалась началом пятого места,
                        // которого нет.
                        if (index < state.slots.lastIndex) {
                            HorizontalDivider(color = LocalMafiaColors.current.hairline)
                        }
                    }
                }
            }

            // Схема выходит за поля 24 dp — единственное место в приложении, где это
            // разрешено: схема не текст, читать её по колонке не нужно. Поэтому она стоит
            // вне отступов шапки, а не внутри них.
            SeatView.TABLE -> TableView(
                slots = state.slots,
                shape = state.shape,
                onSwap = onSwap,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp),
            )
        }

        // **Места заводят и убирают внизу**, а не в шапке: это действия, а действия
        // на этом пульте живут в нижней части экрана — там, где их достаёт большой палец,
        // и там же, где кончается список, к которому они прибавляют строку.
        //
        // Счётчик, а не пара подписанных кнопок: «Убрать место» и «Добавить место» рядом
        // просят 279.2 dp при системном масштабе 1.0 и уже 341.2 при 1.3 — то есть перестают
        // помещаться в 312 у первого же ведущего, увеличившего шрифт (`SeatingScreenTest`).
        // Знаки ± ширины не меняют вовсе, а называет их TalkBack (`contentDescription`) —
        // ровно как ▲▼ в строке места.
        if (!keyboardUp) Row(
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Мест",
                style = MafiaType.question,
                color = LocalMafiaColors.current.text,
                modifier = Modifier.weight(1f),
            )
            SeatCounter(
                value = state.slots.size,
                canAdd = state.canAddSeat,
                canRemove = state.canRemoveSeat,
                onAdd = onAddSeat,
                onRemove = onRemoveSeat,
            )
        }

        // Подпись называет, куда ведёт: за рассадкой стоит состав стола — сколько мафии
        // на этих людей и по каким правилам играют. «Дальше» верно на любом экране
        // и потому не говорит ничего.
        //
        // **Возврат стоит здесь, а не стрелкой в шапке.** Рассадка — первый экран партии,
        // и выйти с неё было нечем вовсе: стрелку получили справочные экраны, а этот
        // считается игровым, и на игровых управление живёт внизу (решение владельца).
        // **«Заполнить из клуба» стоит внизу, а не в шапке.** В шапке она сидела над
        // списком, который сама и заполняет, — то есть между ведущим и результатом
        // собственного нажатия. Внизу она рядом с отчётом о том, что сделала.
        //
        // Живёт в списке: заводят людей списком, а на схеме их пересаживают (контрол стоит
        // там, где кончается его власть). Мёртвая, когда сажать некого или некуда: пустых
        // мест нет либо весь клуб уже за столом — мёртвый путь вперёд честнее кнопки,
        // которая нажимается и молчит.
        if (!keyboardUp && state.shownView == SeatView.LIST && clubPlayers.isNotEmpty()) {
            MafiaOutlinedButton(
                text = "Заполнить из клуба",
                onClick = onFillFromClub,
                enabled = state.slots.any { !it.isSeated } && clubPlayers.any { it.id !in seatedIds },
                size = MafiaButtonSize.S,
                modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 12.dp),
            )
        }

        // Отчёт о наборе — `micro` и по центру: это не заголовок и не действие, а число,
        // на которое смотрят раз в несколько касаний. В шапке оно стояло ступенью `label`
        // под именем экрана и весило там как подзаголовок, хотя подзаголовком не было.
        if (!keyboardUp) {
            // **Про тёзок сказано там же, где счёт занятых мест, и вместо него.** Обе строки
            // отвечают на один вопрос — «можно ли дальше», — и стоять рядом им незачем:
            // счёт говорит «мест не хватает», заметка про тёзок — «имён не хватает».
            // Показываются они по очереди, потому что второй ответ появляется только когда
            // первый уже «да».
            val twins = twinsNote(state.slots)
            Text(
                text = twins ?: "занято ${state.seatedCount} из ${state.requiredCount}",
                style = MafiaType.micro,
                color = if (twins == null) LocalMafiaColors.current.textInert else LocalMafiaColors.current.warn,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 10.dp),
            )
        }

        BottomRow(
            onBack = onBack,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp),
        ) {
            MafiaButton(
                text = "Состав стола",
                onClick = onNext,
                enabled = state.canProceed,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * **Поля рассадки связаны клавишей «Далее», а не тапом по следующему полю.**
 *
 * Пока у полей не было `imeAction`, ведущий шёл по столу так: набрал имя, ткнул в поле
 * ниже, набрал следующее. Тыкать приходится по строке, до которой ещё надо докрутить, —
 * а прокрутка уносит строку с фокусом за край экрана, `LazyColumn` разбирает её композицию,
 * фокус пропадает вместе с ней, и клавиатура закрывается. Следующий тап открывает её
 * заново. Замер серией кадров: сразу после тапа один кадр без клавиатуры, дальше с ней —
 * то самое «на каждом поле появляется заново», которое видно как рывок.
 *
 * «Далее» ведёт фокус вниз сама и **сама подкручивает список** к следующему полю: строка
 * с фокусом не уезжает за край, потому что её приводят в кадр раньше, чем оставляют.
 * Порядок обхода — порядок полей на экране: имя, прозвище, следующее место.
 *
 * На последнем поле стола двигаться некуда: `moveFocus` возвращает `false`, и тогда
 * клавиатура убирается — иначе она осталась бы висеть над готовым столом.
 */
private val SEAT_FIELD = KeyboardOptions(imeAction = ImeAction.Next)

@Composable
private fun next(focus: FocusManager, keyboard: SoftwareKeyboardController?): KeyboardActions =
    KeyboardActions(onNext = { if (!focus.moveFocus(FocusDirection.Down)) keyboard?.hide() })

/**
 * Счётчик мест: «−», число, «+». Тот же рисунок, что у счётчиков ролей на следующем экране, —
 * ведущий учится ему один раз.
 *
 * Знаки называются подписью, а не глифом: без неё TalkBack читает «минус» и «плюс», то есть
 * арифметику, а не то, что за столом станет одним стулом меньше. Ширина задана явно по той же
 * причине, что и у ▲▼: `ButtonDefaults.MinWidth` растянул бы круг 32 dp в пилюлю на 58.
 */
@Composable
private fun SeatCounter(
    value: Int,
    canAdd: Boolean,
    canRemove: Boolean,
    onAdd: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MafiaOutlinedButton(
            text = "−",
            onClick = onRemove,
            enabled = canRemove,
            size = MafiaButtonSize.XS,
            modifier = Modifier.width(MOVE_SIGN).semantics { contentDescription = "Убрать место" },
        )
        Text(
            text = value.toString(),
            style = MafiaType.count,
            color = LocalMafiaColors.current.text,
            modifier = Modifier.widthIn(min = 28.dp),
        )
        MafiaOutlinedButton(
            text = "+",
            onClick = onAdd,
            enabled = canAdd,
            size = MafiaButtonSize.XS,
            modifier = Modifier.width(MOVE_SIGN).semantics { contentDescription = "Добавить место" },
        )
    }
}

/**
 * Подпись формы в переключателе. `when` без `else` намеренно: выпустят квадрат и круг —
 * компилятор потребует их назвать, а не подставит молча пустую строку.
 */
internal fun formTitle(form: TableForm): String = when (form) {
    TableForm.CIRCLE -> "Круг"
    TableForm.SQUARE -> "Квадрат"
    TableForm.OBLONG -> "Прямоугольный"
}

internal fun seatingTitle(how: TableSeating): String = when (how) {
    TableSeating.WHOLE -> "На весь стол"
    TableSeating.FACING -> "Друг напротив друга"
}

internal fun shapeTitle(shape: TableShape): String = when (shape) {
    TableShape.WITH_HEADS -> "С торцами"
    TableShape.FACING_ONLY -> "Только напротив"
    TableShape.SQUARE -> "Квадрат"
    TableShape.CIRCLE -> "Круг"
}

/**
 * Схема стола: фишки мест с именами под ними. Взятая фишка меняется местом с той, на которую
 * её отпустили, — за столом пересаживаются парами, а не сдвигают цепочку.
 *
 * Схема **центрируется флексом и ужимается целиком**, а не подгоняется отступами: при крупном
 * системном шрифте она уменьшается по своему масштабу, а кнопка «Раздать роли» остаётся на экране.
 * Расчёт отступов на её месте выталкивал бы кнопку за нижний край.
 */
@Composable
private fun TableView(
    slots: List<SeatSlot>,
    shape: TableShape,
    onSwap: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spots = TableSchema.spots(shape, slots.size)

    // Имена считаются на весь стол сразу: приписка фамилии у тёзок зависит от соседей,
    // а место о соседях не знает (`Twins.tableNames`). Схема обязана звать человека так же,
    // как назовёт его ночь, — иначе ведущий увидит под фишкой одно, а услышит другое.
    val names = tableNames(slots)

    // Жест живёт одним объектом, и ключей у `remember` здесь нет — по той же причине,
    // что и у черновика ввода в строке списка. Причина стала жёстче с возвратом фишки:
    // возврат это анимация, анимация просится в эффект со своим ключом, а `remember(ключ)`
    // рядом с бесключевым состоянием разошёлся бы с ним ровно в кадр отпускания пальца.
    val taken = remember { TakenChip() }
    val flights = rememberCoroutineScope()

    // Пружина возврата снимается здесь: жест — объект, а не композабл, и спросить
    // `LocalReduceMotion` изнутри него нечем.
    val chipFlightSpec = motionSpec<Offset>(MafiaSpring.FAST_SPATIAL)

    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val scale = minOf(
            1f,
            maxWidth / TableSchema.WIDTH_DP.dp,
            maxHeight / TableSchema.HEIGHT_DP.dp,
        )

        Box(
            modifier = Modifier
                .size((TableSchema.WIDTH_DP * scale).dp, (TableSchema.HEIGHT_DP * scale).dp)
            // Пружина возврата снимается здесь: жест — объект, а не композабл.
                .pointerInput(spots, scale) {
                    fun design(point: Offset) =
                        Offset(point.x.toDp().value / scale, point.y.toDp().value / scale)

                    // Фишка возвращается на своё место в обоих исходах жеста, а не только
                    // при отказе: обмен переставляет имена, а номера остаются на позициях,
                    // и поднятая девятка садится обратно в место 9.
                    fun putBack() {
                        val index = taken.index ?: return
                        taken.release(flights, home(spots, index), chipFlightSpec)
                    }

                    detectDragGestures(
                        onDragStart = { start ->
                            val at = design(start)
                            taken.take(indexAt(spots, at), at)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            taken.drag(design(change.position))
                        },
                        onDragEnd = {
                            val from = taken.index
                            val to = indexAt(spots, taken.at)
                            if (from != null && to != null) onSwap(from, to)
                            putBack()
                        },
                        onDragCancel = { putBack() },
                    )
                },
        ) {
            TableSurface(shape = shape, scale = scale)

            spots.forEach { spot ->
                val index = spot.seatNo - 1
                // Смена формы стола — `defaultSpatial` (§9): экран при свете, и перелёт
                // тут уместен. Едут координаты схемы, а не пиксели: ужимание схемы под
                // крупный системный шрифт не движение, и анимировать его нечему.
                val x by animateFloatAsState(
                    targetValue = spot.x,
                    animationSpec = motionSpec(MafiaSpring.DEFAULT_SPATIAL),
                    label = "seat-x",
                )
                val y by animateFloatAsState(
                    targetValue = spot.y,
                    animationSpec = motionSpec(MafiaSpring.DEFAULT_SPATIAL),
                    label = "seat-y",
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .offset(
                            x = ((x - TableSchema.CELL_WIDTH_DP / 2) * scale).dp,
                            y = ((y - TableSchema.CELL_HEIGHT_DP / 2) * scale).dp,
                        )
                        .width((TableSchema.CELL_WIDTH_DP * scale).dp),
                ) {
                    Chip(
                        seatNo = spot.seatNo,
                        scale = scale,
                        // Место, откуда фишку взяли, остаётся пунктирным контуром — и
                        // остаётся им весь возврат, пока фишка не села обратно.
                        source = taken.index == index,
                    )
                    // **Имя под фишкой целиком или с растушёванным краем — но не пропадает.**
                    // Прежнее правило («целиком или никак») оставляло длинному имени один
                    // номер: довод «обрезок врёт про длину» верен, но пустое место врёт
                    // сильнее — оно не говорит ничего в тот момент, когда ведущий ищет
                    // человека за столом глазами. Растушёванный край закрывает обе стороны,
                    // и это тот же компонент, что на плитках мест ([ScrollingName]).
                    //
                    // Окно — вся колонка имени: шире неё ячейки начинают наезжать друг
                    // на друга, и это проверяет `TableSchema.spots`.
                    //
                    // Под фишкой стоит то же имя, каким место назовут ночью: прозвище, если
                    // его взяли, иначе имя за столом — и с припиской фамилии, если за столом
                    // сидит тёзка. Одно правило на схему рассадки и на всю партию
                    // (`Twins.tableNames`, `SeatingViewModel.seats`).
                    val name = names.getOrNull(index)?.takeIf { it.isNotBlank() }
                    if (name != null) {
                        ScrollingName(
                            name = name,
                            style = MafiaType.micro.copy(
                                fontSize = (TableSchema.NAME_SIZE_SP * scale).sp,
                                lineHeight = (14f * scale).sp,
                            ),
                            color = LocalMafiaColors.current.textDim,
                            window = (TableSchema.NAME_COLUMN_DP * scale).dp,
                            modifier = Modifier.padding(top = (2f * scale).dp),
                        )
                    }
                }
            }

            // Поднятая фишка. Тени у неё нет, хотя Material её здесь ждёт: тень в M3
            // рисуется осветлением подложки, а у пульта световой бюджет. Подъём читается
            // заливкой — полной инверсией, как у выбранной плитки места.
            taken.index?.let { index ->
                Chip(
                    seatNo = index + 1,
                    scale = scale,
                    taken = true,
                    modifier = Modifier.offset(
                        x = ((taken.at.x - TableSchema.CHIP_DP / 2) * scale).dp,
                        y = ((taken.at.y - TableSchema.CHIP_DP / 2) * scale).dp,
                    ),
                )
            }
        }
    }
}

/**
 * Взятая фишка — **одно** состояние на весь жест: какое место поднято, где оно сейчас
 * и летит ли оно домой.
 *
 * Собрано в один объект намеренно. Возврат — это анимация, а анимация просится в эффект
 * со своим ключом; `remember(ключ)` рядом с бесключевым состоянием жеста разошёлся бы с ним
 * ровно в тот кадр, когда палец отпустил фишку. Этот корень уже дал зависание голосования
 * и утечку роли на раздаче — симптомы несравнимые, ошибка одна. Поэтому здесь нет ни ключей,
 * ни эффектов: полёт живёт задачей, которую следующее взятие отменяет.
 */
internal class TakenChip {

    /** Поднятое место: под пальцем или на возврате. `null` — на схеме всё стоит на местах. */
    var index by mutableStateOf<Int?>(null)
        private set

    /** Где фишка сейчас, центром, в координатах схемы. */
    var at by mutableStateOf(Offset.Zero)
        private set

    private var flight: Job? = null

    /** Палец взял место. Начатый возврат отменяется: фишку перехватили на лету. */
    fun take(index: Int?, at: Offset) {
        flight?.cancel()
        flight = null
        this.index = index
        this.at = at
    }

    /** Палец ведёт. Летящую фишку он не двигает: жест по ней уже кончился. */
    fun drag(at: Offset) {
        if (index != null && flight == null) this.at = at
    }

    /**
     * [flightSpec] приходит снаружи, а не берётся у `MafiaSpring`: спросить `LocalReduceMotion`
     * отсюда нечем — это не композабл, а объект жеста. §9 обещает мгновенность при выключенных
     * анимациях, и возврат фишки не исключение.
      *
     * Палец отпустил — фишка **возвращается на место, а не исчезает из-под него**.
     * Возврат идёт `fastSpatial` (§9): экран при свете, и перелёт тут уместен.
     *
     * Пока она летит, место под ней остаётся пунктирным, а новое взятие отменяет полёт —
     * и вместе с ним снятие пунктира, потому что снимает его та же задача.
*/
    fun release(scope: CoroutineScope, home: Offset, flightSpec: AnimationSpec<Offset>) {
        val going = index ?: return
        flight = scope.launch {
            Animatable(at, Offset.VectorConverter)
                .animateTo(home, flightSpec) { at = value }
            if (index == going) {
                index = null
                flight = null
            }
        }
    }
}

/**
 * Куда возвращается поднятая фишка места [index] — **центр лежащей фишки**, а не центр ячейки.
 * Под фишкой стоит строка имени, и ячейка от этого ниже её на [TableSchema.CHIP_RISE_DP].
 */
internal fun home(spots: List<ChipSpot>, index: Int): Offset {
    val spot = spots.first { it.seatNo == index + 1 }
    return Offset(spot.x, spot.y - TableSchema.CHIP_RISE_DP)
}

/**
 * Столешница — волосяной контур между колонками мест: без неё схема читается как два столбика.
 *
 * Числа приходят из [TableSchema.surface], а не стоят здесь: у круга столешница круглая,
 * и «где стол» — такой же вопрос геометрии, как «где места». Едут они той же пружиной, что
 * и места: смена формы стола — одно движение, а не фишки отдельно и стол отдельно.
 */
@Composable
private fun TableSurface(shape: TableShape, scale: Float) {
    val target = TableSchema.surface(shape)
    val x by animateFloatAsState(target.x, motionSpec(MafiaSpring.DEFAULT_SPATIAL), label = "top-x")
    val y by animateFloatAsState(target.y, motionSpec(MafiaSpring.DEFAULT_SPATIAL), label = "top-y")
    val width by animateFloatAsState(target.width, motionSpec(MafiaSpring.DEFAULT_SPATIAL), label = "top-w")
    val height by animateFloatAsState(target.height, motionSpec(MafiaSpring.DEFAULT_SPATIAL), label = "top-h")
    val radius by animateFloatAsState(target.radius, motionSpec(MafiaSpring.DEFAULT_SPATIAL), label = "top-r")
    Box(
        modifier = Modifier
            .offset(x = (x * scale).dp, y = (y * scale).dp)
            .size((width * scale).dp, (height * scale).dp)
            .border(1.dp, LocalMafiaColors.current.hairline, RoundedCornerShape((radius * scale).dp)),
    )
}

@Composable
private fun Chip(
    seatNo: Int,
    scale: Float,
    modifier: Modifier = Modifier,
    source: Boolean = false,
    taken: Boolean = false,
) {
    val colors = LocalMafiaColors.current
    val diameter = (TableSchema.CHIP_DP * scale).dp
    Box(
        modifier = modifier
            .size(diameter)
            .background(if (taken) colors.text else Color.Transparent, CircleShape)
            .then(
                if (!taken && !source) Modifier.border(1.dp, colors.border, CircleShape)
                else Modifier
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (source) {
            Canvas(modifier = Modifier.size(diameter)) {
                val stroke = 1.dp.toPx()
                drawCircle(
                    color = colors.border,
                    radius = size.minDimension / 2 - stroke / 2,
                    style = Stroke(
                        width = stroke,
                        pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(4.dp.toPx(), 4.dp.toPx()),
                        ),
                    ),
                )
            }
        }
        Text(
            text = seatNo.toString(),
            style = MafiaType.count.copy(
                fontSize = (22f * scale).sp,
                lineHeight = (22f * scale).sp,
            ),
            color = when {
                taken -> colors.ground
                source -> colors.textInert
                else -> colors.text
            },
        )
    }
}

/**
 * Место под пальцем. Ячейка 52 × 60 больше фишки 44 — по имени берут так же, как по фишке,
 * а ячейки между собой не пересекаются, так что попадание однозначно.
 */
private fun indexAt(spots: List<ChipSpot>, point: Offset): Int? = spots.firstOrNull { spot ->
    abs(point.x - spot.x) <= TableSchema.CELL_WIDTH_DP / 2 &&
        abs(point.y - spot.y) <= TableSchema.CELL_HEIGHT_DP / 2
}?.let { it.seatNo - 1 }

/** Круг знака перестановки — 32 dp, как «+» и «−» в строке списка (`ListRow.SIGN`). */
private val MOVE_SIGN = 32.dp

/**
 * Ряд пилюль выбора — **переносящийся, а не однострочный**.
 *
 * Перенос здесь не запас на будущее, а замер: четыре формы в одну строку не встают ни на
 * одном телефоне. «Только напротив» в `label` просит 139 dp вместе с полями пилюли, все
 * четыре с зазорами — 394, а внутри полей 24 dp на телефоне 360 остаётся 312
 * (`SeatingScreenTest`). Однострочный `Row` в этом месте не ужимает и не переносит,
 * а обрезает — молча и с края.
 */
@Composable
private fun <T> Segmented(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: (T) -> Boolean = { true },
) {
    FlowRow(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (value, title) ->
            ChoicePill(
                text = title,
                selected = value == selected,
                onClick = { onSelect(value) },
                enabled = enabled(value),
            )
        }
    }
}

@Composable
private fun SeatRow(
    seatNo: Int,
    numberColumn: Dp,
    slot: SeatSlot,
    clubPlayers: List<ClubPlayer>,
    seatedIds: Set<String>,
    onAssignClubPlayer: (ClubPlayer) -> Unit,
    onAssignGuest: (String) -> Unit,
    onAssignNickname: (String) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    // `remember` без ключей — намеренно, ровно по той же причине, что и на голосовании
    // (`VoteScreen`). Ключ `slot.name` пересоздавал бы `MutableState` на каждой букве:
    // введённый символ доезжает до модели, модель меняет `slot.name`, ключ меняется,
    // объект состояния подменяется под уже отрисованным полем. Черновик ввода живёт
    // столько же, сколько строка списка, а с моделью сверяется чтением, а не ключом.
    var draft by remember { mutableStateOf(slot.name) }
    // Имя может поменяться мимо поля: выбор из подсказки, «Заполнить из клуба», перестановка
    // мест, отказ посадить того, кто уже сидит. Тогда права модель. Пока она согласна
    // с черновиком с точностью до пробелов по краям (`assignGuest` подрезает их), поле
    // показывает то, что набрано, — иначе пробел в конце стирался бы прямо под курсором.
    val name = if (slot.name == draft.trim()) draft else slot.name
    // Ключей нет и здесь, и это не совпадение, а то же правило: рядом с бесключевым
    // черновиком любое `remember(ключ)` разошлось бы с ним ровно в тот кадр, когда модель
    // ответила на нажатую букву. Ни один эффект в строке не заводится: подсказка не
    // запоминается вовсе, а **считается в композиции** из клуба, занятых и набранного.
    var focused by remember { mutableStateOf(false) }
    var fieldWidth by remember { mutableStateOf(0) }
    // Прозвище живёт своим черновиком по той же причине, что и имя: модель его подрезает
    // ([SeatViewModel.setNickname]), и без черновика пробел стирался бы под курсором.
    // Ключей у `remember` нет и здесь — правило строки одно на оба поля.
    var nicknameDraft by remember { mutableStateOf(slot.nickname) }
    val nickname = if (slot.nickname == nicknameDraft.trim()) nicknameDraft else slot.nickname

    val hints = if (focused) ClubSuggestion.of(clubPlayers, seatedIds, name) else emptyList()

    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = seatNo.toString(),
            style = MafiaType.seatNumber,
            color = LocalMafiaColors.current.text,
            modifier = Modifier.width(numberColumn),
        )
        Spacer(Modifier.width(SeatColumn.GAP))

        // **Прозвище стоит второй строкой, а не вторым полем в ряд, и это замер.** На 360 dp
        // строке остаётся 226.4: два поля с зазором дают каждому 77.2 dp под текст, а одна
        // подсказка «Имя или гость» просит 118.6 — то есть уже она не поместилась бы в свою
        // же половину при системном масштабе 1.0. Второй строкой оба поля получают прежние
        // 194.4, и поле имени вместе с занавеской клуба под ним остаётся ровно таким,
        // каким было: подсказка меряется по ширине поля, и ужать поле значило бы ужать её.
        Column(modifier = Modifier.weight(1f)) {
            // Подсказка висит **над** списком, а не стоит в строке: `Popup` не участвует
            // в раскладке вовсе, поэтому высота строки от появления подсказки не меняется
            // и список не прыгает под пальцем ведущего.
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        draft = it
                        onAssignGuest(it)
                    },
                    placeholder = { Text("Имя или гость") },
                    singleLine = true,
                    keyboardOptions = SEAT_FIELD,
                    keyboardActions = next(focus, keyboard),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { fieldWidth = it.width }
                        .onFocusChanged { focused = it.isFocused },
                )

                if (hints.isNotEmpty()) {
                    ClubHint(
                        players = hints,
                        width = fieldWidth,
                        onPick = { player ->
                            draft = player.name
                            onAssignClubPlayer(player)
                        },
                    )
                }
            }

            // Подсказка — одно слово, а не «Прозвище на партию»: длинная просит 177 dp
            // и при системном масштабе 1.3 уже не помещается в 194.4, то есть обрезалась бы
            // ровно у того ведущего, который увеличил шрифт. «На партию» сказано в другом
            // месте — тем, что поле стоит на рассадке и в клубе его нет.
            OutlinedTextField(
                value = nickname,
                onValueChange = {
                    nicknameDraft = it
                    onAssignNickname(it)
                },
                placeholder = { Text("Прозвище") },
                singleLine = true,
                keyboardOptions = SEAT_FIELD,
                keyboardActions = next(focus, keyboard),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
        }

        Spacer(Modifier.width(8.dp))
        Column {
            // Подпись обязательна: без неё TalkBack читает сам глиф — «чёрный треугольник
            // вверх», — то есть форму значка вместо действия. Номер места в подписи стоит
            // затем, что подряд идут шестнадцать одинаковых пар, и «Вверх» без номера
            // не говорит, что именно поедет.
            // Круг 32 dp с волосяным контуром — тот же знак в строке списка, что «+» и «−»
            // в клубе, и ровно так он нарисован в макете 12. Ширина задана явно: без неё
            // `ButtonDefaults.MinWidth` растянул бы стрелку в пилюлю на 58 dp.
            MafiaOutlinedButton(
                text = "▲",
                onClick = onMoveUp,
                size = MafiaButtonSize.XS,
                modifier = Modifier.width(MOVE_SIGN).semantics { contentDescription = "Место $seatNo выше" },
            )
            MafiaOutlinedButton(
                text = "▼",
                onClick = onMoveDown,
                size = MafiaButtonSize.XS,
                modifier = Modifier.width(MOVE_SIGN).semantics { contentDescription = "Место $seatNo ниже" },
            )
        }
    }
}

/**
 * Клуб под полем. Не выпадающий список и не выбор из набора: поле остаётся свободным,
 * а это — то, что клуб может предложить к уже набранному.
 *
 * Тапом по строке место связывается с клубом (`playerId` и имя за столом). Ничем другим
 * оно не связывается: набранное руками остаётся гостем, даже если совпало буква в букву.
 *
 * Заливка `raised` — та же, что у шторок; тени нет, как и везде в приложении: тень в M3
 * рисуется осветлением подложки, а у пульта световой бюджет.
 */
@Composable
private fun ClubHint(players: List<ClubPlayer>, width: Int, onPick: (ClubPlayer) -> Unit) {
    val colors = LocalMafiaColors.current
    val density = LocalDensity.current

    // Позиция считается своим провайдером, а не `alignment`: подсказка встаёт **под** полем,
    // а когда под полем места нет — при поднятой клавиатуре последние места списка стоят
    // у самого низа окна — переезжает над ним. Готовые выравнивания умеют только первое.
    val position = remember {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                val below = anchorBounds.bottom
                val fits = below + popupContentSize.height <= windowSize.height
                val y = if (fits) below else (anchorBounds.top - popupContentSize.height).coerceAtLeast(0)
                return IntOffset(anchorBounds.left, y)
            }
        }
    }

    Popup(
        popupPositionProvider = position,
        // Неперехватывающее окно: фокус остаётся в поле, клавиатура не закрывается,
        // и набор продолжается прямо поверх открытой подсказки. Гаснет она сама —
        // вместе с фокусом поля.
        properties = PopupProperties(focusable = false),
    ) {
        Column(
            modifier = Modifier
                .width(with(density) { width.toDp() })
                .background(colors.raised, RoundedCornerShape(12.dp))
                .border(1.dp, colors.border, RoundedCornerShape(12.dp)),
        ) {
            players.forEachIndexed { index, player ->
                if (index > 0) HorizontalDivider(color = colors.hairline)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { onPick(player) }
                        .padding(horizontal = 13.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    // Имя целиком или никак — то же правило, что под фишкой стола:
                    // обрезок читается хуже пустого места и врёт про длину.
                    Text(
                        text = player.name,
                        style = MafiaType.body,
                        color = colors.text,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
