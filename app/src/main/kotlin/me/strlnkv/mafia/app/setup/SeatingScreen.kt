package me.strlnkv.mafia.app.setup

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.strlnkv.mafia.app.common.SeatColumn
import me.strlnkv.mafia.app.common.rememberSeatColumn
import me.strlnkv.mafia.app.theme.LocalMafiaColors
import me.strlnkv.mafia.app.theme.MafiaType
import me.strlnkv.mafia.data.ClubPlayer
import kotlin.math.abs

/**
 * Рассадка — два вида одного стола, и переключаются они в шапке.
 *
 * «Список» — умолчание и самый быстрый способ **завести** людей: номер, поле имени, выбор
 * из клуба, ручки ▲▼ для порядка. «Стол» — схема, на которой их **рассаживают** так, как они
 * сидят: фишку берут пальцем и меняют местами с другой.
 *
 * Форма стола живёт только внутри вида «Стол»: списку её задавать нечего.
 */
@Composable
fun SeatingScreen(
    state: SeatingUiState,
    clubPlayers: List<ClubPlayer>,
    onAssignClubPlayer: (Int, ClubPlayer) -> Unit,
    onAssignGuest: (Int, String) -> Unit,
    onMove: (Int, Int) -> Unit,
    onSwap: (Int, Int) -> Unit,
    onViewChange: (SeatingView) -> Unit,
    onShapeChange: (TableShape) -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Рассадка", style = MafiaType.cue, color = LocalMafiaColors.current.text)
                    Text(
                        text = "рассажено ${state.seatedCount} из ${state.requiredCount}",
                        style = MafiaType.label,
                        color = LocalMafiaColors.current.textDim,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Segmented(
                    options = listOf(SeatingView.LIST to "Список", SeatingView.TABLE to "Стол"),
                    selected = state.view,
                    onSelect = onViewChange,
                )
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
            if (state.view == SeatingView.TABLE) {
                Segmented(
                    options = listOf(
                        TableShape.WITH_HEADS to "С торцами",
                        TableShape.FACING_ONLY to "Только напротив",
                    ),
                    selected = state.shape,
                    onSelect = onShapeChange,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        }

        // Столбец номера считается один раз на весь список — по самому широкому номеру
        // стола и по текущему системному масштабу.
        val seatColumn = rememberSeatColumn(state.slots.indices.map { it + 1 })

        when (state.view) {
            SeatingView.LIST -> LazyColumn(
                modifier = Modifier.weight(1f).padding(horizontal = 24.dp).padding(top = 16.dp),
            ) {
                // Строки девять и десять брали разную ширину, пока номер стоял под
                // `widthIn(min = 32)`: при 28 sp двузначный номер просит 33.6, — и поле
                // имени переезжало вправо ровно там, где список надо читать вниз.
                itemsIndexed(state.slots, key = { index, _ -> index }) { index, slot ->
                    SeatRow(
                        seatNo = index + 1,
                        numberColumn = seatColumn,
                        slot = slot,
                        clubPlayers = clubPlayers,
                        onAssignClubPlayer = { player -> onAssignClubPlayer(index, player) },
                        onAssignGuest = { name -> onAssignGuest(index, name) },
                        onMoveUp = { if (index > 0) onMove(index, index - 1) },
                        onMoveDown = { if (index < state.slots.lastIndex) onMove(index, index + 1) },
                    )
                    HorizontalDivider(color = LocalMafiaColors.current.hairline)
                }
            }

            // Схема выходит за поля 24 dp — единственное место в приложении, где это
            // разрешено: схема не текст, читать её по колонке не нужно. Поэтому она стоит
            // вне отступов шапки, а не внутри них.
            SeatingView.TABLE -> TableView(
                slots = state.slots,
                shape = state.shape,
                onSwap = onSwap,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp),
            )
        }

        Button(
            onClick = onNext,
            enabled = state.canProceed,
            modifier = Modifier.fillMaxWidth().padding(24.dp),
        ) { Text("Дальше") }
    }
}

/**
 * Схема стола: фишки мест с именами под ними. Взятая фишка меняется местом с той, на которую
 * её отпустили, — за столом пересаживаются парами, а не сдвигают цепочку.
 *
 * Схема **центрируется флексом и ужимается целиком**, а не подгоняется отступами: при крупном
 * системном шрифте она уменьшается по своему масштабу, а кнопка «Дальше» остаётся на экране.
 * Расчёт отступов на её месте выталкивал бы кнопку за нижний край.
 */
@Composable
private fun TableView(
    slots: List<SeatSlot>,
    shape: TableShape,
    onSwap: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spots = remember(shape, slots.size) { TableSchema.spots(shape, slots.size) }

    // Черновик жеста живёт ровно столько же, сколько сама схема, — и по той же причине,
    // что и черновик ввода в строке списка, ключей здесь нет.
    var takenIndex by remember { mutableStateOf<Int?>(null) }
    var pointer by remember { mutableStateOf(Offset.Zero) }

    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val scale = minOf(
            1f,
            maxWidth / TableSchema.WIDTH_DP.dp,
            maxHeight / TableSchema.HEIGHT_DP.dp,
        )

        Box(
            modifier = Modifier
                .size((TableSchema.WIDTH_DP * scale).dp, (TableSchema.HEIGHT_DP * scale).dp)
                .pointerInput(spots, scale) {
                    fun design(point: Offset) =
                        Offset(point.x.toDp().value / scale, point.y.toDp().value / scale)

                    detectDragGestures(
                        onDragStart = { start ->
                            pointer = design(start)
                            takenIndex = indexAt(spots, pointer)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            pointer = design(change.position)
                        },
                        onDragEnd = {
                            val from = takenIndex
                            val to = indexAt(spots, pointer)
                            if (from != null && to != null) onSwap(from, to)
                            takenIndex = null
                        },
                        onDragCancel = { takenIndex = null },
                    )
                },
        ) {
            TableSurface(shape = shape, scale = scale)

            spots.forEach { spot ->
                val index = spot.seatNo - 1
                val slot = slots.getOrNull(index) ?: return@forEach
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .offset(
                            x = ((spot.x - TableSchema.CELL_WIDTH_DP / 2) * scale).dp,
                            y = ((spot.y - TableSchema.CELL_HEIGHT_DP / 2) * scale).dp,
                        )
                        .width((TableSchema.CELL_WIDTH_DP * scale).dp),
                ) {
                    Chip(
                        seatNo = spot.seatNo,
                        scale = scale,
                        // Место, откуда фишку взяли, остаётся пунктирным контуром.
                        source = takenIndex == index,
                    )
                    // Имя под фишкой — целиком или никак: обрезок читается хуже пустого
                    // места и врёт про длину.
                    TableSchema.nameUnderChip(slot.shortName)?.let { name ->
                        Text(
                            text = name,
                            style = MafiaType.micro.copy(
                                fontSize = (TableSchema.NAME_SIZE_SP * scale).sp,
                                lineHeight = (14f * scale).sp,
                            ),
                            color = LocalMafiaColors.current.textDim,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(top = (2f * scale).dp),
                        )
                    }
                }
            }

            // Поднятая фишка. Тени у неё нет, хотя Material её здесь ждёт: тень в M3
            // рисуется осветлением подложки, а у пульта световой бюджет. Подъём читается
            // заливкой — полной инверсией, как у выбранной плитки места.
            takenIndex?.let { index ->
                Chip(
                    seatNo = index + 1,
                    scale = scale,
                    taken = true,
                    modifier = Modifier.offset(
                        x = ((pointer.x - TableSchema.CHIP_DP / 2) * scale).dp,
                        y = ((pointer.y - TableSchema.CHIP_DP / 2) * scale).dp,
                    ),
                )
            }
        }
    }
}

/** Столешница — волосяной контур между колонками мест: без неё схема читается как два столбика. */
@Composable
private fun TableSurface(shape: TableShape, scale: Float) {
    val top = if (shape == TableShape.WITH_HEADS) 72f else 30f
    val bottom = if (shape == TableShape.WITH_HEADS) 398f else 440f
    Box(
        modifier = Modifier
            .offset(x = (70f * scale).dp, y = (top * scale).dp)
            .size((220f * scale).dp, ((bottom - top) * scale).dp)
            .border(1.dp, LocalMafiaColors.current.hairline, RoundedCornerShape((24f * scale).dp)),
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

@Composable
private fun <T> Segmented(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.border(1.dp, LocalMafiaColors.current.border, RoundedCornerShape(8.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { (value, title) ->
            val active = value == selected
            Box(
                modifier = Modifier
                    .background(
                        if (active) LocalMafiaColors.current.text else Color.Transparent,
                        RoundedCornerShape(8.dp),
                    ),
            ) {
                TextButton(onClick = { onSelect(value) }) {
                    Text(
                        text = title,
                        style = MafiaType.label,
                        color = if (active) LocalMafiaColors.current.ground else LocalMafiaColors.current.textDim,
                    )
                }
            }
        }
    }
}

@Composable
private fun SeatRow(
    seatNo: Int,
    numberColumn: Dp,
    slot: SeatSlot,
    clubPlayers: List<ClubPlayer>,
    onAssignClubPlayer: (ClubPlayer) -> Unit,
    onAssignGuest: (String) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    // `remember` без ключей — намеренно, ровно по той же причине, что и на голосовании
    // (`VoteScreen`). Ключ `slot.name` пересоздавал бы `MutableState` на каждой букве:
    // введённый символ доезжает до модели, модель меняет `slot.name`, ключ меняется,
    // объект состояния подменяется под уже отрисованным полем. Черновик ввода живёт
    // столько же, сколько строка списка, а с моделью сверяется чтением, а не ключом.
    var draft by remember { mutableStateOf(slot.name) }
    // Имя может поменяться мимо поля: выбор «из клуба», перестановка мест, отказ посадить
    // того, кто уже сидит. Тогда права модель. Пока она согласна с черновиком с точностью
    // до пробелов по краям (`assignGuest` подрезает их), поле показывает то, что набрано, —
    // иначе пробел в конце стирался бы прямо под курсором.
    val name = if (slot.name == draft.trim()) draft else slot.name
    var menuOpen by remember { mutableStateOf(false) }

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

        OutlinedTextField(
            value = name,
            onValueChange = {
                draft = it
                onAssignGuest(it)
            },
            placeholder = { Text("Имя или гость") },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )

        if (clubPlayers.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            Box {
                TextButton(onClick = { menuOpen = true }) { Text("Из клуба") }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    clubPlayers.forEach { player ->
                        DropdownMenuItem(
                            text = { Text(player.name) },
                            onClick = {
                                menuOpen = false
                                draft = player.name
                                onAssignClubPlayer(player)
                            },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.width(8.dp))
        Column {
            TextButton(onClick = onMoveUp) { Text("▲") }
            TextButton(onClick = onMoveDown) { Text("▼") }
        }
    }
}
